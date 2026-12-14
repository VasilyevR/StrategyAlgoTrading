package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessErrorCode;

public enum PortalBusinessError implements BusinessErrorCode {
    BOT_ARCHIVED_READ_ONLY("BOT_ARCHIVED_READ_ONLY", "Archived bot is read-only"),
    BOT_ARCHIVED_CANNOT_DELETE("BOT_ARCHIVED_CANNOT_DELETE", "Archived bot with execution history cannot be deleted"),
    BOT_STOP_REQUIRED("BOT_STOP_REQUIRED", "Stop the bot before archiving or deleting"),
    BOT_HAS_ACTIVE_EXECUTION("BOT_HAS_ACTIVE_EXECUTION",
            "Cannot archive or delete bot with an open position or active orders"),
    LEVERAGE_MINIMUM_REQUIRED("LEVERAGE_MINIMUM_REQUIRED", "Leverage must be at least 1"),
    LEVERAGE_UNSUPPORTED_MARKET("LEVERAGE_UNSUPPORTED_MARKET",
            "Leverage greater than 1x is only supported for LINEAR_PERPETUAL pairs"),
    LEVERAGE_EXCEEDS_PAIR_MAX("LEVERAGE_EXCEEDS_PAIR_MAX", "Leverage %dx exceeds pair max leverage %dx"),
    LEVERAGE_REQUIRES_PROTECTIVE_STOP("LEVERAGE_REQUIRES_PROTECTIVE_STOP",
            "Leverage greater than 1x requires TRAILING_STOP or HYBRID exit mode"),
    STRATEGY_SIGNAL_MARKET_BLOCKED_BY_LEVERAGED_BOT("STRATEGY_SIGNAL_MARKET_BLOCKED_BY_LEVERAGED_BOT",
            "Cannot switch exit mode to SIGNAL_MARKET while a leveraged bot uses this strategy"),
    STRATEGY_FORM_ROW_MISMATCH("STRATEGY_FORM_ROW_MISMATCH",
            "Indicator form fields must have matching row counts"),
    UNKNOWN_INDICATOR_PARAMETER("UNKNOWN_INDICATOR_PARAMETER",
            "Unknown indicator parameter: %s"),
    INVALID_INDICATOR_PARAMETER_VALUE("INVALID_INDICATOR_PARAMETER_VALUE",
            "Invalid value '%s' for parameter '%s'");

    private final String code;
    private final String messageTemplate;

    PortalBusinessError(String code, String messageTemplate) {
        this.code = code;
        this.messageTemplate = messageTemplate;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageTemplate() {
        return messageTemplate;
    }
}
