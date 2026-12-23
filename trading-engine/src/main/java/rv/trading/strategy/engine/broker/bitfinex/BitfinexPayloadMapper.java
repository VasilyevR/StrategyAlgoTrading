package rv.trading.strategy.engine.broker.bitfinex;

import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.core.port.execution.AmendStopLossCommand;
import rv.trading.strategy.engine.core.port.execution.PlaceOrderCommand;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;

import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_AMOUNT;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_CID;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_FLAGS;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_ID;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_PRICE;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_SYMBOL;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.FIELD_TYPE;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.MARKET_CATEGORY_SPOT;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_TYPE_EXCHANGE_LIMIT;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_TYPE_EXCHANGE_MARKET;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_TYPE_EXCHANGE_STOP;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_TYPE_LIMIT;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_TYPE_MARKET;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.ORDER_TYPE_STOP;
import static rv.trading.strategy.engine.broker.bitfinex.BitfinexProtocolConstants.REDUCE_ONLY_FLAG;

final class BitfinexPayloadMapper {

    private final JsonMapper jsonMapper;

    BitfinexPayloadMapper(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    boolean isSpot(DecryptedBrokerCredentials credentials) {
        if (credentials == null || credentials.marketCategory() == null) {
            return false;
        }
        return MARKET_CATEGORY_SPOT.equalsIgnoreCase(credentials.marketCategory().trim());
    }

    ObjectNode placeOrderPayload(PlaceOrderCommand command, boolean spot) {
        ObjectNode body = jsonMapper.createObjectNode();
        body.put(FIELD_TYPE, mapOrderType(command.orderType(), spot));
        body.put(FIELD_SYMBOL, BitfinexSymbolNormalizer.toTradingSymbol(command.symbol()));
        body.put(FIELD_AMOUNT, formatSignedAmount(command.side(), command.quantity()));
        applyPrice(body, command);
        if (command.clientOrderId() != null && !command.clientOrderId().isBlank()) {
            body.put(FIELD_CID, BitfinexClientOrderIdMapper.toCid(command.clientOrderId()));
        }
        if (shouldSetReduceOnlyFlag(command, spot)) {
            body.put(FIELD_FLAGS, REDUCE_ONLY_FLAG);
        }
        return body;
    }

    ObjectNode amendStopLossPayload(AmendStopLossCommand command) {
        ObjectNode body = jsonMapper.createObjectNode();
        body.put(FIELD_ID, parseOrderId(command.exchangeOrderId()));
        body.put(FIELD_PRICE, BitfinexPriceFormatter.format(command.newStopPrice()));
        return body;
    }

    ObjectNode cancelOrderPayload(String exchangeOrderId) {
        ObjectNode body = jsonMapper.createObjectNode();
        body.put(FIELD_ID, parseOrderId(exchangeOrderId));
        return body;
    }

    ObjectNode queryOrdersByIdPayload(String exchangeOrderId) {
        ObjectNode body = jsonMapper.createObjectNode();
        ArrayNode ids = jsonMapper.createArrayNode();
        ids.add(parseOrderId(exchangeOrderId));
        body.set(FIELD_ID, ids);
        return body;
    }

    long parseOrderId(String exchangeOrderId) {
        return Long.parseLong(exchangeOrderId.trim());
    }

    String serialize(ObjectNode body) {
        return jsonMapper.writeValueAsString(body);
    }

    BigDecimal decimalOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asString();
        if (text == null || text.isBlank()) {
            return null;
        }
        return new BigDecimal(text);
    }

    BigDecimal decimalOrZero(JsonNode node) {
        BigDecimal value = decimalOrNull(node);
        return value == null ? BigDecimal.ZERO : value;
    }

    private void applyPrice(ObjectNode body, PlaceOrderCommand command) {
        if (command.orderType() == OrderType.STOP) {
            body.put(FIELD_PRICE, BitfinexPriceFormatter.formatStopPrice(command.stopPrice(), command.side()));
            return;
        }
        if (command.orderType() == OrderType.LIMIT) {
            body.put(FIELD_PRICE, BitfinexPriceFormatter.format(command.price()));
        }
    }

    private static boolean shouldSetReduceOnlyFlag(PlaceOrderCommand command, boolean spot) {
        if (spot) {
            return false;
        }
        return command.reduceOnly() || command.orderType() == OrderType.STOP;
    }

    private static String mapOrderType(OrderType orderType, boolean spot) {
        return switch (orderType) {
            case MARKET -> spot ? ORDER_TYPE_EXCHANGE_MARKET : ORDER_TYPE_MARKET;
            case STOP -> spot ? ORDER_TYPE_EXCHANGE_STOP : ORDER_TYPE_STOP;
            case LIMIT -> spot ? ORDER_TYPE_EXCHANGE_LIMIT : ORDER_TYPE_LIMIT;
            case STOP_LIMIT -> throw new IllegalArgumentException("STOP_LIMIT order type is not supported by Bitfinex adapter");
        };
    }

    private static String formatSignedAmount(OrderSide side, BigDecimal quantity) {
        BigDecimal signed = side == OrderSide.SELL ? quantity.abs().negate() : quantity.abs();
        return signed.stripTrailingZeros().toPlainString();
    }
}
