package rv.trading.strategy.contracts.enums;

public enum BacktestTickMode {

    M1_STREAM(180, true),

    OHLC_4_TICKS(180, false);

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
