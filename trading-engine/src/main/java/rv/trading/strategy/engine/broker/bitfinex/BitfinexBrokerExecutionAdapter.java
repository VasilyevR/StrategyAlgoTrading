package rv.trading.strategy.engine.broker.bitfinex;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.engine.broker.BrokerTradingAdapter;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.config.TradingEngineProperties;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.Optional;

import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.EMPTY_JSON_OBJECT;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.MARGIN_INFO_PAYLOAD_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.MARGIN_NET_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_CID_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_ID_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.WALLET_AVAILABLE_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.WALLET_BALANCE_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.WALLET_CURRENCY_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.WALLET_TYPE_EXCHANGE;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.WALLET_TYPE_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings.MARKET_FILL_POLL_ATTEMPTS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings.MARKET_FILL_POLL_DELAY_MILLIS;

@Slf4j
@Component
public class BitfinexBrokerExecutionAdapter implements BrokerTradingAdapter {

    private final RuntimeConfigPort runtimeConfigPort;

    private final BitfinexSignedHttpClient httpClient;

    private final BitfinexPayloadMapper payloadMapper;

    private final BitfinexResponseHandler responseHandler;

    private final long marketFillPollDelayMillis;

    @Autowired
    public BitfinexBrokerExecutionAdapter(TradingEngineProperties properties,
                                          JsonMapper jsonMapper,
                                          RuntimeConfigPort runtimeConfigPort) {
        this(properties, jsonMapper, runtimeConfigPort, MARKET_FILL_POLL_DELAY_MILLIS);
    }

    BitfinexBrokerExecutionAdapter(TradingEngineProperties properties,
                                   JsonMapper jsonMapper,
                                   RuntimeConfigPort runtimeConfigPort,
                                   long marketFillPollDelayMillis) {
        this.runtimeConfigPort = runtimeConfigPort;
        payloadMapper = new BitfinexPayloadMapper(jsonMapper);
        responseHandler = new BitfinexResponseHandler(payloadMapper);
        httpClient = new BitfinexSignedHttpClient(properties, jsonMapper);
        this.marketFillPollDelayMillis = marketFillPollDelayMillis;
    }

    @Override
    public BrokerCode brokerCode() {
        return BrokerCode.BITFINEX;
    }

    @Override
    public BigDecimal getAvailableBalance(DecryptedBrokerCredentials credentials,
                                          long instrumentPairId) {
        if (payloadMapper.isSpot(credentials)) {
            return fetchSpotAvailableBalance(credentials, instrumentPairId);
        }
        return fetchMarginAvailableBalance(credentials);
    }

    @Override
    public OrderExecutionReceipt placeOrder(DecryptedBrokerCredentials credentials,
                                            PlaceOrderCommand command) {
        boolean spot = payloadMapper.isSpot(credentials);
        ObjectNode body = payloadMapper.placeOrderPayload(command, spot);
        JsonNode response;
        try {
            response = httpClient.post(credentials, BitfinexEndpoints.ORDER_SUBMIT, payloadMapper.serialize(body));
        } catch (ResourceAccessException exception) {
            log.warn("Transient I/O error placing Bitfinex order, attempting reconciliation by clientOrderId={}",
                    command.clientOrderId());
            OrderExecutionReceipt reconciled = tryReconcileByClientOrderId(credentials, command);
            if (reconciled != null) {
                log.info("Reconciled timed-out Bitfinex order: clientOrderId={}, orderId={}, status={}",
                        command.clientOrderId(), reconciled.exchangeOrderId(), reconciled.status());
                return reconciled;
            }
            throw exception;
        }
        return handleSubmitResponse(credentials, command, response);
    }

    @Override
    public void amendStopLoss(DecryptedBrokerCredentials credentials,
                              AmendStopLossCommand command) {
        ObjectNode body = payloadMapper.amendStopLossPayload(command);
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BitfinexEndpoints.ORDER_UPDATE, payloadMapper.serialize(body)));
        if (response == null || !responseHandler.isNotificationSuccess(response)) {
            throw new IllegalStateException(
                    BitfinexEndpoints.ORDER_UPDATE + " failed: " + responseHandler.extractErrorMessage(response));
        }
    }

    @Override
    public void cancelOrder(DecryptedBrokerCredentials credentials,
                            long instrumentPairId,
                            String exchangeOrderId) {
        ObjectNode body = payloadMapper.cancelOrderPayload(exchangeOrderId);
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BitfinexEndpoints.ORDER_CANCEL, payloadMapper.serialize(body)));
        if (response == null) {
            throw new IllegalStateException(BitfinexEndpoints.ORDER_CANCEL + " returned empty response");
        }
        if (responseHandler.isNotificationSuccess(response)) {
            return;
        }
        String message = responseHandler.extractErrorMessage(response);
        if (responseHandler.isAlreadyCanceledOrMissing(message)) {
            log.info("Bitfinex order {} already canceled or missing: {}", exchangeOrderId, message);
            return;
        }
        throw new IllegalStateException(BitfinexEndpoints.ORDER_CANCEL + " failed: " + message);
    }

    @Override
    public Optional<OrderExecutionReceipt> fetchOrderReceipt(DecryptedBrokerCredentials credentials,
                                                             String symbol,
                                                             String exchangeOrderId) {
        if (exchangeOrderId == null || exchangeOrderId.isBlank()) {
            return Optional.empty();
        }
        String tradingSymbol = BitfinexSymbolNormalizer.toTradingSymbol(symbol);
        String body = payloadMapper.serialize(payloadMapper.queryOrdersByIdPayload(exchangeOrderId));
        JsonNode orderArray = findFirstOrder(credentials, tradingSymbol, body);
        if (orderArray == null) {
            return Optional.empty();
        }
        return Optional.of(responseHandler.parseOrderReceipt(orderArray));
    }

    @Override
    public void setLeverage(DecryptedBrokerCredentials credentials, String symbol, int leverage) {
        log.debug("Skipping setLeverage for Bitfinex symbol={} leverage={}", symbol, leverage);
    }

    private BigDecimal fetchMarginAvailableBalance(DecryptedBrokerCredentials credentials) {
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BitfinexEndpoints.MARGIN_INFO_BASE, EMPTY_JSON_OBJECT));
        if (response == null || !response.isArray() || response.size() <= MARGIN_INFO_PAYLOAD_INDEX) {
            return BigDecimal.ZERO;
        }
        JsonNode payload = response.get(MARGIN_INFO_PAYLOAD_INDEX);
        if (payload == null || !payload.isArray() || payload.size() <= MARGIN_NET_INDEX) {
            return BigDecimal.ZERO;
        }
        BigDecimal marginNet = payloadMapper.decimalOrZero(payload.get(MARGIN_NET_INDEX));
        return marginNet.signum() > 0 ? marginNet : BigDecimal.ZERO;
    }

    private BigDecimal fetchSpotAvailableBalance(DecryptedBrokerCredentials credentials,
                                                 long instrumentPairId) {
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BitfinexEndpoints.WALLETS, EMPTY_JSON_OBJECT));
        if (response == null || !response.isArray()) {
            return BigDecimal.ZERO;
        }
        String quoteCurrency = resolveQuoteCurrency(instrumentPairId);
        for (JsonNode row : response) {
            if (!isMatchingExchangeWallet(row, quoteCurrency)) {
                continue;
            }
            BigDecimal available = row.size() > WALLET_AVAILABLE_INDEX
                    ? payloadMapper.decimalOrNull(row.get(WALLET_AVAILABLE_INDEX))
                    : null;
            if (available == null && row.size() > WALLET_BALANCE_INDEX) {
                available = payloadMapper.decimalOrNull(row.get(WALLET_BALANCE_INDEX));
            }
            return available != null && available.signum() > 0 ? available : BigDecimal.ZERO;
        }
        return BigDecimal.ZERO;
    }

    private OrderExecutionReceipt handleSubmitResponse(DecryptedBrokerCredentials credentials,
                                                       PlaceOrderCommand command,
                                                       JsonNode response) {
        if (response == null) {
            return responseHandler.rejected("Empty Bitfinex response", false);
        }
        if (responseHandler.isErrorArray(response) || responseHandler.isNotificationError(response)) {
            String message = responseHandler.extractErrorMessage(response);
            return responseHandler.rejected(message, responseHandler.isInsufficientFunds(message));
        }
        JsonNode orderArray = responseHandler.extractOrderArray(response);
        if (orderArray == null || orderArray.size() <= ORDER_ID_INDEX) {
            return responseHandler.rejected("Missing order payload in Bitfinex response", false);
        }
        String exchangeOrderId = orderArray.get(ORDER_ID_INDEX).asString();
        if (command.orderType() == OrderType.STOP) {
            return responseHandler.openReceipt(exchangeOrderId);
        }
        if (command.orderType() == OrderType.MARKET) {
            OrderExecutionReceipt submitReceipt = responseHandler.parseOrderReceipt(orderArray);
            if (isTerminal(submitReceipt.status())) {
                return submitReceipt;
            }
            return pollMarketOrderReceipt(credentials, command.symbol(), exchangeOrderId);
        }
        return responseHandler.openReceipt(exchangeOrderId);
    }

    private OrderExecutionReceipt pollMarketOrderReceipt(DecryptedBrokerCredentials credentials,
                                                         String symbol,
                                                         String exchangeOrderId) {
        OrderExecutionReceipt lastReceipt = null;
        for (int attempt = 1; attempt <= MARKET_FILL_POLL_ATTEMPTS; attempt++) {
            Optional<OrderExecutionReceipt> fetched = fetchOrderReceipt(credentials, symbol, exchangeOrderId);
            if (fetched.isPresent()) {
                lastReceipt = fetched.get();
                if (isTerminal(lastReceipt.status())) {
                    return lastReceipt;
                }
            }
            if (attempt < MARKET_FILL_POLL_ATTEMPTS && !sleepBeforePoll()) {
                break;
            }
        }
        return lastReceipt == null ? responseHandler.openReceipt(exchangeOrderId) : lastReceipt;
    }

    private OrderExecutionReceipt tryReconcileByClientOrderId(DecryptedBrokerCredentials credentials,
                                                              PlaceOrderCommand command) {
        if (command.clientOrderId() == null || command.clientOrderId().isBlank()) {
            return null;
        }
        long expectedCid = BitfinexClientOrderIdMapper.toCid(command.clientOrderId());
        String tradingSymbol = BitfinexSymbolNormalizer.toTradingSymbol(command.symbol());
        try {
            JsonNode orderArray = findOrderByCid(credentials, tradingSymbol, expectedCid);
            if (orderArray == null) {
                return null;
            }
            OrderExecutionReceipt receipt = responseHandler.parseOrderReceipt(orderArray);
            if (command.orderType() == OrderType.MARKET && !isTerminal(receipt.status())) {
                return pollMarketOrderReceipt(credentials, command.symbol(), receipt.exchangeOrderId());
            }
            return receipt;
        } catch (RuntimeException lookupException) {
            log.warn("Failed to reconcile Bitfinex order by clientOrderId={}: {}",
                    command.clientOrderId(), lookupException.getMessage());
            return null;
        }
    }

    private JsonNode findFirstOrder(DecryptedBrokerCredentials credentials,
                                    String tradingSymbol,
                                    String jsonBody) {
        JsonNode active = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BitfinexEndpoints.orders(tradingSymbol), jsonBody));
        if (active != null && active.isArray() && !active.isEmpty() && active.get(0).isArray()) {
            return active.get(0);
        }
        JsonNode history = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BitfinexEndpoints.ordersHistory(tradingSymbol), jsonBody));
        if (history != null && history.isArray() && !history.isEmpty() && history.get(0).isArray()) {
            return history.get(0);
        }
        return null;
    }

    private JsonNode findOrderByCid(DecryptedBrokerCredentials credentials,
                                    String tradingSymbol,
                                    long expectedCid) {
        JsonNode activeMatch = searchByCid(credentials, BitfinexEndpoints.orders(tradingSymbol), expectedCid);
        if (activeMatch != null) {
            return activeMatch;
        }
        return searchByCid(credentials, BitfinexEndpoints.ordersHistory(tradingSymbol), expectedCid);
    }

    private JsonNode searchByCid(DecryptedBrokerCredentials credentials,
                                 String path,
                                 long expectedCid) {
        JsonNode orders = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, path, EMPTY_JSON_OBJECT));
        if (orders == null || !orders.isArray()) {
            return null;
        }
        for (JsonNode order : orders) {
            if (order.isArray() && order.size() > ORDER_CID_INDEX
                    && order.get(ORDER_CID_INDEX).asLong(-1L) == expectedCid) {
                return order;
            }
        }
        return null;
    }

    private boolean sleepBeforePoll() {
        if (marketFillPollDelayMillis <= 0L) {
            return true;
        }
        try {
            Thread.sleep(marketFillPollDelayMillis);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private String resolveQuoteCurrency(long instrumentPairId) {
        return runtimeConfigPort.loadActiveConfigs().stream()
                .filter(config -> config.instrumentPairId() == instrumentPairId)
                .map(AlgotradingRuntimeConfig::symbol)
                .findFirst()
                .map(BitfinexSymbolNormalizer::extractQuoteCurrency)
                .orElse(BitfinexProtocolConstants.QUOTE_USD);
    }

    private static boolean isMatchingExchangeWallet(JsonNode row, String quoteCurrency) {
        if (row == null || !row.isArray() || row.size() <= WALLET_CURRENCY_INDEX) {
            return false;
        }
        String walletType = row.get(WALLET_TYPE_INDEX).asString();
        String currency = row.get(WALLET_CURRENCY_INDEX).asString();
        return WALLET_TYPE_EXCHANGE.equalsIgnoreCase(walletType)
                && quoteCurrency.equalsIgnoreCase(currency);
    }

    private static boolean isTerminal(OrderStatus status) {
        return status == OrderStatus.FILLED
                || status == OrderStatus.CANCELED
                || status == OrderStatus.REJECTED;
    }
}
