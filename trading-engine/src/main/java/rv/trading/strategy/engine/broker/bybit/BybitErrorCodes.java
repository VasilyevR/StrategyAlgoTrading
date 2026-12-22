package rv.trading.strategy.engine.broker.bybit;

import java.util.Set;

public final class BybitErrorCodes {

    public static final int LEVERAGE_NOT_MODIFIED_RET_CODE = 110043;
    public static final int PORTFOLIO_MARGIN_LEVERAGE_RET_CODE = 110038;
    public static final int DUPLICATE_ORDER_LINK_ID_RET_CODE = 110072;

    public static final Set<Integer> INSUFFICIENT_FUNDS_RET_CODES = Set.of(
            110004,
            110007,
            110012,
            110045,
            170131
    );

    private BybitErrorCodes() {
    }
}
