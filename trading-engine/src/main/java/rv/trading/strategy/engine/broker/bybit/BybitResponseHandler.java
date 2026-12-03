package rv.trading.strategy.engine.broker.bybit;

import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.engine.core.port.execution.OrderExecutionReceipt;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.function.Supplier;

import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.CANCELED_STATUS;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.DEACTIVATED_STATUS;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.FILLED_STATUS;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.PARTIALLY_FILLED_STATUS;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.REJECTED_STATUS;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.EMPTY_ENDPOINT_RESPONSE_SUFFIX;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.ENDPOINT_FAILURE_SEPARATOR;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.INTERRUPTED_RETRY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.LIST_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.RET_CODE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.RET_MSG_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.RESULT_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitRequestSettings.RETRY_BASE_DELAY_MILLIS;
import static rv.trading.strategy.engine.broker.bybit.BybitRequestSettings.TRANSIENT_RETRY_ATTEMPTS;

final class BybitResponseHandler {

    JsonNode executeWithRetry(Supplier<JsonNode> request) {
        return executeAttempt(request, 1);
    }

    JsonNode firstListRow(JsonNode response) {
        if (response == null) {
            return null;
        }
        JsonNode list = response.path(RESULT_KEY).path(LIST_KEY);
        return list.isArray() && !list.isEmpty() ? list.get(0) : null;
    }

    void requireSuccess(JsonNode response, BybitV5Endpoint endpoint) {
        if (response == null) {
            throw new IllegalStateException(endpoint + EMPTY_ENDPOINT_RESPONSE_SUFFIX);
        }
        int responseCode = response.path(RET_CODE_KEY).asInt(-1);
        if (responseCode != 0) {
            throw new IllegalStateException(endpoint + ENDPOINT_FAILURE_SEPARATOR
                    + response.path(RET_MSG_KEY).asString());
        }
    }

    OrderExecutionReceipt rejected(String reason, boolean insufficientFunds) {
        return new OrderExecutionReceipt(null, OrderStatus.REJECTED,
                BigDecimal.ZERO, null, BigDecimal.ZERO, null, reason, insufficientFunds);
    }

    OrderStatus mapOrderStatus(String rawStatus) {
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

    private static void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(RETRY_BASE_DELAY_MILLIS * attempt);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(INTERRUPTED_RETRY, interrupted);
        }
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
}
