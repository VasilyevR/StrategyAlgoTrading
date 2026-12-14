package rv.trading.strategy.engine.broker.bybit;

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

    private BybitApiValues() {
    }
}
