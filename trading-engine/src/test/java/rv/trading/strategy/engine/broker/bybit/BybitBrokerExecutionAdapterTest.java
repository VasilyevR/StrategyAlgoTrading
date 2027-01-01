package rv.trading.strategy.engine.broker.bybit;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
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
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import rv.trading.strategy.engine.core.port.execution.AccountMarginSnapshot;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.BrokerErrorReason;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionException;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BybitBrokerExecutionAdapterTest {
    private static final String API_KEY = "wiremock-api-key";
    private static final String API_SECRET = "wiremock-api-secret";
    private static final String SYMBOL = "BTCUSDT";
    private static final String CATEGORY = BybitApiValues.LINEAR;
    private static final String RET_CODE_KEY = BybitProtocolConstants.RET_CODE_KEY;
    private static final String RET_MSG_KEY = BybitProtocolConstants.RET_MSG_KEY;
    private static final String RESULT_KEY = BybitProtocolConstants.RESULT_KEY;
    private static final String ORDER_ID_KEY = BybitProtocolConstants.ORDER_ID_KEY;
    private static final String ORDER_STATUS_KEY = BybitProtocolConstants.ORDER_STATUS_KEY;
    private static final String FILLED_STATUS = BybitApiValues.FILLED_STATUS;
    private static final String CUM_EXEC_QTY_KEY = BybitProtocolConstants.CUM_EXEC_QTY_KEY;
    private static final String AVG_PRICE_KEY = BybitProtocolConstants.AVG_PRICE_KEY;
    private static final String CUM_EXEC_FEE_KEY = BybitProtocolConstants.CUM_EXEC_FEE_KEY;
    private static final String ORDER_TYPE_KEY = BybitProtocolConstants.ORDER_TYPE_KEY;
    private static final String SIDE_KEY = BybitProtocolConstants.SIDE_KEY;
    private static final String QUANTITY_KEY = BybitProtocolConstants.QUANTITY_KEY;
    private static final String REDUCE_ONLY_KEY = BybitProtocolConstants.REDUCE_ONLY_KEY;
    private static final String TRIGGER_PRICE_KEY = BybitProtocolConstants.TRIGGER_PRICE_KEY;
    private static final String TRIGGER_DIRECTION_KEY = BybitProtocolConstants.TRIGGER_DIRECTION_KEY;
    private static final String SYMBOL_KEY = BybitProtocolConstants.SYMBOL_PARAM;
    private static final String ACCOUNT_TYPE_KEY = BybitProtocolConstants.ACCOUNT_TYPE_PARAM;
    private static final String UNIFIED = BybitApiValues.UNIFIED;
    private static final long RECV_WINDOW_MILLIS = 5_000L;
    private static final String QUERY_EQUALS = BybitProtocolConstants.QUERY_EQUALS;
    private static final String QUERY_SEPARATOR = BybitProtocolConstants.QUERY_SEPARATOR;
    private static final String CLIENT_MARKET_ORDER_ID = "client-market-order";
    private static final String CLIENT_STOP_ORDER_ID = "client-stop-order";
    private static final String INVALID_ORDER_MESSAGE = "invalid order";
    private static final String MISSING_ORDER_MESSAGE = "order not exists";
    private static final String SUCCESS_MESSAGE = "OK";
    private static final String BALANCE_RESPONSE_VALUE = "125.50";
    private static final String PAPER_BALANCE_RESPONSE_VALUE = "42.25";
    private static final String COIN_BALANCE_RESPONSE_VALUE = "16.75";
    private static final String FILLED_QUANTITY = "0.75";
    private static final String FILLED_AVERAGE_PRICE = "64000.5";
    private static final String FILLED_COMMISSION = "0.12";
    private static final String STOP_PRICE = "61234.50";
    private static final String AMENDED_STOP_PRICE = "61000.25";
    private static final int SUCCESS_CODE = 0;
    private static final int ORDER_REJECTED_CODE = 10001;
    private static final int EXCHANGE_ERROR_CODE = 110001;
    private static final long INSTRUMENT_PAIR_ID = 83L;
    private static final String EXCHANGE_ORDER_ID = "exchange-order-91";
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    private WireMockServer liveServer;
    private WireMockServer demoServer;
    private BybitBrokerExecutionAdapter adapter;

    @BeforeEach
    void startServersAndAdapter() {
        liveServer = new WireMockServer(options().dynamicPort());
        demoServer = new WireMockServer(options().dynamicPort());
        liveServer.start();
        demoServer.start();
        TradingEngineProperties properties = new TradingEngineProperties();
        properties.setBybitLiveBaseUrl(liveServer.baseUrl());
        properties.setBybitDemoBaseUrl(demoServer.baseUrl());
        properties.setBybitRecvWindowMillis(RECV_WINDOW_MILLIS);
        adapter = new BybitBrokerExecutionAdapter(properties, JSON_MAPPER, runtimeConfigPort(), 0);
    }

    @AfterEach
    void stopServers() {
        liveServer.stop();
        demoServer.stop();
    }

    @Test
    void routesPaperAndLiveRequestsToTheirConfiguredHostsWithSignedHeaders() {
        liveServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .willReturn(jsonResponse(walletBalanceResponse(BALANCE_RESPONSE_VALUE))));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .willReturn(jsonResponse(walletBalanceResponse(PAPER_BALANCE_RESPONSE_VALUE))));

        BigDecimal demoBalance = adapter.getAvailableBalance(credentials(true), INSTRUMENT_PAIR_ID);
        BigDecimal liveBalance = adapter.getAvailableBalance(credentials(false), INSTRUMENT_PAIR_ID);

        assertThat(demoBalance).isEqualByComparingTo(PAPER_BALANCE_RESPONSE_VALUE);
        assertThat(liveBalance).isEqualByComparingTo(BALANCE_RESPONSE_VALUE);
        demoServer.verify(getRequestedFor(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .withQueryParam(ACCOUNT_TYPE_KEY, equalTo(UNIFIED)));
        liveServer.verify(getRequestedFor(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .withQueryParam(ACCOUNT_TYPE_KEY, equalTo(UNIFIED)));
        assertSignature(demoServer.getAllServeEvents().getFirst().getRequest(),
                ACCOUNT_TYPE_KEY + "=" + UNIFIED);
        assertSignature(liveServer.getAllServeEvents().getFirst().getRequest(),
                ACCOUNT_TYPE_KEY + "=" + UNIFIED);
    }

    @Test
    void getsAvailableBalanceFromUsdtCoinWhenTotalIsUnavailable() {
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .willReturn(jsonResponse(walletCoinBalanceResponse())));

        BigDecimal balance = adapter.getAvailableBalance(credentials(true), INSTRUMENT_PAIR_ID);

        assertThat(balance).isEqualByComparingTo(COIN_BALANCE_RESPONSE_VALUE);
    }

    @Test
    void getsAccountMarginSnapshotForCrossUnifiedResponse() {
        String response = """
                {
                  "retCode": 0,
                  "retMsg": "OK",
                  "result": {
                    "list": [
                      {
                        "totalMarginBalance": "1200.50",
                        "totalAvailableBalance": "850.25",
                        "totalInitialMargin": "350.25"
                      }
                    ]
                  }
                }
                """;
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .willReturn(jsonResponse(JSON_MAPPER.readTree(response))));

        AccountMarginSnapshot snapshot = adapter.getAccountMarginSnapshot(credentials(true), INSTRUMENT_PAIR_ID);

        assertThat(snapshot.totalMarginBalance()).isEqualByComparingTo("1200.50");
        assertThat(snapshot.availableBalance()).isEqualByComparingTo("850.25");
        assertThat(snapshot.totalInitialMargin()).isEqualByComparingTo("350.25");
    }

    @Test
    void getsAccountMarginSnapshotForIsolatedUtaWithBlankAccountLevelStrings() {
        String response = """
                {
                  "retCode": 0,
                  "retMsg": "OK",
                  "result": {
                    "list": [
                      {
                        "totalMarginBalance": "",
                        "totalEquity": "",
                        "totalAvailableBalance": "",
                        "totalInitialMargin": "",
                        "coin": [
                          {
                            "coin": "USDT",
                            "walletBalance": "1000.00",
                            "equity": "980.00",
                            "totalPositionIM": "200.00",
                            "totalOrderIM": "50.00",
                            "locked": "30.00",
                            "bonus": "20.00"
                          }
                        ]
                      }
                    ]
                  }
                }
                """;
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .willReturn(jsonResponse(JSON_MAPPER.readTree(response))));

        AccountMarginSnapshot snapshot = adapter.getAccountMarginSnapshot(credentials(true), INSTRUMENT_PAIR_ID);

        assertThat(snapshot.totalMarginBalance()).isEqualByComparingTo("1000.00");
        assertThat(snapshot.totalInitialMargin()).isEqualByComparingTo("250.00");
        assertThat(snapshot.availableBalance()).isEqualByComparingTo("700.00");
    }

    @Test
    void getsAccountMarginSnapshotForIsolatedUtaWithBlankCoinLevelStrings() {
        String response = """
                {
                  "retCode": 0,
                  "retMsg": "OK",
                  "result": {
                    "list": [
                      {
                        "totalMarginBalance": "",
                        "totalEquity": "",
                        "totalAvailableBalance": "",
                        "totalInitialMargin": "",
                        "coin": [
                          {
                            "coin": "USDT",
                            "walletBalance": "1000.00",
                            "equity": "980.00",
                            "totalPositionIM": "200.00",
                            "totalOrderIM": "",
                            "locked": "",
                            "bonus": ""
                          }
                        ]
                      }
                    ]
                  }
                }
                """;
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.GET_WALLET.path()))
                .willReturn(jsonResponse(JSON_MAPPER.readTree(response))));

        AccountMarginSnapshot snapshot = adapter.getAccountMarginSnapshot(credentials(true), INSTRUMENT_PAIR_ID);

        assertThat(snapshot.totalMarginBalance()).isEqualByComparingTo("1000.00");
        assertThat(snapshot.totalInitialMargin()).isEqualByComparingTo("200.00");
        assertThat(snapshot.availableBalance()).isEqualByComparingTo("800.00");
    }

    @Test
    void placesMarketOrderAndReturnsExchangeFillDetails() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(orderCreatedResponse())));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .willReturn(jsonResponse(filledOrderResponse())));

        OrderExecutionReceipt receipt = adapter.placeOrder(credentials(true), marketOrder());

        assertThat(receipt.exchangeOrderId()).isEqualTo(EXCHANGE_ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo(FILLED_QUANTITY);
        assertThat(receipt.avgFillPrice()).isEqualByComparingTo(FILLED_AVERAGE_PRICE);
        assertThat(receipt.commission()).isEqualByComparingTo(FILLED_COMMISSION);
        demoServer.verify(postRequestedFor(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path())));
        LoggedRequest createRequest = requestFor(demoServer, BybitV5Endpoint.CREATE_ORDER);
        JsonNode requestBody = JSON_MAPPER.readTree(createRequest.getBodyAsString());
        assertThat(requestBody.path(ORDER_TYPE_KEY).asString()).isEqualTo(BybitApiValues.MARKET_ORDER_TYPE);
        assertThat(requestBody.path(SIDE_KEY).asString()).isEqualTo(BybitApiValues.BUY_SIDE);
        assertThat(requestBody.path(QUANTITY_KEY).asString()).isEqualTo(FILLED_QUANTITY);
        assertSignature(createRequest, createRequest.getBodyAsString());
        LoggedRequest realtimeRequest = requestFor(demoServer, BybitV5Endpoint.REALTIME_ORDER);
        assertSignature(realtimeRequest, BybitProtocolConstants.CATEGORY_PARAM + QUERY_EQUALS + CATEGORY
                + QUERY_SEPARATOR + SYMBOL_KEY + QUERY_EQUALS + SYMBOL + QUERY_SEPARATOR
                + BybitProtocolConstants.ORDER_ID_PARAM + QUERY_EQUALS + EXCHANGE_ORDER_ID);
    }

    @Test
    void retriesMarketFillLookupUntilOrderIsFilled() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(orderCreatedResponse())));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .inScenario("market-fill-poll")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(jsonResponse(executedOrderResponse("New", null)))
                .willSetStateTo("order-filled"));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .inScenario("market-fill-poll")
                .whenScenarioStateIs("order-filled")
                .willReturn(jsonResponse(filledOrderResponse())));

        OrderExecutionReceipt receipt = adapter.placeOrder(credentials(true), marketOrder());

        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo(FILLED_QUANTITY);
        demoServer.verify(1, postRequestedFor(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path())));
        demoServer.verify(2, getRequestedFor(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path())));
    }

    @Test
    void stopsMarketFillPollingImmediatelyWhenOrderIsRejected() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(orderCreatedResponse())));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .willReturn(jsonResponse(executedOrderResponse(
                        BybitApiValues.REJECTED_STATUS, INVALID_ORDER_MESSAGE))));

        OrderExecutionReceipt receipt = adapter.placeOrder(credentials(true), marketOrder());

        assertThat(receipt.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(receipt.rejectReason()).isEqualTo(INVALID_ORDER_MESSAGE);
        demoServer.verify(1, getRequestedFor(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path())));
        demoServer.verify(1, postRequestedFor(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path())));
    }

    @Test
    void returnsRejectedReceiptWhenMarketOrderIsRejected() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(exchangeResponse(ORDER_REJECTED_CODE, INVALID_ORDER_MESSAGE))));

        OrderExecutionReceipt receipt = adapter.placeOrder(credentials(true), marketOrder());

        assertThat(receipt.status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(receipt.rejectReason()).isEqualTo(INVALID_ORDER_MESSAGE);
        assertThat(demoServer.getAllServeEvents()).hasSize(1);
    }

    @Test
    void placesReduceOnlyStopMarketOrderWithTriggerDirection() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(orderCreatedResponse())));
        PlaceOrderCommand command = Instancio.of(PlaceOrderCommand.class)
                .set(Select.field(PlaceOrderCommand.class, "brokerClientId"), 17L)
                .set(Select.field(PlaceOrderCommand.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(PlaceOrderCommand.class, "symbol"), SYMBOL)
                .set(Select.field(PlaceOrderCommand.class, "clientOrderId"), CLIENT_STOP_ORDER_ID)
                .set(Select.field(PlaceOrderCommand.class, "side"), OrderSide.SELL)
                .set(Select.field(PlaceOrderCommand.class, "orderType"), OrderType.STOP)
                .set(Select.field(PlaceOrderCommand.class, "timeInForce"), TimeInForce.GTC)
                .set(Select.field(PlaceOrderCommand.class, "quantity"), new BigDecimal(FILLED_QUANTITY))
                .set(Select.field(PlaceOrderCommand.class, "price"), null)
                .set(Select.field(PlaceOrderCommand.class, "stopPrice"), new BigDecimal(STOP_PRICE))
                .set(Select.field(PlaceOrderCommand.class, "reduceOnly"), true)
                .create();

        OrderExecutionReceipt receipt = adapter.placeOrder(credentials(true), command);

        assertThat(receipt.status()).isEqualTo(OrderStatus.OPEN);
        assertThat(receipt.exchangeOrderId()).isEqualTo(EXCHANGE_ORDER_ID);
        JsonNode body = JSON_MAPPER.readTree(requestFor(demoServer, BybitV5Endpoint.CREATE_ORDER).getBodyAsString());
        assertThat(body.path(ORDER_TYPE_KEY).asString()).isEqualTo(BybitApiValues.MARKET_ORDER_TYPE);
        assertThat(body.path(TRIGGER_PRICE_KEY).asString()).isEqualTo(STOP_PRICE);
        assertThat(body.path(TRIGGER_DIRECTION_KEY).asInt())
                .isEqualTo(BybitApiValues.TRIGGER_DIRECTION_DECREASING);
        assertThat(body.path(REDUCE_ONLY_KEY).asBoolean()).isTrue();
    }

    @Test
    void amendsStopLossAndFailsLoudlyOnExchangeError() {
        AmendStopLossCommand command = amendCommand();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.AMEND_ORDER.path()))
                .willReturn(jsonResponse(exchangeResponse(SUCCESS_CODE, SUCCESS_MESSAGE))));

        adapter.amendStopLoss(credentials(true), command);

        JsonNode successBody = JSON_MAPPER.readTree(requestFor(demoServer, BybitV5Endpoint.AMEND_ORDER).getBodyAsString());
        assertThat(successBody.path(BybitProtocolConstants.ORDER_ID_PARAM).asString()).isEqualTo(EXCHANGE_ORDER_ID);
        assertThat(successBody.path(TRIGGER_PRICE_KEY).asString()).isEqualTo(AMENDED_STOP_PRICE);
        demoServer.resetAll();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.AMEND_ORDER.path()))
                .willReturn(jsonResponse(exchangeResponse(EXCHANGE_ERROR_CODE, MISSING_ORDER_MESSAGE))));

        assertThatThrownBy(() -> adapter.amendStopLoss(credentials(true), command))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(MISSING_ORDER_MESSAGE);
    }

    @Test
    void cancelsOrderIncludingResolvedSymbolAndFailsLoudlyOnExchangeError() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CANCEL_ORDER.path()))
                .willReturn(jsonResponse(exchangeResponse(SUCCESS_CODE, SUCCESS_MESSAGE))));

        adapter.cancelOrder(credentials(true), INSTRUMENT_PAIR_ID, EXCHANGE_ORDER_ID);

        JsonNode successBody = JSON_MAPPER.readTree(requestFor(demoServer, BybitV5Endpoint.CANCEL_ORDER).getBodyAsString());
        assertThat(successBody.path(SYMBOL_KEY).asString()).isEqualTo(SYMBOL);
        assertThat(successBody.path(ORDER_ID_KEY).asString()).isEqualTo(EXCHANGE_ORDER_ID);
        demoServer.resetAll();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CANCEL_ORDER.path()))
                .willReturn(jsonResponse(exchangeResponse(EXCHANGE_ERROR_CODE, MISSING_ORDER_MESSAGE))));

        assertThatThrownBy(() -> adapter.cancelOrder(credentials(true), INSTRUMENT_PAIR_ID, EXCHANGE_ORDER_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(MISSING_ORDER_MESSAGE);
    }

    @Test
    void failsToCancelWhenNoRuntimeSymbolIsAvailable() {
        TradingEngineProperties properties = new TradingEngineProperties();
        properties.setBybitLiveBaseUrl(liveServer.baseUrl());
        properties.setBybitDemoBaseUrl(demoServer.baseUrl());
        properties.setBybitRecvWindowMillis(RECV_WINDOW_MILLIS);
        BybitBrokerExecutionAdapter noRuntimeConfigAdapter = new BybitBrokerExecutionAdapter(
                properties, JSON_MAPPER, emptyRuntimeConfigPort());

        assertThatThrownBy(() -> noRuntimeConfigAdapter.cancelOrder(credentials(true), INSTRUMENT_PAIR_ID,
                EXCHANGE_ORDER_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(Long.toString(INSTRUMENT_PAIR_ID));
    }

    @Test
    void setsLeverageForLinearAndAcceptsNotModifiedIdempotently() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.SET_LEVERAGE.path()))
                .willReturn(jsonResponse(exchangeResponse(SUCCESS_CODE, SUCCESS_MESSAGE))));

        adapter.setLeverage(credentials(true), SYMBOL, 5);

        JsonNode body = JSON_MAPPER.readTree(requestFor(demoServer, BybitV5Endpoint.SET_LEVERAGE).getBodyAsString());
        assertThat(body.path(BybitProtocolConstants.CATEGORY_PARAM).asString()).isEqualTo(CATEGORY);
        assertThat(body.path(SYMBOL_KEY).asString()).isEqualTo(SYMBOL);
        assertThat(body.path(BybitProtocolConstants.BUY_LEVERAGE_KEY).asString()).isEqualTo("5");
        assertThat(body.path(BybitProtocolConstants.SELL_LEVERAGE_KEY).asString()).isEqualTo("5");

        demoServer.resetAll();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.SET_LEVERAGE.path()))
                .willReturn(jsonResponse(exchangeResponse(BybitErrorCodes.LEVERAGE_NOT_MODIFIED_RET_CODE, "leverage not modified"))));

        adapter.setLeverage(credentials(true), SYMBOL, 5);
    }

    @Test
    void skipsSetLeverageForSpotAndFailsOnOtherNonZeroRetCode() {
        DecryptedBrokerCredentials spotCredentials = Instancio.of(DecryptedBrokerCredentials.class)
                .set(Select.field(DecryptedBrokerCredentials.class, "brokerClientId"), 17L)
                .set(Select.field(DecryptedBrokerCredentials.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(DecryptedBrokerCredentials.class, "apiKey"), API_KEY)
                .set(Select.field(DecryptedBrokerCredentials.class, "apiSecret"), API_SECRET)
                .set(Select.field(DecryptedBrokerCredentials.class, "paper"), true)
                .set(Select.field(DecryptedBrokerCredentials.class, "marketCategory"), "spot")
                .create();

        adapter.setLeverage(spotCredentials, SYMBOL, 5);

        assertThat(demoServer.getAllServeEvents()).isEmpty();

        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.SET_LEVERAGE.path()))
                .willReturn(jsonResponse(exchangeResponse(EXCHANGE_ERROR_CODE, "invalid leverage"))));

        assertThatThrownBy(() -> adapter.setLeverage(credentials(true), SYMBOL, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid leverage");
    }

    @Test
    void skipsSetLeverageForOneXWhenPortfolioMarginModeIsActive() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.SET_LEVERAGE.path()))
                .willReturn(jsonResponse(exchangeResponse(
                        BybitErrorCodes.PORTFOLIO_MARGIN_LEVERAGE_RET_CODE, "pm mode cannot set leverage"))));

        adapter.setLeverage(credentials(true), SYMBOL, 1);

        demoServer.resetAll();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.SET_LEVERAGE.path()))
                .willReturn(jsonResponse(exchangeResponse(EXCHANGE_ERROR_CODE, "pm mode cannot set leverage"))));

        adapter.setLeverage(credentials(true), SYMBOL, 1);
    }

    @Test
    void throwsBrokerExecutionExceptionWhenPortfolioMarginRejectsLeverageAboveOneX() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.SET_LEVERAGE.path()))
                .willReturn(jsonResponse(exchangeResponse(
                        BybitErrorCodes.PORTFOLIO_MARGIN_LEVERAGE_RET_CODE, "pm mode cannot set leverage"))));

        assertThatThrownBy(() -> adapter.setLeverage(credentials(true), SYMBOL, 5))
                .isInstanceOf(BrokerExecutionException.class)
                .satisfies(throwable -> {
                    BrokerExecutionException exception = (BrokerExecutionException) throwable;
                    assertThat(exception.getReason())
                            .isEqualTo(BrokerErrorReason.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED);
                })
                .hasMessageContaining("pm mode cannot set leverage");
    }

    @Test
    void defaultsTimeoutPropertiesToTenAndFifteenSeconds() {
        TradingEngineProperties properties = new TradingEngineProperties();

        assertThat(properties.getBybitConnectTimeoutMillis()).isEqualTo(10_000L);
        assertThat(properties.getBybitReadTimeoutMillis()).isEqualTo(15_000L);
    }

    @Test
    void reconcilesDuplicateOrderLinkIdByQueryingOrderLinkId() {
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(exchangeResponse(
                        BybitErrorCodes.DUPLICATE_ORDER_LINK_ID_RET_CODE, "Duplicate orderLinkId"))));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .withQueryParam(BybitProtocolConstants.CATEGORY_PARAM, equalTo(CATEGORY))
                .withQueryParam(SYMBOL_KEY, equalTo(SYMBOL))
                .withQueryParam(BybitProtocolConstants.ORDER_LINK_ID_PARAM, equalTo(CLIENT_MARKET_ORDER_ID))
                .willReturn(jsonResponse(filledOrderResponseWithId())));

        OrderExecutionReceipt receipt = adapter.placeOrder(credentials(true), marketOrder());

        assertThat(receipt.exchangeOrderId()).isEqualTo(EXCHANGE_ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo(FILLED_QUANTITY);
        assertThat(receipt.avgFillPrice()).isEqualByComparingTo(FILLED_AVERAGE_PRICE);
        demoServer.verify(1, postRequestedFor(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path())));
        demoServer.verify(1, getRequestedFor(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .withQueryParam(BybitProtocolConstants.ORDER_LINK_ID_PARAM, equalTo(CLIENT_MARKET_ORDER_ID)));
    }

    @Test
    void reconcilesTimedOutCreateOrderByQueryingOrderLinkId() {
        BybitBrokerExecutionAdapter shortTimeoutAdapter = shortTimeoutAdapter();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(orderCreatedResponse()).withFixedDelay(600)));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .withQueryParam(BybitProtocolConstants.ORDER_LINK_ID_PARAM, equalTo(CLIENT_MARKET_ORDER_ID))
                .willReturn(jsonResponse(filledOrderResponseWithId())));

        OrderExecutionReceipt receipt = shortTimeoutAdapter.placeOrder(credentials(true), marketOrder());

        assertThat(receipt.exchangeOrderId()).isEqualTo(EXCHANGE_ORDER_ID);
        assertThat(receipt.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(receipt.filledQuantity()).isEqualByComparingTo(FILLED_QUANTITY);
        assertThat(receipt.avgFillPrice()).isEqualByComparingTo(FILLED_AVERAGE_PRICE);
        demoServer.verify(1, getRequestedFor(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .withQueryParam(BybitProtocolConstants.ORDER_LINK_ID_PARAM, equalTo(CLIENT_MARKET_ORDER_ID)));
    }

    @Test
    void rethrowsResourceAccessExceptionWhenTimedOutOrderIsNotFoundOnExchange() {
        BybitBrokerExecutionAdapter shortTimeoutAdapter = shortTimeoutAdapter();
        demoServer.stubFor(post(urlPathEqualTo(BybitV5Endpoint.CREATE_ORDER.path()))
                .willReturn(jsonResponse(orderCreatedResponse()).withFixedDelay(600)));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.REALTIME_ORDER.path()))
                .withQueryParam(BybitProtocolConstants.ORDER_LINK_ID_PARAM, equalTo(CLIENT_MARKET_ORDER_ID))
                .willReturn(jsonResponse(emptyOrderListResponse())));
        demoServer.stubFor(get(urlPathEqualTo(BybitV5Endpoint.HISTORY_ORDER.path()))
                .withQueryParam(BybitProtocolConstants.ORDER_LINK_ID_PARAM, equalTo(CLIENT_MARKET_ORDER_ID))
                .willReturn(jsonResponse(emptyOrderListResponse())));

        assertThatThrownBy(() -> shortTimeoutAdapter.placeOrder(credentials(true), marketOrder()))
                .isInstanceOf(ResourceAccessException.class);
    }

    private BybitBrokerExecutionAdapter shortTimeoutAdapter() {
        TradingEngineProperties properties = new TradingEngineProperties();
        properties.setBybitLiveBaseUrl(liveServer.baseUrl());
        properties.setBybitDemoBaseUrl(demoServer.baseUrl());
        properties.setBybitRecvWindowMillis(RECV_WINDOW_MILLIS);
        properties.setBybitConnectTimeoutMillis(500L);
        properties.setBybitReadTimeoutMillis(200L);
        return new BybitBrokerExecutionAdapter(properties, JSON_MAPPER, runtimeConfigPort(), 0);
    }

    private static void assertSignature(LoggedRequest request, String payload) {
        String timestamp = request.getHeader(BybitProtocolConstants.X_BAPI_TIMESTAMP);
        assertThat(request.getHeader(BybitProtocolConstants.X_BAPI_API_KEY)).isEqualTo(API_KEY);
        assertThat(request.getHeader(BybitProtocolConstants.X_BAPI_RECV_WINDOW))
                .isEqualTo(Long.toString(RECV_WINDOW_MILLIS));
        assertThat(request.getHeader(BybitProtocolConstants.X_BAPI_SIGN))
                .isEqualTo(BybitV5Signer.sign(API_KEY, API_SECRET, Long.parseLong(timestamp),
                        RECV_WINDOW_MILLIS, payload));
    }

    private static LoggedRequest requestFor(WireMockServer server, BybitV5Endpoint endpoint) {
        return server.getAllServeEvents().stream()
                .map(com.github.tomakehurst.wiremock.stubbing.ServeEvent::getRequest)
                .filter(request -> request.getUrl().contains(endpoint.path()))
                .findFirst()
                .orElseThrow();
    }

    private static ResponseDefinitionBuilder jsonResponse(JsonNode body) {
        try {
            return aResponse().withStatus(200).withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .withBody(JSON_MAPPER.writeValueAsString(body));
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static JsonNode walletBalanceResponse(String balance) {
        ObjectNode response = responseRoot(SUCCESS_CODE);
        response.putObject(RESULT_KEY).put(BybitProtocolConstants.TOTAL_AVAILABLE_BALANCE_KEY, balance);
        return response;
    }

    private static JsonNode walletCoinBalanceResponse() {
        ObjectNode response = responseRoot(SUCCESS_CODE);
        ObjectNode wallet = response.putObject(RESULT_KEY).putArray(BybitProtocolConstants.LIST_KEY)
                .addObject();
        wallet.putArray(BybitProtocolConstants.COIN_KEY).addObject()
                .put(BybitProtocolConstants.COIN_KEY, BybitApiValues.USDT)
                .put(BybitProtocolConstants.AVAILABLE_TO_WITHDRAW_KEY, COIN_BALANCE_RESPONSE_VALUE);
        return response;
    }

    private static JsonNode orderCreatedResponse() {
        ObjectNode response = responseRoot(SUCCESS_CODE);
        response.putObject(RESULT_KEY).put(ORDER_ID_KEY, EXCHANGE_ORDER_ID);
        return response;
    }

    private static JsonNode filledOrderResponse() {
        ObjectNode order = JSON_MAPPER.createObjectNode();
        order.put(ORDER_STATUS_KEY, FILLED_STATUS);
        order.put(CUM_EXEC_QTY_KEY, FILLED_QUANTITY);
        order.put(AVG_PRICE_KEY, FILLED_AVERAGE_PRICE);
        order.put(CUM_EXEC_FEE_KEY, FILLED_COMMISSION);
        ObjectNode response = responseRoot(SUCCESS_CODE);
        response.putObject(RESULT_KEY).putArray(BybitProtocolConstants.LIST_KEY).add(order);
        return response;
    }

    private static JsonNode filledOrderResponseWithId() {
        ObjectNode order = JSON_MAPPER.createObjectNode();
        order.put(ORDER_ID_KEY, EXCHANGE_ORDER_ID);
        order.put(ORDER_STATUS_KEY, FILLED_STATUS);
        order.put(CUM_EXEC_QTY_KEY, FILLED_QUANTITY);
        order.put(AVG_PRICE_KEY, FILLED_AVERAGE_PRICE);
        order.put(CUM_EXEC_FEE_KEY, FILLED_COMMISSION);
        ObjectNode response = responseRoot(SUCCESS_CODE);
        response.putObject(RESULT_KEY).putArray(BybitProtocolConstants.LIST_KEY).add(order);
        return response;
    }

    private static JsonNode emptyOrderListResponse() {
        ObjectNode response = responseRoot(SUCCESS_CODE);
        response.putObject(RESULT_KEY).putArray(BybitProtocolConstants.LIST_KEY);
        return response;
    }

    private static JsonNode executedOrderResponse(String status, String rejectReason) {
        ObjectNode order = JSON_MAPPER.createObjectNode();
        order.put(ORDER_STATUS_KEY, status);
        order.put(CUM_EXEC_QTY_KEY, BigDecimal.ZERO.toPlainString());
        order.put(AVG_PRICE_KEY, BigDecimal.ZERO.toPlainString());
        order.put(CUM_EXEC_FEE_KEY, BigDecimal.ZERO.toPlainString());
        if (rejectReason != null) {
            order.put(BybitProtocolConstants.REJECT_REASON_KEY, rejectReason);
        }
        ObjectNode response = responseRoot(SUCCESS_CODE);
        response.putObject(RESULT_KEY).putArray(BybitProtocolConstants.LIST_KEY).add(order);
        return response;
    }

    private static JsonNode exchangeResponse(int retCode, String retMsg) {
        ObjectNode response = responseRoot(retCode);
        response.put(RET_MSG_KEY, retMsg);
        return response;
    }

    private static ObjectNode responseRoot(int retCode) {
        ObjectNode response = JSON_MAPPER.createObjectNode();
        response.put(RET_CODE_KEY, retCode);
        return response;
    }

    private static DecryptedBrokerCredentials credentials(boolean paper) {
        return Instancio.of(DecryptedBrokerCredentials.class)
                .set(Select.field(DecryptedBrokerCredentials.class, "brokerClientId"), 17L)
                .set(Select.field(DecryptedBrokerCredentials.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(DecryptedBrokerCredentials.class, "apiKey"), API_KEY)
                .set(Select.field(DecryptedBrokerCredentials.class, "apiSecret"), API_SECRET)
                .set(Select.field(DecryptedBrokerCredentials.class, "paper"), paper)
                .set(Select.field(DecryptedBrokerCredentials.class, "marketCategory"), CATEGORY)
                .create();
    }

    private static PlaceOrderCommand marketOrder() {
        return Instancio.of(PlaceOrderCommand.class)
                .set(Select.field(PlaceOrderCommand.class, "brokerClientId"), 17L)
                .set(Select.field(PlaceOrderCommand.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(PlaceOrderCommand.class, "symbol"), SYMBOL)
                .set(Select.field(PlaceOrderCommand.class, "clientOrderId"), CLIENT_MARKET_ORDER_ID)
                .set(Select.field(PlaceOrderCommand.class, "side"), OrderSide.BUY)
                .set(Select.field(PlaceOrderCommand.class, "orderType"), OrderType.MARKET)
                .set(Select.field(PlaceOrderCommand.class, "timeInForce"), TimeInForce.GTC)
                .set(Select.field(PlaceOrderCommand.class, "quantity"), new BigDecimal(FILLED_QUANTITY))
                .set(Select.field(PlaceOrderCommand.class, "price"), null)
                .set(Select.field(PlaceOrderCommand.class, "stopPrice"), null)
                .set(Select.field(PlaceOrderCommand.class, "reduceOnly"), false)
                .create();
    }

    private static AmendStopLossCommand amendCommand() {
        return Instancio.of(AmendStopLossCommand.class)
                .set(Select.field(AmendStopLossCommand.class, "brokerClientId"), 17L)
                .set(Select.field(AmendStopLossCommand.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(AmendStopLossCommand.class, "symbol"), SYMBOL)
                .set(Select.field(AmendStopLossCommand.class, "exchangeOrderId"), EXCHANGE_ORDER_ID)
                .set(Select.field(AmendStopLossCommand.class, "newStopPrice"), new BigDecimal(AMENDED_STOP_PRICE))
                .create();
    }

    private static RuntimeConfigPort runtimeConfigPort() {
        AlgotradingRuntimeConfig config = Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), 91L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), 17L)
                .set(Select.field(AlgotradingRuntimeConfig.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "symbol"), SYMBOL)
                .create();
        return runtimeConfigPort(List.of(config));
    }

    private static RuntimeConfigPort emptyRuntimeConfigPort() {
        return runtimeConfigPort(List.of());
    }

    private static RuntimeConfigPort runtimeConfigPort(List<AlgotradingRuntimeConfig> configs) {
        return new RuntimeConfigPort() {
            @Override
            public List<AlgotradingRuntimeConfig> loadActiveConfigs() {
                return configs;
            }

            @Override
            public Optional<AlgotradingRuntimeConfig> loadConfig(long algotradingId) {
                return configs.stream().filter(config -> config.algotradingId() == algotradingId).findFirst();
            }

            @Override
            public void reportWorkerStatus(long algotradingId,
                                           rv.trading.strategy.contracts.enums.AlgotradingStatus status,
                                           String errorMessage) {
            }
        };
    }

}
