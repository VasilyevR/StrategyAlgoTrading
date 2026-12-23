package rv.trading.strategy.engine.broker.bitfinex;

public final class BitfinexEndpoints {

    public static final String MARGIN_INFO_BASE = "/v2/auth/r/info/margin/base";

    public static final String WALLETS = "/v2/auth/r/wallets";

    public static final String ORDER_SUBMIT = "/v2/auth/w/order/submit";

    public static final String ORDER_UPDATE = "/v2/auth/w/order/update";

    public static final String ORDER_CANCEL = "/v2/auth/w/order/cancel";

    public static final String ORDERS_PREFIX = "/v2/auth/r/orders/";

    public static final String ORDERS_HIST_SUFFIX = "/hist";

    public static final String POSITIONS = "/v2/auth/r/positions";

    private BitfinexEndpoints() {
    }

    public static String orders(String tradingSymbol) {
        return ORDERS_PREFIX + tradingSymbol;
    }

    public static String ordersHistory(String tradingSymbol) {
        return ORDERS_PREFIX + tradingSymbol + ORDERS_HIST_SUFFIX;
    }
}
