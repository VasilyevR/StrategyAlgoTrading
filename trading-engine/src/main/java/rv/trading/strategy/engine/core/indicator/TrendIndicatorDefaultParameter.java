package rv.trading.strategy.engine.core.indicator;

public enum TrendIndicatorDefaultParameter {

    ADX_PERIOD(14.0),
    ADX_TREND_THRESHOLD(25.0),
    CHOP_PERIOD(14.0),
    CHOP_TREND_THRESHOLD(38.2);

    private final double value;

    TrendIndicatorDefaultParameter(double value) {
        this.value = value;
    }

    public int intValue() {
        return (int) value;
    }

    public double doubleValue() {
        return value;
    }
}
