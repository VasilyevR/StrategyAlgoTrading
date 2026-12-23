package rv.trading.strategy.engine.broker.bitfinex;

import rv.trading.strategy.contracts.enums.OrderSide;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class BitfinexPriceFormatter {

    private static final int MAX_SIGNIFICANT_DIGITS = 5;

    private static final int MAX_SCALE = 8;

    private BitfinexPriceFormatter() {
    }

    public static String format(BigDecimal price) {
        return format(price, RoundingMode.HALF_UP);
    }

    public static String formatStopPrice(BigDecimal stopPrice, OrderSide side) {
        RoundingMode roundingMode = stopRoundingMode(side);
        return format(stopPrice, roundingMode);
    }

    public static String format(BigDecimal price, RoundingMode roundingMode) {
        MathContext mathContext = new MathContext(MAX_SIGNIFICANT_DIGITS, roundingMode);
        BigDecimal rounded = price.round(mathContext);
        if (rounded.scale() > MAX_SCALE) {
            rounded = rounded.setScale(MAX_SCALE, roundingMode);
        }
        return rounded.stripTrailingZeros().toPlainString();
    }

    private static RoundingMode stopRoundingMode(OrderSide side) {
        if (side == OrderSide.SELL) {
            return RoundingMode.DOWN;
        }
        if (side == OrderSide.BUY) {
            return RoundingMode.UP;
        }
        return RoundingMode.HALF_UP;
    }
}
