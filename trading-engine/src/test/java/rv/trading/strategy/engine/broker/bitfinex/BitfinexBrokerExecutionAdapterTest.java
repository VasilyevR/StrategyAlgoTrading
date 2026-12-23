package rv.trading.strategy.engine.broker.bitfinex;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.contracts.enums.TimeInForce;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BitfinexBrokerExecutionAdapterTest {

    private static final String API_KEY = "bfx-test-key";

    private static final String API_SECRET = "bfx-test-secret";

    private static final long INSTRUMENT_PAIR_ID = 42L;

    private static final String PAPER_SYMBOL = "TESTBTC:TESTUSD";

    private static final String TRADING_SYMBOL = "tTESTBTC:TESTUSD";

    private static final String ORDER_ID = "123456789";

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    private WireMockServer server;

    private BitfinexBrokerExecutionAdapter adapter;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(options().dynamicPort());
        server.start();
        TradingEngineProperties properties = new TradingEngineProperties();
        properties.setBitfinexBaseUrl(server.baseUrl());
        properties.setBitfinexConnectTimeoutMillis(2_000L);
        properties.setBitfinexReadTimeoutMillis(2_000L);
        adapter = new BitfinexBrokerExecutionAdapter(properties, JSON_MAPPER, runtimeConfigPort(), 0L);
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void returnsMarginNetBalanceAndVerifiesSignedHeaders() {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.MARGIN_INFO_BASE))
                .willReturn(jsonResponse("[\"base\",[0,0,700,700,0]]")));

        BigDecimal balance = adapter.getAvailableBalance(credentials("margin"), INSTRUMENT_PAIR_ID);

        assertThat(balance).isEqualByComparingTo("700");
        LoggedRequest request = requestFor(BitfinexEndpoints.MARGIN_INFO_BASE);
        assertSignedHeaders(request, BitfinexEndpoints.MARGIN_INFO_BASE);
    }

    @Test
    void returnsSpotExchangeWalletAvailableBalanceMatchingPaperQuoteCurrency() {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.WALLETS))
                .willReturn(jsonResponse("[[\"exchange\",\"TESTUSD\",500,0,480,null,null]]")));

        BigDecimal balance = adapter.getAvailableBalance(credentials("spot"), INSTRUMENT_PAIR_ID);

        assertThat(balance).isEqualByComparingTo("480");
        assertSignedHeaders(requestFor(BitfinexEndpoints.WALLETS), BitfinexEndpoints.WALLETS);
    }

    @Test
    void placesMarketBuyOrderAndPollsHistoryForFillDetails() {
        String clientOrderId = "bfx-market-buy-1";
        long cid = BitfinexClientOrderIdMapper.toCid(clientOrderId);
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(jsonResponse(submitNotification(
                        orderArrayJson(ORDER_ID, cid, "0.25", "0.25", "ACTIVE", "0"),
                        "SUCCESS",
                        "Submitting market buy order"
                ))));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.orders(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[]")));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ordersHistory(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[" + orderArrayJson(ORDER_ID, cid, "0", "0.25", "EXECUTED @ 64000.5(0.25)", "64000.5") + "]")));

        OrderExecutionReceipt receipt = adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand(clientOrderId, OrderSide.BUY, OrderType.MARKET, new BigDecimal("0.25"), null, null, false)
        );

        assertThat(receipt.exchangeOrderId()).isEqualTo(ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo("0.25");
        assertThat(receipt.avgFillPrice()).isEqualByComparingTo("64000.5");
        assertThat(receipt.commission()).isEqualByComparingTo("0");
        JsonNode body = JSON_MAPPER.readTree(requestFor(BitfinexEndpoints.ORDER_SUBMIT).getBodyAsString());
        assertThat(body.path(BitfinexProtocolConstants.FIELD_TYPE).asString()).isEqualTo("MARKET");
        assertThat(body.path(BitfinexProtocolConstants.FIELD_SYMBOL).asString()).isEqualTo(TRADING_SYMBOL);
        assertThat(body.path(BitfinexProtocolConstants.FIELD_AMOUNT).asString()).isEqualTo("0.25");
        assertThat(body.path(BitfinexProtocolConstants.FIELD_CID).asLong()).isEqualTo(cid);
        assertThat(body.has(BitfinexProtocolConstants.FIELD_PRICE)).isFalse();
        assertThat(body.has(BitfinexProtocolConstants.FIELD_FLAGS)).isFalse();
    }

    @Test
    void placesMarketSellOrderWithNegativeAmountAndDirectTerminalReceipt() {
        String clientOrderId = "bfx-market-sell-1";
        long cid = BitfinexClientOrderIdMapper.toCid(clientOrderId);
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(jsonResponse(submitNotification(
                        orderArrayJson(ORDER_ID, cid, "0", "-0.5", "EXECUTED @ 63500(-0.5)", "63500"),
                        "SUCCESS",
                        "Executed"
                ))));

        OrderExecutionReceipt receipt = adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand(clientOrderId, OrderSide.SELL, OrderType.MARKET, new BigDecimal("0.50"), null, null, true)
        );

        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo("0.5");
        assertThat(receipt.avgFillPrice()).isEqualByComparingTo("63500");
        JsonNode body = JSON_MAPPER.readTree(requestFor(BitfinexEndpoints.ORDER_SUBMIT).getBodyAsString());
        assertThat(body.path(BitfinexProtocolConstants.FIELD_AMOUNT).asString()).isEqualTo("-0.5");
        assertThat(body.path(BitfinexProtocolConstants.FIELD_FLAGS).asInt()).isEqualTo(BitfinexProtocolConstants.REDUCE_ONLY_FLAG);
    }

    @Test
    void placesMarginStopOrderWithReduceOnlyFlagAndFiveSigFigPrice() {
        String clientOrderId = "bfx-stop-1";
        long cid = BitfinexClientOrderIdMapper.toCid(clientOrderId);
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(jsonResponse(submitNotification(
                        orderArrayJson(ORDER_ID, cid, "-0.1", "-0.1", "ACTIVE", "0"),
                        "SUCCESS",
                        "Submitting stop order"
                ))));

        OrderExecutionReceipt receipt = adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand(clientOrderId, OrderSide.SELL, OrderType.STOP, new BigDecimal("0.1"), null, new BigDecimal("47278.45"), false)
        );

        assertThat(receipt.exchangeOrderId()).isEqualTo(ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.OPEN);
        JsonNode body = JSON_MAPPER.readTree(requestFor(BitfinexEndpoints.ORDER_SUBMIT).getBodyAsString());
        assertThat(body.path(BitfinexProtocolConstants.FIELD_TYPE).asString()).isEqualTo("STOP");
        assertThat(body.path(BitfinexProtocolConstants.FIELD_FLAGS).asInt()).isEqualTo(BitfinexProtocolConstants.REDUCE_ONLY_FLAG);
        assertThat(body.path(BitfinexProtocolConstants.FIELD_PRICE).asString()).isEqualTo("47278");
    }

    @Test
    void placesSpotExchangeMarketOrderWithoutFlags() {
        String clientOrderId = "bfx-spot-market-1";
        long cid = BitfinexClientOrderIdMapper.toCid(clientOrderId);
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(jsonResponse(submitNotification(
                        orderArrayJson(ORDER_ID, cid, "0", "0.1", "EXECUTED @ 64000(0.1)", "64000"),
                        "SUCCESS",
                        "Executed"
                ))));

        OrderExecutionReceipt receipt = adapter.placeOrder(
                credentials("spot"),
                placeOrderCommand(clientOrderId, OrderSide.BUY, OrderType.MARKET, new BigDecimal("0.1"), null, null, true)
        );

        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        JsonNode body = JSON_MAPPER.readTree(requestFor(BitfinexEndpoints.ORDER_SUBMIT).getBodyAsString());
        assertThat(body.path(BitfinexProtocolConstants.FIELD_TYPE).asString()).isEqualTo("EXCHANGE MARKET");
        assertThat(body.has(BitfinexProtocolConstants.FIELD_FLAGS)).isFalse();
    }

    @Test
    void rejectsStopLimitOrderType() {
        assertThatThrownBy(() -> adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand("bfx-stop-limit", OrderSide.BUY, OrderType.STOP_LIMIT, new BigDecimal("0.1"),
                        new BigDecimal("60000"), new BigDecimal("59900"), false)
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void returnsRejectedReceiptWithInsufficientFundsOnErrorArrayAndNotificationError() {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(aResponse()
                        .withStatus(500)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody("[\"error\",10100,\"Invalid order: not enough margin\"]")));

        OrderExecutionReceipt arrayReceipt = adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand("bfx-err-1", OrderSide.BUY, OrderType.MARKET, new BigDecimal("10"), null, null, false)
        );

        assertThat(arrayReceipt.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(arrayReceipt.insufficientFunds()).isTrue();
        assertThat(arrayReceipt.rejectReason()).contains("not enough margin");

        server.resetAll();
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(jsonResponse(submitNotification(
                        "null",
                        "ERROR",
                        "Invalid order: insufficient balance"
                ))));

        OrderExecutionReceipt notificationReceipt = adapter.placeOrder(
                credentials("spot"),
                placeOrderCommand("bfx-err-2", OrderSide.BUY, OrderType.MARKET, new BigDecimal("10"), null, null, false)
        );

        assertThat(notificationReceipt.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(notificationReceipt.insufficientFunds()).isTrue();
    }

    @Test
    void reconcilesOrderByCidAfterTransientIoExceptionOnSubmit() {
        String clientOrderId = "bfx-timeout-1";
        long cid = BitfinexClientOrderIdMapper.toCid(clientOrderId);
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.orders(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[" + orderArrayJson(ORDER_ID, cid, "0", "0.25", "EXECUTED @ 64000(0.25)", "64000") + "]")));

        OrderExecutionReceipt receipt = adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand(clientOrderId, OrderSide.BUY, OrderType.MARKET, new BigDecimal("0.25"), null, null, false)
        );

        assertThat(receipt.exchangeOrderId()).isEqualTo(ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo("0.25");
        server.verify(postRequestedFor(urlPathEqualTo(BitfinexEndpoints.orders(TRADING_SYMBOL))));
    }

    @Test
    void rethrowsResourceAccessExceptionWhenTimeoutOrderNotFound() {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.orders(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[]")));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ordersHistory(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[]")));

        assertThatThrownBy(() -> adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand("bfx-timeout-missing", OrderSide.BUY, OrderType.MARKET, new BigDecimal("0.1"), null, null, false)
        )).isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void amendsStopLossWithNumericIdAndFiveSigFigPrice() {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_UPDATE))
                .willReturn(jsonResponse(submitNotification(
                        orderArrayJson(ORDER_ID, 123L, "-0.1", "-0.1", "ACTIVE", "0"),
                        "SUCCESS",
                        "Updated"
                ))));

        adapter.amendStopLoss(credentials("margin"), new AmendStopLossCommand(
                1L, INSTRUMENT_PAIR_ID, PAPER_SYMBOL, ORDER_ID, new BigDecimal("2456.789")));

        JsonNode body = JSON_MAPPER.readTree(requestFor(BitfinexEndpoints.ORDER_UPDATE).getBodyAsString());
        assertThat(body.path(BitfinexProtocolConstants.FIELD_ID).asLong()).isEqualTo(123456789L);
        assertThat(body.path(BitfinexProtocolConstants.FIELD_PRICE).asString()).isEqualTo("2456.8");
    }

    @Test
    void cancelsOrderAndHandlesAlreadyCanceledIdempotently() {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_CANCEL))
                .willReturn(jsonResponse(submitNotification(
                        orderArrayJson(ORDER_ID, 123L, "0", "-0.1", "CANCELED", "0"),
                        "SUCCESS",
                        "Canceled"
                ))));

        adapter.cancelOrder(credentials("margin"), INSTRUMENT_PAIR_ID, ORDER_ID);

        JsonNode body = JSON_MAPPER.readTree(requestFor(BitfinexEndpoints.ORDER_CANCEL).getBodyAsString());
        assertThat(body.path(BitfinexProtocolConstants.FIELD_ID).asLong()).isEqualTo(123456789L);

        server.resetAll();
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_CANCEL))
                .willReturn(jsonResponse(submitNotification("null", "ERROR", "Order not found"))));

        adapter.cancelOrder(credentials("margin"), INSTRUMENT_PAIR_ID, ORDER_ID);
    }

    @Test
    void skipsSetLeverageWithoutMakingHttpCalls() {
        adapter.setLeverage(credentials("margin"), PAPER_SYMBOL, 5);

        assertThat(server.getAllServeEvents()).isEmpty();
    }

    @Test
    void pollsHistoryWhenMarketSubmitReturnsNullOrderStatus() {
        String clientOrderId = "bfx-market-null-status-1";
        long cid = BitfinexClientOrderIdMapper.toCid(clientOrderId);
        String nullStatusOrder = "[" + ORDER_ID + ",null," + cid + ",\"" + TRADING_SYMBOL
                + "\",0,0,0.25,0.25,\"MARKET\",null,null,null,0,null,null,null,0,0]";
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ORDER_SUBMIT))
                .willReturn(jsonResponse(submitNotification(
                        nullStatusOrder,
                        "SUCCESS",
                        "Submitting market buy order"
                ))));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.orders(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[]")));
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.ordersHistory(TRADING_SYMBOL)))
                .willReturn(jsonResponse("[" + orderArrayJson(
                        ORDER_ID, cid, "0", "0.25", "EXECUTED @ 64000.5(0.25)", "64000.5") + "]")));

        OrderExecutionReceipt receipt = adapter.placeOrder(
                credentials("margin"),
                placeOrderCommand(clientOrderId, OrderSide.BUY, OrderType.MARKET,
                        new BigDecimal("0.25"), null, null, false)
        );

        assertThat(receipt.exchangeOrderId()).isEqualTo(ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo("0.25");
        assertThat(receipt.avgFillPrice()).isEqualByComparingTo("64000.5");
        server.verify(postRequestedFor(urlPathEqualTo(BitfinexEndpoints.ordersHistory(TRADING_SYMBOL))));
    }

    @Test
    void deliversStrictlyIncreasingNoncesForConcurrentRequestsWithSameApiKey() throws Exception {
        server.stubFor(post(urlPathEqualTo(BitfinexEndpoints.MARGIN_INFO_BASE))
                .willReturn(jsonResponse("[\"base\",[0,0,700,700,0]]").withFixedDelay(15)));

        int requestCount = 6;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<BigDecimal>> futures = new ArrayList<>();
            for (int i = 0; i < requestCount; i++) {
                futures.add(executor.submit(() -> adapter.getAvailableBalance(credentials("margin"), INSTRUMENT_PAIR_ID)));
            }
            for (Future<BigDecimal> future : futures) {
                assertThat(future.get()).isEqualByComparingTo("700");
            }
        }

        List<LoggedRequest> requests = server.findAll(postRequestedFor(urlPathEqualTo(BitfinexEndpoints.MARGIN_INFO_BASE)));
        assertThat(requests).hasSize(requestCount);
        long previousNonce = 0L;
        for (LoggedRequest request : requests) {
            long currentNonce = Long.parseLong(request.getHeader(BitfinexProtocolConstants.HEADER_NONCE));
            assertThat(currentNonce).isGreaterThan(previousNonce);
            previousNonce = currentNonce;
        }
    }

    private void assertSignedHeaders(LoggedRequest request, String path) {
        String apiKey = request.getHeader(BitfinexProtocolConstants.HEADER_API_KEY);
        String nonce = request.getHeader(BitfinexProtocolConstants.HEADER_NONCE);
        String signature = request.getHeader(BitfinexProtocolConstants.HEADER_SIGNATURE);
        assertThat(apiKey).isEqualTo(API_KEY);
        assertThat(nonce).matches("\\d+");
        assertThat(signature).isEqualTo(BitfinexSigner.sign(path, Long.parseLong(nonce), request.getBodyAsString(), API_SECRET));
    }

    private LoggedRequest requestFor(String path) {
        List<LoggedRequest> requests = server.findAll(postRequestedFor(urlPathEqualTo(path)));
        assertThat(requests).isNotEmpty();
        return requests.getLast();
    }

    private static ResponseDefinitionBuilder jsonResponse(String body) {
        return aResponse()
                .withStatus(200)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(body);
    }

    private static String submitNotification(String orderPayload, String status, String text) {
        return "[1700000000000,\"on-req\",null,null," + orderPayload + ",null,\"" + status + "\",\"" + text + "\"]";
    }

    private static String orderArrayJson(String id, long cid, String amount, String amountOrig, String status, String priceAvg) {
        return "[" + id + ",null," + cid + ",\"" + TRADING_SYMBOL + "\",0,0,"
                + amount + "," + amountOrig + ",\"MARKET\",null,null,null,0,\""
                + status + "\",null,null,0," + priceAvg + "]";
    }

    private static DecryptedBrokerCredentials credentials(String marketCategory) {
        return Instancio.of(DecryptedBrokerCredentials.class)
                .set(Select.field(DecryptedBrokerCredentials.class, "brokerClientId"), 17L)
                .set(Select.field(DecryptedBrokerCredentials.class, "brokerCode"), BrokerCode.BITFINEX)
                .set(Select.field(DecryptedBrokerCredentials.class, "apiKey"), API_KEY)
                .set(Select.field(DecryptedBrokerCredentials.class, "apiSecret"), API_SECRET)
                .set(Select.field(DecryptedBrokerCredentials.class, "paper"), true)
                .set(Select.field(DecryptedBrokerCredentials.class, "marketCategory"), marketCategory)
                .create();
    }

    private static PlaceOrderCommand placeOrderCommand(String clientOrderId,
                                                       OrderSide side,
                                                       OrderType orderType,
                                                       BigDecimal quantity,
                                                       BigDecimal price,
                                                       BigDecimal stopPrice,
                                                       boolean reduceOnly) {
        return new PlaceOrderCommand(
                17L,
                INSTRUMENT_PAIR_ID,
                PAPER_SYMBOL,
                clientOrderId,
                side,
                orderType,
                TimeInForce.GTC,
                quantity,
                price,
                stopPrice,
                reduceOnly
        );
    }

    private static RuntimeConfigPort runtimeConfigPort() {
        AlgotradingRuntimeConfig config = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), PAPER_SYMBOL)
                .create();
        return new RuntimeConfigPort() {
            @Override
            public List<AlgotradingRuntimeConfig> loadActiveConfigs() {
                return List.of(config);
            }

            @Override
            public Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId) {
                return Optional.of(config);
            }

            @Override
            public void reportWorkerStatus(long algotradingId, AlgotradingStatus status, String errorMessage) {
            }
        };
    }
}
