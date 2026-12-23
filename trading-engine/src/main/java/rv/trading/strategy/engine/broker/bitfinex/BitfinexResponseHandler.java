package rv.trading.strategy.engine.broker.bitfinex;

import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ALREADY_CANCELED_KEYWORDS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ERROR_ARRAY_MARKER;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ERROR_MESSAGE_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.INSUFFICIENT_FUNDS_KEYWORDS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.NOTIFICATION_ERROR;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.NOTIFICATION_ORDER_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.NOTIFICATION_STATUS_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.NOTIFICATION_SUCCESS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.NOTIFICATION_TEXT_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_AMOUNT_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_AMOUNT_ORIG_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_ID_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_PRICE_AVG_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_STATUS_INDEX;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.STATUS_ACTIVE;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.STATUS_CANCELED;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.STATUS_EXECUTED;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.STATUS_PARTIALLY_FILLED;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings.RETRY_BASE_DELAY_MILLIS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexRequestSettings.TRANSIENT_RETRY_ATTEMPTS;

final class BitfinexResponseHandler {

    private final BitfinexPayloadMapper payloadMapper;

    BitfinexResponseHandler(BitfinexPayloadMapper payloadMapper) {
        this.payloadMapper = payloadMapper;
    }

    JsonNode executeWithRetry(Supplier<JsonNode> request) {
        return executeAttempt(request, 1);
    }

    boolean isErrorArray(JsonNode response) {
        return response != null
                && response.isArray()
                && response.size() > ERROR_MESSAGE_INDEX
                && ERROR_ARRAY_MARKER.equalsIgnoreCase(response.get(0).asString());
    }

    String extractErrorMessage(JsonNode response) {
        if (response == null || !response.isArray()) {
            return "Empty Bitfinex response";
        }
        if (isErrorArray(response)) {
            return response.get(ERROR_MESSAGE_INDEX).asString("Bitfinex error");
        }
        if (response.size() > NOTIFICATION_TEXT_INDEX) {
            return response.get(NOTIFICATION_TEXT_INDEX).asString("Bitfinex notification error");
        }
        return "Bitfinex error";
    }

    String notificationStatus(JsonNode response) {
        if (response == null || !response.isArray() || response.size() <= NOTIFICATION_STATUS_INDEX) {
            return null;
        }
        return response.get(NOTIFICATION_STATUS_INDEX).asString();
    }

    boolean isNotificationSuccess(JsonNode response) {
        return NOTIFICATION_SUCCESS.equalsIgnoreCase(notificationStatus(response));
    }

    boolean isNotificationError(JsonNode response) {
        return NOTIFICATION_ERROR.equalsIgnoreCase(notificationStatus(response));
    }

    JsonNode extractOrderArray(JsonNode submitResponse) {
        if (submitResponse == null || !submitResponse.isArray() || submitResponse.size() <= NOTIFICATION_ORDER_INDEX) {
            return null;
        }
        JsonNode orderNode = submitResponse.get(NOTIFICATION_ORDER_INDEX);
        if (orderNode == null || !orderNode.isArray() || orderNode.isEmpty()) {
            return null;
        }
        if (orderNode.get(0).isArray()) {
            return orderNode.get(0);
        }
        return orderNode;
    }

    OrderExecutionReceipt parseOrderReceipt(JsonNode orderArray) {
        String exchangeOrderId = orderArray.get(ORDER_ID_INDEX).asString();
        BigDecimal amountRemaining = payloadMapper.decimalOrZero(orderArray.get(ORDER_AMOUNT_INDEX));
        BigDecimal amountOrig = payloadMapper.decimalOrZero(orderArray.get(ORDER_AMOUNT_ORIG_INDEX));
        JsonNode statusNode = orderArray.size() > ORDER_STATUS_INDEX ? orderArray.get(ORDER_STATUS_INDEX) : null;
        String rawStatus = statusNode != null && !statusNode.isNull() ? statusNode.asString() : null;
        BigDecimal priceAvg = orderArray.size() > ORDER_PRICE_AVG_INDEX
                ? payloadMapper.decimalOrNull(orderArray.get(ORDER_PRICE_AVG_INDEX))
                : null;
        BigDecimal filledQuantity = amountOrig.abs().subtract(amountRemaining.abs()).max(BigDecimal.ZERO);
        BigDecimal avgFillPrice = priceAvg != null && priceAvg.signum() > 0 ? priceAvg : null;
        OrderStatus status = mapOrderStatus(rawStatus);
        return new OrderExecutionReceipt(
                exchangeOrderId,
                status,
                filledQuantity,
                avgFillPrice,
                BigDecimal.ZERO,
                null,
                null,
                false
        );
    }

    OrderStatus mapOrderStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return OrderStatus.OPEN;
        }
        String normalized = rawStatus.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith(STATUS_EXECUTED)) {
            return OrderStatus.FILLED;
        }
        if (normalized.startsWith(STATUS_PARTIALLY_FILLED)) {
            return OrderStatus.PARTIALLY_FILLED;
        }
        if (normalized.startsWith(STATUS_ACTIVE)) {
            return OrderStatus.OPEN;
        }
        if (normalized.contains(STATUS_CANCELED)) {
            return OrderStatus.CANCELED;
        }
        return OrderStatus.REJECTED;
    }

    OrderExecutionReceipt rejected(String reason, boolean insufficientFunds) {
        return new OrderExecutionReceipt(
                null,
                OrderStatus.REJECTED,
                BigDecimal.ZERO,
                null,
                BigDecimal.ZERO,
                null,
                reason,
                insufficientFunds
        );
    }

    OrderExecutionReceipt openReceipt(String exchangeOrderId) {
        return new OrderExecutionReceipt(
                exchangeOrderId,
                OrderStatus.OPEN,
                BigDecimal.ZERO,
                null,
                BigDecimal.ZERO,
                null,
                null,
                false
        );
    }

    boolean isInsufficientFunds(String message) {
        return containsAnyKeyword(message, INSUFFICIENT_FUNDS_KEYWORDS);
    }

    boolean isAlreadyCanceledOrMissing(String message) {
        return containsAnyKeyword(message, ALREADY_CANCELED_KEYWORDS);
    }

    private static boolean containsAnyKeyword(String message, List<String> keywords) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String normalized = message.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private JsonNode executeAttempt(Supplier<JsonNode> request, int attempt) {
        try {
            return request.get();
        } catch (ResourceAccessException exception) {
            if (attempt >= TRANSIENT_RETRY_ATTEMPTS) {
                throw exception;
            }
            sleepBeforeRetry(attempt);
            return executeAttempt(request, attempt + 1);
        }
    }

    private static void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BASE_DELAY_MILLIS * attempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying Bitfinex request", interrupted);
        }
    }
}
