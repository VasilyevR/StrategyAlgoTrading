package rv.trading.strategy.engine.broker.bybit;

import java.util.Set;

public final class BybitApiValues {

    public static final String UNIFIED = "UNIFIED";
    public static final String LINEAR = "linear";
    public static final String USDT = "USDT";

    public static final String BUY_SIDE = "Buy";
    public static final String SELL_SIDE = "Sell";
    public static final String MARKET_ORDER_TYPE = "Market";
    public static final String LIMIT_ORDER_TYPE = "Limit";

    public static final String FILLED_STATUS = "Filled";
    public static final String CANCELED_STATUS = "Cancelled";
    public static final String DEACTIVATED_STATUS = "Deactivated";
    public static final String REJECTED_STATUS = "Rejected";
    public static final String PARTIALLY_FILLED_STATUS = "PartiallyFilled";

    public static final int TRIGGER_DIRECTION_DECREASING = 2;
    public static final int TRIGGER_DIRECTION_INCREASING = 1;

    public static final int LEVERAGE_NOT_MODIFIED_RET_CODE = 110043;

    public static final Set<Integer> INSUFFICIENT_FUNDS_RET_CODES = Set.of(
            110004,
            110007,
            110012,
            110045,
            170131
    );

    private BybitApiValues() {
    }
}
