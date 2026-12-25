package rv.trading.strategy.portal.dto.backtest;

import rv.trading.strategy.contracts.enums.BacktestTickMode;

public enum BacktestTickModeOption {

    M1_STREAM(BacktestTickMode.M1_STREAM, "Precise (1m stream, max 35d)"),

    OHLC_4_TICKS(BacktestTickMode.OHLC_4_TICKS, "Fast (4-tick OHLC, max 180d)");

    private final BacktestTickMode mode;

    private final String label;

    BacktestTickModeOption(BacktestTickMode mode, String label) {
        this.mode = mode;
        this.label = label;
    }

    public BacktestTickMode mode() {
        return mode;
    }

    public String label() {
        return label;
    }
}
