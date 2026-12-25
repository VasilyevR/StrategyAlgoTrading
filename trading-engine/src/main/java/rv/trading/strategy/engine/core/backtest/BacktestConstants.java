package rv.trading.strategy.engine.core.backtest;

import java.math.BigDecimal;

public final class BacktestConstants {

    public static final String CACHE_KEY_PREFIX = "bt:report:";

    public static final String JOB_CACHE_KEY_PREFIX = "bt:job:";

    public static final String CACHE_KEY_DELIMITER = ":";

    public static final String COMMISSION_ASSET = "QUOTE";

    public static final String SIMULATED_ORDER_PREFIX = "BT-EX-";

    public static final int WARMUP_BARS = 250;

    public static final int MAX_HISTORY_RANGE_DAYS = 180;

    public static final long JOB_TTL_MINUTES = 15L;

    public static final int PRICE_SCALE = 8;

    public static final int PERCENT_SCALE = 4;

    public static final int CALCULATION_SCALE = 12;

    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private BacktestConstants() {
    }
}
