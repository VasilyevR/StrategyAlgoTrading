package rv.trading.strategy.engine.broker.bybit;

public final class BybitProtocolConstants {

    public static final String X_BAPI_API_KEY = "X-BAPI-API-KEY";
    public static final String X_BAPI_TIMESTAMP = "X-BAPI-TIMESTAMP";
    public static final String X_BAPI_RECV_WINDOW = "X-BAPI-RECV-WINDOW";
    public static final String X_BAPI_SIGN = "X-BAPI-SIGN";

    public static final String CATEGORY_PARAM = "category";
    public static final String SYMBOL_PARAM = "symbol";
    public static final String ORDER_ID_PARAM = "orderId";
    public static final String ORDER_LINK_ID_PARAM = "orderLinkId";
    public static final String ACCOUNT_TYPE_PARAM = "accountType";

    public static final String SIDE_KEY = "side";
    public static final String QUANTITY_KEY = "qty";
    public static final String ORDER_LINK_ID_KEY = "orderLinkId";
    public static final String REDUCE_ONLY_KEY = "reduceOnly";
    public static final String ORDER_TYPE_KEY = "orderType";
    public static final String TRIGGER_PRICE_KEY = "triggerPrice";
    public static final String TRIGGER_DIRECTION_KEY = "triggerDirection";
    public static final String PRICE_KEY = "price";
    public static final String TIME_IN_FORCE_KEY = "timeInForce";
    public static final String BUY_LEVERAGE_KEY = "buyLeverage";
    public static final String SELL_LEVERAGE_KEY = "sellLeverage";

    public static final String RESULT_KEY = "result";
    public static final String RET_CODE_KEY = "retCode";
    public static final String RET_MSG_KEY = "retMsg";
    public static final String ORDER_ID_KEY = "orderId";
    public static final String TOTAL_AVAILABLE_BALANCE_KEY = "totalAvailableBalance";
    public static final String TOTAL_MARGIN_BALANCE_KEY = "totalMarginBalance";
    public static final String TOTAL_EQUITY_KEY = "totalEquity";
    public static final String TOTAL_INITIAL_MARGIN_KEY = "totalInitialMargin";
    public static final String EQUITY_KEY = "equity";
    public static final String TOTAL_POSITION_IM_KEY = "totalPositionIM";
    public static final String TOTAL_ORDER_IM_KEY = "totalOrderIM";
    public static final String LOCKED_KEY = "locked";
    public static final String BONUS_KEY = "bonus";
    public static final String LIST_KEY = "list";
    public static final String COIN_KEY = "coin";
    public static final String AVAILABLE_TO_WITHDRAW_KEY = "availableToWithdraw";
    public static final String WALLET_BALANCE_KEY = "walletBalance";
    public static final String ORDER_STATUS_KEY = "orderStatus";
    public static final String CUM_EXEC_QTY_KEY = "cumExecQty";
    public static final String AVG_PRICE_KEY = "avgPrice";
    public static final String CUM_EXEC_FEE_KEY = "cumExecFee";
    public static final String REJECT_REASON_KEY = "rejectReason";

    public static final String QUERY_SEPARATOR = "&";
    public static final String QUERY_EQUALS = "=";
    public static final String QUESTION_MARK = "?";

    private BybitProtocolConstants() {
    }
}
