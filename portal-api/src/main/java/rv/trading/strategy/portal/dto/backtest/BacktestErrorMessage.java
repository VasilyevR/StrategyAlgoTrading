package rv.trading.strategy.portal.dto.backtest;

public enum BacktestErrorMessage {
    ENGINE_UNAVAILABLE("Trading engine is currently unavailable. Please try again later."),
    UNEXPECTED_ENGINE_ERROR("Backtest failed due to an unexpected engine error."),
    VALIDATION_FALLBACK("Please check the backtest parameters and try again."),
    PROBLEM_DETAIL_FIELD("detail");

    private final String text;

    BacktestErrorMessage(String text) {
        this.text = text;
    }

    public String text() {
        return text;
    }
}
