package rv.trading.strategy.engine.core.backtest;

import rv.trading.strategy.contracts.BacktestProgressValues;

import java.math.BigDecimal;

public final class BacktestConstants {

    public static final String CACHE_KEY_PREFIX = "bt:report:";

    public static final String JOB_CACHE_KEY_PREFIX = "bt:job:";

    public static final String CACHE_KEY_DELIMITER = ":";

    public static final String COMMISSION_ASSET = "QUOTE";

    public static final String SIMULATED_ORDER_PREFIX = "BT-EX-";

    public static final int WARMUP_BARS = 250;

    public static final int MAX_HISTORY_RANGE_DAYS = 365;

    public static final int M1_RANGE_CHUNK_DAYS = 30;

    public static final int FETCH_PROGRESS_MAX_PERCENT = 40;

    public static final int REPLAY_PROGRESS_MAX_PERCENT = 99;

    public static final int REPLAY_PROGRESS_PERCENT_RANGE = 59;

    public static final int PROGRESS_PERCENT_START = BacktestProgressValues.INITIAL_PERCENT;

    public static final int PROGRESS_PERCENT_COMPLETE = BacktestProgressValues.COMPLETED_PERCENT;

    public static final String PROGRESS_STAGE_STARTING = BacktestProgressValues.STARTING_STAGE;

    public static final String PROGRESS_STAGE_LOADING_MARKET_DATA = BacktestProgressValues.LOADING_MARKET_DATA_STAGE;

    public static final String PROGRESS_STAGE_SIMULATING_TRADES = BacktestProgressValues.SIMULATING_TRADES_STAGE;

    public static final String PROGRESS_STAGE_COMPLETED = BacktestProgressValues.COMPLETED_STAGE;

    public static final long JOB_TTL_MINUTES = 15L;

    public static final int PRICE_SCALE = 8;

    public static final int PERCENT_SCALE = 4;

    public static final int CALCULATION_SCALE = 12;

    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private BacktestConstants() {
    }
}
