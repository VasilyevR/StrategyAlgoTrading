package rv.trading.strategy.portal.dto.backtest;

public enum BacktestViewFragment {
    PANEL("fragments/backtest :: backtestPanel"),
    RESULT("fragments/backtest :: backtestResult");

    private final String viewName;

    BacktestViewFragment(String viewName) {
        this.viewName = viewName;
    }

    public String viewName() {
        return viewName;
    }
}
