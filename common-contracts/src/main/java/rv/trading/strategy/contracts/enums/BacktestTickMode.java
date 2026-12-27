package rv.trading.strategy.contracts.enums;

public enum BacktestTickMode {

    M1_STREAM(365, true),

    OHLC_4_TICKS(365, false);

    private final int maxRangeDays;

    private final boolean usesMinuteStream;

    BacktestTickMode(int maxRangeDays, boolean usesMinuteStream) {
        this.maxRangeDays = maxRangeDays;
        this.usesMinuteStream = usesMinuteStream;
    }

    public int maxRangeDays() {
        return maxRangeDays;
    }

    public boolean usesMinuteStream() {
        return usesMinuteStream;
    }
}
