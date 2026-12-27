package rv.trading.strategy.portal.dto.backtest;

import java.math.BigDecimal;

public enum BacktestDefaultParameter {
    DEFAULT_RANGE_DAYS(new BigDecimal("30")),
    MAX_RANGE_DAYS(new BigDecimal("365")),
    INITIAL_BALANCE(new BigDecimal("1000")),
    SLIPPAGE_PERCENT(new BigDecimal("0.02"));

    private final BigDecimal value;

    BacktestDefaultParameter(BigDecimal value) {
        this.value = value;
    }

    public BigDecimal value() {
        return value;
    }

    public int intValue() {
        return value.intValueExact();
    }
}
