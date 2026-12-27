package rv.trading.strategy.contracts;

public final class BacktestProgressValues {

    public static final int INITIAL_PERCENT = 0;

    public static final int COMPLETED_PERCENT = 100;

    public static final String STARTING_STAGE = "Starting";

    public static final String LOADING_MARKET_DATA_STAGE = "Loading market data";

    public static final String SIMULATING_TRADES_STAGE = "Simulating trades";

    public static final String COMPLETED_STAGE = "Completed";

    private BacktestProgressValues() {
    }
}
