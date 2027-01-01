package rv.trading.strategy.engine.broker.bybit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.engine.broker.BrokerTradingAdapter;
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
import java.util.Locale;
import java.util.Optional;

import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.LINEAR;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.UNIFIED;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.USDT;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorCodes.DUPLICATE_ORDER_LINK_ID_RET_CODE;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorCodes.INSUFFICIENT_FUNDS_RET_CODES;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorCodes.LEVERAGE_NOT_MODIFIED_RET_CODE;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorCodes.PORTFOLIO_MARGIN_LEVERAGE_RET_CODE;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.EMPTY_BYBIT_RESPONSE;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.EMPTY_ENDPOINT_RESPONSE_SUFFIX;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.ENDPOINT_FAILURE_SEPARATOR;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.MISSING_INSTRUMENT_CONFIG;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ACCOUNT_TYPE_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.AVAILABLE_TO_WITHDRAW_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.BONUS_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.COIN_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.CUM_EXEC_FEE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.CUM_EXEC_QTY_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.EQUITY_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.LOCKED_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_ID_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_STATUS_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.QUERY_EQUALS;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.RET_CODE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.RET_MSG_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.RESULT_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TOTAL_AVAILABLE_BALANCE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TOTAL_EQUITY_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TOTAL_INITIAL_MARGIN_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TOTAL_MARGIN_BALANCE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TOTAL_ORDER_IM_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TOTAL_POSITION_IM_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.WALLET_BALANCE_KEY;

@Slf4j
@Component
public class BybitBrokerExecutionAdapter implements BrokerTradingAdapter {

    private static final long MARKET_FILL_POLL_DELAY_MILLIS = 200L;

    private static final int MARKET_FILL_POLL_ATTEMPTS = 3;

    private final RuntimeConfigPort runtimeConfigPort;

    private final BybitSignedHttpClient httpClient;

    private final BybitPayloadMapper payloadMapper;

    private final BybitResponseHandler responseHandler;

    private final BybitExecutedOrderLookup executedOrderLookup;

    private final long marketFillPollDelayMillis;

    @Autowired
    public BybitBrokerExecutionAdapter(TradingEngineProperties properties,
                                       JsonMapper jsonMapper,
                                       RuntimeConfigPort runtimeConfigPort) {
        this(properties, jsonMapper, runtimeConfigPort, MARKET_FILL_POLL_DELAY_MILLIS);
    }

    BybitBrokerExecutionAdapter(TradingEngineProperties properties,
                                JsonMapper jsonMapper,
                                RuntimeConfigPort runtimeConfigPort,
                                long marketFillPollDelayMillis) {
        this.runtimeConfigPort = runtimeConfigPort;
        payloadMapper = new BybitPayloadMapper(jsonMapper);
        responseHandler = new BybitResponseHandler();
        httpClient = new BybitSignedHttpClient(properties, responseHandler);
        executedOrderLookup = new BybitExecutedOrderLookup(httpClient, responseHandler);
        this.marketFillPollDelayMillis = marketFillPollDelayMillis;
    }

    @Override
    public BrokerCode brokerCode() {
        return BrokerCode.BYBIT;
    }

    @Override
    public BigDecimal getAvailableBalance(DecryptedBrokerCredentials credentials,
                                          long instrumentPairId) {
        return getAccountMarginSnapshot(credentials, instrumentPairId).availableBalance();
    }

    @Override
    public AccountMarginSnapshot getAccountMarginSnapshot(DecryptedBrokerCredentials credentials,
                                                          long instrumentPairId) {
        String queryString = ACCOUNT_TYPE_PARAM + QUERY_EQUALS + UNIFIED;
        JsonNode response = httpClient.get(credentials, BybitV5Endpoint.GET_WALLET, queryString);
        if (response == null) {
            return new AccountMarginSnapshot(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        JsonNode result = response.path(RESULT_KEY);
        JsonNode wallets = result.path(BybitProtocolConstants.LIST_KEY);
        if (wallets.isArray() && !wallets.isEmpty()) {
            return parseWalletMarginSnapshot(wallets.get(0));
        }
        BigDecimal totalAvailable = nonBlankDecimal(result.path(TOTAL_AVAILABLE_BALANCE_KEY));
        if (totalAvailable != null) {
            BigDecimal totalMarginBalance = nonBlankDecimal(result.path(TOTAL_MARGIN_BALANCE_KEY));
            if (totalMarginBalance == null) {
                totalMarginBalance = nonBlankDecimal(result.path(TOTAL_EQUITY_KEY));
            }
            if (totalMarginBalance == null) {
                totalMarginBalance = totalAvailable;
            }
            BigDecimal totalInitialMargin = nonBlankDecimal(result.path(TOTAL_INITIAL_MARGIN_KEY));
            if (totalInitialMargin == null) {
                totalInitialMargin = BigDecimal.ZERO;
            }
            return new AccountMarginSnapshot(totalMarginBalance, totalAvailable, totalInitialMargin);
        }
        return new AccountMarginSnapshot(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Override
    public OrderExecutionReceipt placeOrder(DecryptedBrokerCredentials credentials,
                                            PlaceOrderCommand command) {
        String category = payloadMapper.category(credentials);
        ObjectNode body = payloadMapper.placeOrderPayload(command, category);
        JsonNode response;
        try {
            response = httpClient.post(credentials, BybitV5Endpoint.CREATE_ORDER, payloadMapper.serialize(body));
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            log.warn("Transient I/O error placing Bybit order, attempting reconciliation by orderLinkId={}",
                    command.clientOrderId());
            OrderExecutionReceipt reconciled = tryReconcileByOrderLinkId(credentials, category, command);
            if (reconciled != null) {
                log.info("Reconciled timed-out Bybit order: orderLinkId={}, orderId={}, status={}",
                        command.clientOrderId(), reconciled.exchangeOrderId(), reconciled.status());
                return reconciled;
            }
            throw exception;
        }
        if (response == null) {
            return responseHandler.rejected(EMPTY_BYBIT_RESPONSE, false);
        }
        int responseCode = response.path(RET_CODE_KEY).asInt(-1);
        if (responseCode == DUPLICATE_ORDER_LINK_ID_RET_CODE) {
            OrderExecutionReceipt reconciled = tryReconcileByOrderLinkId(credentials, category, command);
            if (reconciled != null) {
                log.info("Reconciled duplicate Bybit orderLinkId={} to existing orderId={}, status={}",
                        command.clientOrderId(), reconciled.exchangeOrderId(), reconciled.status());
                return reconciled;
            }
            return responseHandler.rejected(response.path(RET_MSG_KEY).asString(), false);
        }
        if (responseCode != 0) {
            return responseHandler.rejected(response.path(RET_MSG_KEY).asString(),
                    INSUFFICIENT_FUNDS_RET_CODES.contains(responseCode));
        }
        String orderId = response.path(RESULT_KEY).path(ORDER_ID_KEY).asString();
        if (command.orderType() == OrderType.STOP) {
            return openReceipt(orderId);
        }
        if (command.orderType() == OrderType.MARKET) {
            return receiptForMarketOrder(credentials, category, command.symbol(), orderId);
        }
        return openReceipt(orderId);
    }

    @Override
    public void amendStopLoss(DecryptedBrokerCredentials credentials,
                              AmendStopLossCommand command) {
        ObjectNode body = payloadMapper.amendStopLossPayload(command, payloadMapper.category(credentials));
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BybitV5Endpoint.AMEND_ORDER, payloadMapper.serialize(body)));
        responseHandler.requireSuccess(response, BybitV5Endpoint.AMEND_ORDER);
    }

    @Override
    public void cancelOrder(DecryptedBrokerCredentials credentials,
                            long instrumentPairId,
                            String exchangeOrderId) {
        String symbol = resolveSymbol(instrumentPairId);
        ObjectNode body = payloadMapper.cancelOrderPayload(payloadMapper.category(credentials), symbol,
                exchangeOrderId);
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BybitV5Endpoint.CANCEL_ORDER, payloadMapper.serialize(body)));
        responseHandler.requireSuccess(response, BybitV5Endpoint.CANCEL_ORDER);
    }

    @Override
    public void setLeverage(DecryptedBrokerCredentials credentials, String symbol, int leverage) {
        String category = payloadMapper.category(credentials);
        if (!LINEAR.equalsIgnoreCase(category)) {
            return;
        }
        ObjectNode body = payloadMapper.setLeveragePayload(category, symbol, leverage);
        JsonNode response = responseHandler.executeWithRetry(
                () -> httpClient.post(credentials, BybitV5Endpoint.SET_LEVERAGE, payloadMapper.serialize(body)));
        if (response == null) {
            throw new IllegalStateException(BybitV5Endpoint.SET_LEVERAGE + EMPTY_ENDPOINT_RESPONSE_SUFFIX);
        }
        int responseCode = response.path(RET_CODE_KEY).asInt(-1);
        if (responseCode != 0 && responseCode != LEVERAGE_NOT_MODIFIED_RET_CODE) {
            String retMsg = response.path(RET_MSG_KEY).asString("");
            if (isPortfolioMarginLeverageRejection(responseCode, retMsg)) {
                if (leverage <= 1) {
                    log.warn("Bybit account is in Portfolio Margin mode; skipping 1x leverage update for symbol={} (retCode={}, retMsg={})",
                            symbol, responseCode, retMsg);
                    return;
                }
                throw new BrokerExecutionException(
                        BrokerErrorReason.PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED,
                        BybitV5Endpoint.SET_LEVERAGE + ENDPOINT_FAILURE_SEPARATOR + retMsg);
            }
            throw new IllegalStateException(BybitV5Endpoint.SET_LEVERAGE + ENDPOINT_FAILURE_SEPARATOR
                    + retMsg);
        }
    }

    @Override
    public Optional<OrderExecutionReceipt> fetchOrderReceipt(
            DecryptedBrokerCredentials credentials, String symbol, String exchangeOrderId) {
        if (exchangeOrderId == null || exchangeOrderId.isBlank()) {
            return Optional.empty();
        }
        JsonNode row = executedOrderLookup.find(credentials, payloadMapper.category(credentials), symbol, exchangeOrderId);
        if (row == null) {
            return Optional.empty();
        }
        OrderStatus status = responseHandler.mapOrderStatus(row.path(ORDER_STATUS_KEY).asString());
        String rejectionReason = status == OrderStatus.REJECTED
                ? row.path(BybitProtocolConstants.REJECT_REASON_KEY).asString()
                : null;
        return Optional.of(new OrderExecutionReceipt(exchangeOrderId, status,
                payloadMapper.decimal(row.path(CUM_EXEC_QTY_KEY)),
                payloadMapper.decimal(row.path(BybitProtocolConstants.AVG_PRICE_KEY)),
                payloadMapper.decimal(row.path(CUM_EXEC_FEE_KEY)), USDT, rejectionReason));
    }

    private OrderExecutionReceipt tryReconcileByOrderLinkId(DecryptedBrokerCredentials credentials,
                                                            String category,
                                                            PlaceOrderCommand command) {
        if (command.clientOrderId() == null || command.clientOrderId().isBlank()) {
            return null;
        }
        JsonNode row;
        try {
            row = executedOrderLookup.findByOrderLinkId(
                    credentials, category, command.symbol(), command.clientOrderId());
        } catch (RuntimeException lookupException) {
            log.warn("Failed to reconcile Bybit order by orderLinkId={}: {}",
                    command.clientOrderId(), lookupException.getMessage());
            return null;
        }
        if (row == null) {
            return null;
        }
        String orderId = row.path(ORDER_ID_KEY).asString();
        if (orderId == null || orderId.isBlank()) {
            return null;
        }
        OrderExecutionReceipt receipt = receiptFromExecutedOrder(orderId, row);
        if (command.orderType() == OrderType.MARKET && !isTerminal(receipt.status())) {
            return receiptForMarketOrder(credentials, category, command.symbol(), orderId);
        }
        return receipt;
    }

    private OrderExecutionReceipt receiptForMarketOrder(DecryptedBrokerCredentials credentials,
                                                        String category,
                                                        String symbol,
                                                        String orderId) {
        OrderExecutionReceipt lastReceipt = null;
        for (int attempt = 1; attempt <= MARKET_FILL_POLL_ATTEMPTS; attempt++) {
            JsonNode executedOrder = queryExecutedOrder(credentials, category, symbol, orderId);
            if (executedOrder != null) {
                lastReceipt = receiptFromExecutedOrder(orderId, executedOrder);
                if (isTerminal(lastReceipt.status())) {
                    return lastReceipt;
                }
            }
            if (attempt < MARKET_FILL_POLL_ATTEMPTS && !sleepBeforeMarketFillPoll()) {
                break;
            }
        }
        return lastReceipt == null ? openReceipt(orderId) : lastReceipt;
    }

    private JsonNode queryExecutedOrder(DecryptedBrokerCredentials credentials,
                                        String category,
                                        String symbol,
                                        String orderId) {
        return executedOrderLookup.find(credentials, category, symbol, orderId);
    }

    private OrderExecutionReceipt receiptFromExecutedOrder(String orderId, JsonNode order) {
        OrderStatus status = responseHandler.mapOrderStatus(order.path(ORDER_STATUS_KEY).asString());
        String rejectReason = status == OrderStatus.REJECTED
                ? order.path(BybitProtocolConstants.REJECT_REASON_KEY).asString()
                : null;
        return new OrderExecutionReceipt(orderId, status,
                payloadMapper.decimal(order.path(CUM_EXEC_QTY_KEY)),
                payloadMapper.decimal(order.path(BybitProtocolConstants.AVG_PRICE_KEY)),
                payloadMapper.decimal(order.path(CUM_EXEC_FEE_KEY)), USDT, rejectReason);
    }

    private boolean sleepBeforeMarketFillPoll() {
        if (marketFillPollDelayMillis <= 0) {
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

    private static boolean isPortfolioMarginLeverageRejection(int responseCode, String retMsg) {
        if (responseCode == PORTFOLIO_MARGIN_LEVERAGE_RET_CODE) {
            return true;
        }
        if (retMsg == null) {
            return false;
        }
        String normalized = retMsg.toLowerCase(Locale.ROOT);
        return normalized.contains("pm mode") || normalized.contains("portfolio margin");
    }

    private static boolean isTerminal(OrderStatus status) {
        return status == OrderStatus.FILLED || status == OrderStatus.CANCELED || status == OrderStatus.REJECTED;
    }

    private static OrderExecutionReceipt openReceipt(String orderId) {
        return new OrderExecutionReceipt(orderId, OrderStatus.OPEN, BigDecimal.ZERO,
                null, BigDecimal.ZERO, null, null);
    }

    private AccountMarginSnapshot parseWalletMarginSnapshot(JsonNode wallet) {
        JsonNode usdtCoin = findUsdtCoin(wallet);
        BigDecimal totalMarginBalance = nonBlankDecimal(wallet.path(TOTAL_MARGIN_BALANCE_KEY));
        if (totalMarginBalance == null) {
            totalMarginBalance = nonBlankDecimal(wallet.path(TOTAL_EQUITY_KEY));
        }
        if (totalMarginBalance == null && usdtCoin != null) {
            totalMarginBalance = nonBlankDecimal(usdtCoin.path(WALLET_BALANCE_KEY));
            if (totalMarginBalance == null) {
                totalMarginBalance = nonBlankDecimal(usdtCoin.path(EQUITY_KEY));
            }
        }
        if (totalMarginBalance == null) {
            totalMarginBalance = BigDecimal.ZERO;
        }

        BigDecimal totalInitialMargin = nonBlankDecimal(wallet.path(TOTAL_INITIAL_MARGIN_KEY));
        if (totalInitialMargin == null) {
            if (usdtCoin != null) {
                BigDecimal positionIm = payloadMapper.decimal(usdtCoin.path(TOTAL_POSITION_IM_KEY));
                BigDecimal orderIm = payloadMapper.decimal(usdtCoin.path(TOTAL_ORDER_IM_KEY));
                totalInitialMargin = positionIm.add(orderIm);
            } else {
                totalInitialMargin = BigDecimal.ZERO;
            }
        }

        BigDecimal availableBalance = nonBlankDecimal(wallet.path(TOTAL_AVAILABLE_BALANCE_KEY));
        if (availableBalance == null && usdtCoin != null) {
            BigDecimal walletBalance = nonBlankDecimal(usdtCoin.path(WALLET_BALANCE_KEY));
            if (walletBalance != null) {
                BigDecimal positionIm = payloadMapper.decimal(usdtCoin.path(TOTAL_POSITION_IM_KEY));
                BigDecimal orderIm = payloadMapper.decimal(usdtCoin.path(TOTAL_ORDER_IM_KEY));
                BigDecimal locked = payloadMapper.decimal(usdtCoin.path(LOCKED_KEY));
                BigDecimal bonus = payloadMapper.decimal(usdtCoin.path(BONUS_KEY));
                BigDecimal derived = walletBalance.subtract(positionIm)
                        .subtract(orderIm)
                        .subtract(locked)
                        .subtract(bonus);
                availableBalance = derived.signum() < 0 ? BigDecimal.ZERO : derived;
            } else {
                BigDecimal availableToWithdraw = nonBlankDecimal(usdtCoin.path(AVAILABLE_TO_WITHDRAW_KEY));
                availableBalance = availableToWithdraw == null ? BigDecimal.ZERO : availableToWithdraw;
            }
        }
        if (availableBalance == null) {
            availableBalance = BigDecimal.ZERO;
        }
        return new AccountMarginSnapshot(totalMarginBalance, availableBalance, totalInitialMargin);
    }

    private static JsonNode findUsdtCoin(JsonNode wallet) {
        JsonNode coins = wallet.path(COIN_KEY);
        if (!coins.isArray()) {
            return null;
        }
        for (JsonNode coin : coins) {
            if (USDT.equals(coin.path(COIN_KEY).asString())) {
                return coin;
            }
        }
        return null;
    }

    private BigDecimal nonBlankDecimal(JsonNode node) {
        if (!hasNonBlankValue(node)) {
            return null;
        }
        return payloadMapper.decimal(node);
    }

    private static boolean hasNonBlankValue(JsonNode value) {
        return value != null && !value.isMissingNode() && !value.isNull() && !value.asString().isBlank();
    }

    private String resolveSymbol(long instrumentPairId) {
        return runtimeConfigPort.loadActiveConfigs().stream()
                .filter(config -> config.instrumentPairId() == instrumentPairId)
                .map(AlgotradingRuntimeConfig::symbol)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(MISSING_INSTRUMENT_CONFIG + instrumentPairId));
    }
}
