package rv.trading.strategy.engine.broker.bybit;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.engine.broker.BrokerTradingAdapter;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.function.Supplier;

import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.*;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.*;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.*;
import static rv.trading.strategy.engine.broker.bybit.BybitRequestSettings.*;

@Component
public class BybitBrokerExecutionAdapter implements BrokerTradingAdapter {
    private final TradingEngineProperties properties;
    private final JsonMapper jsonMapper;
    private final RuntimeConfigPort runtimeConfigPort;
    private final RestClient liveRestClient;
    private final RestClient demoRestClient;

    public BybitBrokerExecutionAdapter(TradingEngineProperties properties,
                                       JsonMapper jsonMapper,
                                       RuntimeConfigPort runtimeConfigPort) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.runtimeConfigPort = runtimeConfigPort;
        JdkClientHttpRequestFactory requestFactory = createRequestFactory();
        this.liveRestClient = RestClient.builder()
                .baseUrl(properties.getBybitLiveBaseUrl())
                .requestFactory(requestFactory)
                .build();
        this.demoRestClient = RestClient.builder()
                .baseUrl(properties.getBybitDemoBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public BrokerCode brokerCode() {
        return BrokerCode.BYBIT;
    }

    @Override
    public BigDecimal getAvailableBalance(DecryptedBrokerCredentials credentials,
                                          long instrumentPairId) {
        String queryString = ACCOUNT_TYPE_PARAM + QUERY_EQUALS + UNIFIED;
        JsonNode response = signedGet(credentials, BybitV5Endpoint.GET_WALLET, queryString);
        if (response == null) {
            return BigDecimal.ZERO;
        }
        JsonNode result = response.path(RESULT_KEY);
        JsonNode totalAvailable = result.path(TOTAL_AVAILABLE_BALANCE_KEY);
        if (!totalAvailable.isMissingNode() && !totalAvailable.isNull()) {
            return decimal(totalAvailable);
        }
        JsonNode list = result.path(LIST_KEY);
        if (!list.isArray()) {
            return BigDecimal.ZERO;
        }
        for (JsonNode wallet : list) {
            JsonNode walletAvailable = wallet.path(TOTAL_AVAILABLE_BALANCE_KEY);
            if (!walletAvailable.isMissingNode() && !walletAvailable.isNull()) {
                return decimal(walletAvailable);
            }
            JsonNode coins = wallet.path(COIN_KEY);
            if (!coins.isArray()) {
                continue;
            }
            for (JsonNode coin : coins) {
                if (USDT.equals(coin.path(COIN_KEY).asString())) {
                    JsonNode available = coin.path(AVAILABLE_TO_WITHDRAW_KEY);
                    if (available.isMissingNode() || available.isNull()) {
                        available = coin.path(WALLET_BALANCE_KEY);
                    }
                    return decimal(available);
                }
            }
        }
        return BigDecimal.ZERO;
    }

    @Override
    public OrderExecutionReceipt placeOrder(DecryptedBrokerCredentials credentials,
                                            PlaceOrderCommand command) {
        String category = category(credentials);
        ObjectNode body = jsonMapper.createObjectNode();
        body.put(CATEGORY_PARAM, category);
        body.put(SYMBOL_PARAM, command.symbol());
        body.put(SIDE_KEY, bybitSide(command.side()));
        body.put(QUANTITY_KEY, command.quantity().toPlainString());
        body.put(ORDER_LINK_ID_KEY, command.clientOrderId());

        switch (command.orderType()) {
            case MARKET -> body.put(ORDER_TYPE_KEY, MARKET_ORDER_TYPE);
            case STOP -> {
                body.put(ORDER_TYPE_KEY, MARKET_ORDER_TYPE);
                body.put(TRIGGER_PRICE_KEY, command.stopPrice().toPlainString());
                body.put(TRIGGER_DIRECTION_KEY, command.side() == OrderSide.SELL
                        ? TRIGGER_DIRECTION_DECREASING
                        : TRIGGER_DIRECTION_INCREASING);
                body.put(REDUCE_ONLY_KEY, true);
            }
            case LIMIT -> {
                body.put(ORDER_TYPE_KEY, LIMIT_ORDER_TYPE);
                body.put(PRICE_KEY, command.price().toPlainString());
                body.put(TIME_IN_FORCE_KEY, command.timeInForce().name());
            }
            case STOP_LIMIT -> throw new IllegalArgumentException(UNSUPPORTED_ORDER_TYPE + command.orderType());
        }
        if (command.orderType() != OrderType.STOP && command.reduceOnly()) {
            body.put(REDUCE_ONLY_KEY, true);
        }

        JsonNode response = signedPost(credentials, BybitV5Endpoint.CREATE_ORDER, serialize(body));
        if (response == null) {
            return rejected(EMPTY_BYBIT_RESPONSE, false);
        }
        int retCode = response.path(RET_CODE_KEY).asInt(-1);
        if (retCode != 0) {
            return rejected(response.path(RET_MSG_KEY).asString(), INSUFFICIENT_FUNDS_RET_CODES.contains(retCode));
        }
        String orderId = response.path(RESULT_KEY).path(ORDER_ID_KEY).asString();
        if (command.orderType() == OrderType.STOP) {
            return new OrderExecutionReceipt(orderId, OrderStatus.OPEN, BigDecimal.ZERO,
                    null, BigDecimal.ZERO, null, null);
        }
        if (command.orderType() == OrderType.MARKET) {
            JsonNode executed = queryExecutedOrder(credentials, category, command.symbol(), orderId);
            if (executed != null && FILLED_STATUS.equalsIgnoreCase(executed.path(ORDER_STATUS_KEY).asString())) {
                return new OrderExecutionReceipt(orderId, OrderStatus.FILLED,
                        decimal(executed.path(CUM_EXEC_QTY_KEY)), decimal(executed.path(AVG_PRICE_KEY)),
                        decimal(executed.path(CUM_EXEC_FEE_KEY)), USDT, null);
            }
        }
        return new OrderExecutionReceipt(orderId, OrderStatus.OPEN, BigDecimal.ZERO,
                null, BigDecimal.ZERO, null, null);
    }

    @Override
    public void amendStopLoss(DecryptedBrokerCredentials credentials,
                              AmendStopLossCommand command) {
        ObjectNode body = jsonMapper.createObjectNode();
        body.put(CATEGORY_PARAM, category(credentials));
        body.put(SYMBOL_PARAM, command.symbol());
        body.put(ORDER_ID_PARAM, command.exchangeOrderId());
        body.put(TRIGGER_PRICE_KEY, command.newStopPrice().toPlainString());

        requireSuccess(executeWithRetry(() -> signedPost(credentials, BybitV5Endpoint.AMEND_ORDER, serialize(body))),
                BybitV5Endpoint.AMEND_ORDER);
    }

    @Override
    public void cancelOrder(DecryptedBrokerCredentials credentials,
                            long instrumentPairId,
                            String exchangeOrderId) {
        String symbol = runtimeConfigPort.loadActiveConfigs().stream()
                .filter(config -> config.instrumentPairId() == instrumentPairId)
                .map(AlgotradingRuntimeConfig::symbol)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(MISSING_INSTRUMENT_CONFIG + instrumentPairId));
        ObjectNode body = jsonMapper.createObjectNode();
        body.put(CATEGORY_PARAM, category(credentials));
        body.put(SYMBOL_PARAM, symbol);
        body.put(ORDER_ID_PARAM, exchangeOrderId);

        requireSuccess(executeWithRetry(() -> signedPost(credentials, BybitV5Endpoint.CANCEL_ORDER, serialize(body))),
                BybitV5Endpoint.CANCEL_ORDER);
    }

    @Override
    public java.util.Optional<OrderExecutionReceipt> fetchOrderReceipt(
            DecryptedBrokerCredentials credentials, String symbol, String exchangeOrderId) {
        if (exchangeOrderId == null || exchangeOrderId.isBlank()) {
            return java.util.Optional.empty();
        }
        JsonNode row = queryExecutedOrder(credentials, category(credentials), symbol, exchangeOrderId);
        if (row == null) {
            return java.util.Optional.empty();
        }
        String rawStatus = row.path(ORDER_STATUS_KEY).asString();
        OrderStatus mappedStatus = mapBybitOrderStatus(rawStatus);
        return java.util.Optional.of(new OrderExecutionReceipt(
                exchangeOrderId,
                mappedStatus,
                decimal(row.path(CUM_EXEC_QTY_KEY)),
                decimal(row.path(AVG_PRICE_KEY)),
                decimal(row.path(CUM_EXEC_FEE_KEY)),
                USDT,
                mappedStatus == OrderStatus.REJECTED ? row.path(REJECT_REASON_KEY).asString() : null
        ));
    }

    private static OrderStatus mapBybitOrderStatus(String rawStatus) {
        if (rawStatus == null) {
            return OrderStatus.OPEN;
        }
        return switch (rawStatus) {
            case FILLED_STATUS -> OrderStatus.FILLED;
            case CANCELED_STATUS, DEACTIVATED_STATUS -> OrderStatus.CANCELED;
            case REJECTED_STATUS -> OrderStatus.REJECTED;
            case PARTIALLY_FILLED_STATUS -> OrderStatus.PARTIALLY_FILLED;
            default -> OrderStatus.OPEN;
        };
    }

    private JsonNode signedGet(DecryptedBrokerCredentials credentials,
                               BybitV5Endpoint endpoint,
                               String queryString) {

        return executeWithRetry(() -> {
            long timestamp = Instant.now().toEpochMilli();
            String signature = BybitV5Signer.sign(credentials.apiKey(), credentials.apiSecret(),
                    timestamp, properties.getBybitRecvWindowMillis(), queryString);
            URI uri = URI.create(endpoint.path() + QUESTION_MARK + queryString);

            return restClient(credentials).get()
                    .uri(uri)
                    .header(X_BAPI_API_KEY, credentials.apiKey())
                    .header(X_BAPI_TIMESTAMP, Long.toString(timestamp))
                    .header(X_BAPI_RECV_WINDOW, Long.toString(properties.getBybitRecvWindowMillis()))
                    .header(X_BAPI_SIGN, signature)
                    .retrieve()
                    .body(JsonNode.class);
        });
    }

    private JsonNode signedPost(DecryptedBrokerCredentials credentials,
                                BybitV5Endpoint endpoint,
                                String jsonBody) {
        long timestamp = Instant.now().toEpochMilli();
        String signature = BybitV5Signer.sign(credentials.apiKey(), credentials.apiSecret(),
                timestamp, properties.getBybitRecvWindowMillis(), jsonBody);
        return restClient(credentials).post()
                .uri(endpoint.path())
                .header(X_BAPI_API_KEY, credentials.apiKey())
                .header(X_BAPI_TIMESTAMP, Long.toString(timestamp))
                .header(X_BAPI_RECV_WINDOW, Long.toString(properties.getBybitRecvWindowMillis()))
                .header(X_BAPI_SIGN, signature)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(jsonBody.getBytes(StandardCharsets.UTF_8))
                .retrieve()
                .body(JsonNode.class);
    }

    private JsonNode queryExecutedOrder(DecryptedBrokerCredentials credentials,
                                        String category,
                                        String symbol,
                                        String orderId) {
        String queryString = CATEGORY_PARAM + QUERY_EQUALS + category + QUERY_SEPARATOR
                + SYMBOL_PARAM + QUERY_EQUALS + symbol + QUERY_SEPARATOR
                + ORDER_ID_PARAM + QUERY_EQUALS + orderId;
        JsonNode realtime = signedGet(credentials, BybitV5Endpoint.REALTIME_ORDER, queryString);
        JsonNode row = firstListRow(realtime);
        if (row != null) {
            return row;
        }
        return firstListRow(signedGet(credentials, BybitV5Endpoint.HISTORY_ORDER, queryString));
    }

    private static JdkClientHttpRequestFactory createRequestFactory() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

    private JsonNode executeWithRetry(Supplier<JsonNode> request) {
        ResourceAccessException lastException = null;
        for (int attempt = 1; attempt <= TRANSIENT_RETRY_ATTEMPTS; attempt++) {
            try {
                return request.get();
            } catch (ResourceAccessException exception) {
                lastException = exception;
                if (attempt == TRANSIENT_RETRY_ATTEMPTS) {
                    throw exception;
                }
                sleepBeforeRetry(attempt);
            }
        }
        throw lastException;
    }

    private static void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BASE_DELAY_MILLIS * attempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(INTERRUPTED_RETRY, interrupted);
        }
    }

    private static JsonNode firstListRow(JsonNode response) {
        if (response == null) {
            return null;
        }
        JsonNode list = response.path(RESULT_KEY).path(LIST_KEY);
        return list.isArray() && !list.isEmpty() ? list.get(0) : null;
    }

    private RestClient restClient(DecryptedBrokerCredentials credentials) {
        return credentials.paper() ? demoRestClient : liveRestClient;
    }

    private static String category(DecryptedBrokerCredentials credentials) {
        return credentials.marketCategory() == null || credentials.marketCategory().isBlank()
                ? LINEAR
                : credentials.marketCategory();
    }

    private String serialize(ObjectNode body) {
        try {
            return jsonMapper.writeValueAsString(body);
        } catch (JacksonException exception) {
            throw new IllegalStateException(JSON_SERIALIZATION_ERROR, exception);
        }
    }

    private static String bybitSide(OrderSide side) {
        return switch (side) {
            case BUY -> BUY_SIDE;
            case SELL -> SELL_SIDE;
        };
    }

    private static BigDecimal decimal(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return BigDecimal.ZERO;
        }
        String value = node.asString();
        if (value == null || value.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            return BigDecimal.ZERO;
        }
    }

    private static void requireSuccess(JsonNode response, BybitV5Endpoint endpoint) {
        if (response == null) {
            throw new IllegalStateException(endpoint + EMPTY_ENDPOINT_RESPONSE_SUFFIX);
        }
        if (response.path(RET_CODE_KEY).asInt(-1) != 0) {
            throw new IllegalStateException(endpoint + ENDPOINT_FAILURE_SEPARATOR
                    + response.path(RET_MSG_KEY).asString());
        }
    }

    private static OrderExecutionReceipt rejected(String reason, boolean insufficientFunds) {
        return new OrderExecutionReceipt(null, OrderStatus.REJECTED, BigDecimal.ZERO,
                null, BigDecimal.ZERO, null, reason, insufficientFunds);
    }
}
