package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessErrorCode;

public enum PortalBusinessError implements BusinessErrorCode {
    BOT_ARCHIVED_READ_ONLY("BOT_ARCHIVED_READ_ONLY", "Archived bot is read-only"),
    BOT_ARCHIVED_CANNOT_DELETE("BOT_ARCHIVED_CANNOT_DELETE", "Archived bot with execution history cannot be deleted"),
    BOT_STOP_REQUIRED("BOT_STOP_REQUIRED", "Stop the bot before archiving or deleting"),
    BOT_TIMEFRAME_CHANGE_REQUIRES_STOPPED("BOT_TIMEFRAME_CHANGE_REQUIRES_STOPPED",
            "Stop the bot before changing its timeframe"),
    BOT_HAS_ACTIVE_EXECUTION("BOT_HAS_ACTIVE_EXECUTION",
            "Cannot archive or delete bot with an open position or active orders"),
    LEVERAGE_MINIMUM_REQUIRED("LEVERAGE_MINIMUM_REQUIRED", "Leverage must be at least 1"),
    LEVERAGE_UNSUPPORTED_MARKET("LEVERAGE_UNSUPPORTED_MARKET",
            "Leverage greater than 1x is only supported for LINEAR_PERPETUAL and MARGIN pairs"),
    LEVERAGE_EXCEEDS_PAIR_MAX("LEVERAGE_EXCEEDS_PAIR_MAX", "Leverage %dx exceeds pair max leverage %dx"),
    LEVERAGE_REQUIRES_PROTECTIVE_STOP("LEVERAGE_REQUIRES_PROTECTIVE_STOP",
            "Leverage greater than 1x requires TRAILING_STOP or HYBRID exit mode"),
    STRATEGY_SIGNAL_MARKET_BLOCKED_BY_LEVERAGED_BOT("STRATEGY_SIGNAL_MARKET_BLOCKED_BY_LEVERAGED_BOT",
            "Cannot switch exit mode to SIGNAL_MARKET while a leveraged bot uses this strategy"),
    RISK_PERCENT_REQUIRES_TRAILING_STOP("RISK_PERCENT_REQUIRES_TRAILING_STOP",
            "RISK_PERCENT sizing requires TRAILING_STOP or HYBRID exit mode with a trailing-stop indicator"),
    STRATEGY_TRAILING_STOP_REQUIRED_BY_RISK_PERCENT_BOT("STRATEGY_TRAILING_STOP_REQUIRED_BY_RISK_PERCENT_BOT",
            "Cannot remove trailing stop or switch to SIGNAL_MARKET while a RISK_PERCENT bot uses this strategy"),
    STRATEGY_FORM_ROW_MISMATCH("STRATEGY_FORM_ROW_MISMATCH",
            "Indicator form fields must have matching row counts"),
    UNKNOWN_INDICATOR_PARAMETER("UNKNOWN_INDICATOR_PARAMETER",
            "Unknown indicator parameter: %s"),
    INVALID_INDICATOR_PARAMETER_VALUE("INVALID_INDICATOR_PARAMETER_VALUE",
            "Invalid value '%s' for parameter '%s'"),
    ORCHESTRATOR_MIN_TIMEFRAMES_REQUIRED("ORCHESTRATOR_MIN_TIMEFRAMES_REQUIRED",
            "Orchestrator rule requires at least 1 timeframe, and at least 2 distinct timeframes when it switches timeframes"),
    ORCHESTRATOR_BOT_TIMEFRAME_NOT_INCLUDED("ORCHESTRATOR_BOT_TIMEFRAME_NOT_INCLUDED",
            "Bot's current timeframe must be included in the orchestrator timeframes"),
    ORCHESTRATOR_MIN_CONDITIONS_REQUIRED("ORCHESTRATOR_MIN_CONDITIONS_REQUIRED",
            "Orchestrator rule requires at least 1 condition"),
    ORCHESTRATOR_OBSERVER_TIMEFRAME_REQUIRED("ORCHESTRATOR_OBSERVER_TIMEFRAME_REQUIRED",
            "Observer timeframe is required for STEP_LADDER mode"),
    ORCHESTRATOR_STEP_CONDITION_REQUIRED("ORCHESTRATOR_STEP_CONDITION_REQUIRED",
            "STEP_LADDER mode requires at least one STEP_UP or STEP_DOWN condition"),
    ORCHESTRATOR_ACTION_NOT_ALLOWED_FOR_MODE("ORCHESTRATOR_ACTION_NOT_ALLOWED_FOR_MODE",
            "Action type %s is not allowed in %s mode"),
    ORCHESTRATOR_INVALID_METRIC_KEY("ORCHESTRATOR_INVALID_METRIC_KEY",
            "Metric '%s' is not valid for indicator %s"),
    ORCHESTRATOR_THRESHOLD_REQUIRED("ORCHESTRATOR_THRESHOLD_REQUIRED",
            "Threshold value is required when comparing to a threshold"),
    ORCHESTRATOR_RIGHT_INDICATOR_REQUIRED("ORCHESTRATOR_RIGHT_INDICATOR_REQUIRED",
            "Right indicator and metric are required when comparing to an indicator metric"),
    ORCHESTRATOR_RULE_ALREADY_EXISTS("ORCHESTRATOR_RULE_ALREADY_EXISTS",
            "Bot already has an orchestrator rule"),
    ORCHESTRATOR_TEMPLATE_NAME_EXISTS("ORCHESTRATOR_TEMPLATE_NAME_EXISTS",
            "Orchestrator rule template '%s' already exists"),
    ORCHESTRATOR_PUBLIC_TEMPLATE_ADMIN_REQUIRED("ORCHESTRATOR_PUBLIC_TEMPLATE_ADMIN_REQUIRED",
            "Only administrators can create public orchestrator templates"),
    LEVERAGE_CHANGE_REQUIRES_FLAT("LEVERAGE_CHANGE_REQUIRES_FLAT",
            "Cannot change leverage while the bot has an open position or active orders"),
    ORCHESTRATOR_TIMEFRAME_CHANGE_REQUIRES_FLAT("ORCHESTRATOR_TIMEFRAME_CHANGE_REQUIRES_FLAT",
            "Cannot remove the bot's active timeframe while the bot has an open position or active orders"),
    STRATEGY_EXECUTION_NOT_ALLOWED("STRATEGY_EXECUTION_NOT_ALLOWED",
            "Strategy execution is not allowed"),
    STRATEGY_COPY_NOT_ALLOWED("STRATEGY_COPY_NOT_ALLOWED",
            "Strategy copy is not allowed"),
    STRATEGY_READ_ONLY("STRATEGY_READ_ONLY",
            "System and foreign strategies are read-only"),
    ADMIN_SELF_DISABLE_FORBIDDEN("ADMIN_SELF_DISABLE_FORBIDDEN",
            "Administrators cannot disable their own account"),
    BITFINEX_PAPER_SYMBOL_MISMATCH("BITFINEX_PAPER_SYMBOL_MISMATCH",
            "Bitfinex paper accounts can only trade TEST symbols, and live accounts cannot trade TEST symbols"),
    UNSUPPORTED_BROKER_TIMEFRAME("UNSUPPORTED_BROKER_TIMEFRAME",
            "Timeframe %s is not supported for broker %s"),
    BOT_BROKER_PAIR_MISMATCH("BOT_BROKER_PAIR_MISMATCH",
            "Selected instrument pair does not belong to the broker account's exchange");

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
