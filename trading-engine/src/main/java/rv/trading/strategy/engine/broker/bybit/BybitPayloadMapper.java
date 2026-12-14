package rv.trading.strategy.engine.broker.bybit;

import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;

import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.BUY_SIDE;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.LINEAR;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.SELL_SIDE;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.TRIGGER_DIRECTION_DECREASING;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.TRIGGER_DIRECTION_INCREASING;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.LIMIT_ORDER_TYPE;
import static rv.trading.strategy.engine.broker.bybit.BybitApiValues.MARKET_ORDER_TYPE;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.JSON_SERIALIZATION_ERROR;
import static rv.trading.strategy.engine.broker.bybit.BybitErrorMessages.UNSUPPORTED_ORDER_TYPE;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.BUY_LEVERAGE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.CATEGORY_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_ID_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_LINK_ID_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_TYPE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.PRICE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.QUANTITY_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.REDUCE_ONLY_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.SELL_LEVERAGE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.SIDE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.SYMBOL_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TIME_IN_FORCE_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TRIGGER_DIRECTION_KEY;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.TRIGGER_PRICE_KEY;

final class BybitPayloadMapper {

    private final JsonMapper jsonMapper;

    BybitPayloadMapper(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    ObjectNode newPayload() {
        return jsonMapper.createObjectNode();
    }

    ObjectNode placeOrderPayload(PlaceOrderCommand command, String category) {
        ObjectNode body = newPayload();
        body.put(CATEGORY_PARAM, category);
        body.put(SYMBOL_PARAM, command.symbol());
        body.put(SIDE_KEY, bybitSide(command.side()));
        body.put(QUANTITY_KEY, command.quantity().toPlainString());
        body.put(ORDER_LINK_ID_KEY, command.clientOrderId());
        switch (command.orderType()) {
            case MARKET -> body.put(ORDER_TYPE_KEY, MARKET_ORDER_TYPE);
            case STOP -> populateStopOrderBody(body, command);
            case LIMIT -> populateLimitOrderBody(body, command);
            case STOP_LIMIT -> throw new IllegalArgumentException(UNSUPPORTED_ORDER_TYPE + command.orderType());
        }
        if (command.orderType() != OrderType.STOP && command.reduceOnly()) {
            body.put(REDUCE_ONLY_KEY, true);
        }
        return body;
    }

    ObjectNode amendStopLossPayload(AmendStopLossCommand command, String category) {
        ObjectNode body = newPayload();
        body.put(CATEGORY_PARAM, category);
        body.put(SYMBOL_PARAM, command.symbol());
        body.put(ORDER_ID_PARAM, command.exchangeOrderId());
        body.put(TRIGGER_PRICE_KEY, command.newStopPrice().toPlainString());
        return body;
    }

    ObjectNode cancelOrderPayload(String category, String symbol, String orderId) {
        ObjectNode body = newPayload();
        body.put(CATEGORY_PARAM, category);
        body.put(SYMBOL_PARAM, symbol);
        body.put(ORDER_ID_PARAM, orderId);
        return body;
    }

    ObjectNode setLeveragePayload(String category, String symbol, int leverage) {
        ObjectNode body = newPayload();
        body.put(CATEGORY_PARAM, category);
        body.put(SYMBOL_PARAM, symbol);
        String leverageValue = Integer.toString(leverage);
        body.put(BUY_LEVERAGE_KEY, leverageValue);
        body.put(SELL_LEVERAGE_KEY, leverageValue);
        return body;
    }

    String serialize(ObjectNode body) {
        try {
            return jsonMapper.writeValueAsString(body);
        } catch (JacksonException exception) {
            throw new IllegalStateException(JSON_SERIALIZATION_ERROR, exception);
        }
    }

    String category(DecryptedBrokerCredentials credentials) {
        String marketCategory = credentials.marketCategory();
        return marketCategory == null || marketCategory.isBlank() ? LINEAR : marketCategory;
    }

    String bybitSide(OrderSide side) {
        return switch (side) {
            case BUY -> BUY_SIDE;
            case SELL -> SELL_SIDE;
        };
    }

    BigDecimal decimal(JsonNode node) {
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

    private void populateStopOrderBody(ObjectNode body, PlaceOrderCommand command) {
        body.put(ORDER_TYPE_KEY, MARKET_ORDER_TYPE);
        body.put(TRIGGER_PRICE_KEY, command.stopPrice().toPlainString());
        body.put(TRIGGER_DIRECTION_KEY, command.side() == OrderSide.SELL
                ? TRIGGER_DIRECTION_DECREASING
                : TRIGGER_DIRECTION_INCREASING);
        body.put(REDUCE_ONLY_KEY, true);
    }

    private static void populateLimitOrderBody(ObjectNode body, PlaceOrderCommand command) {
        body.put(ORDER_TYPE_KEY, LIMIT_ORDER_TYPE);
        body.put(PRICE_KEY, command.price().toPlainString());
        body.put(TIME_IN_FORCE_KEY, command.timeInForce().name());
    }
}
