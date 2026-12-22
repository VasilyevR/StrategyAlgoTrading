package rv.trading.strategy.engine.core.validation;

import rv.trading.strategy.contracts.validation.BusinessErrorCode;

public enum TradingEngineBusinessError implements BusinessErrorCode {
    CONFIG_REQUIRED("CONFIG_REQUIRED", "Runtime config must not be null"),
    INVALID_REQUIRED_FIELD("INVALID_REQUIRED_FIELD", "%s"),
    NON_POSITIVE_NUMERIC_FIELD("NON_POSITIVE_NUMERIC_FIELD", "%s must be positive"),
    LEVERAGE_MINIMUM_REQUIRED("LEVERAGE_MINIMUM_REQUIRED", "leverage must be at least 1"),
    LEVERAGE_REQUIRES_PROTECTIVE_STOP("LEVERAGE_REQUIRES_PROTECTIVE_STOP",
            "Leverage greater than 1x requires TRAILING_STOP or HYBRID exit mode"),
    INDICATORS_REQUIRED("INDICATORS_REQUIRED", "At least one strategy indicator must be configured"),
    INDICATOR_REQUIRED("INDICATOR_REQUIRED", "Strategy indicator must not be null"),
    INDICATOR_CODE_REQUIRED("INDICATOR_CODE_REQUIRED", "Indicator code must not be null"),
    INDICATOR_ALIAS_REQUIRED("INDICATOR_ALIAS_REQUIRED", "Indicator alias must not be blank"),
    INDICATOR_ROLE_REQUIRED("INDICATOR_ROLE_REQUIRED", "Indicator role must not be null"),
    INVALID_CONDITION_GROUP("INVALID_CONDITION_GROUP", "Indicator conditionGroup must be at least 1"),
    INDICATOR_PARAMS_REQUIRED("INDICATOR_PARAMS_REQUIRED", "Indicator params must not be null"),
    DUPLICATE_INDICATOR_ALIAS("DUPLICATE_INDICATOR_ALIAS", "Indicator aliases must be unique: %s"),
    TRIGGER_INDICATOR_REQUIRED("TRIGGER_INDICATOR_REQUIRED", "At least one TRIGGER or FILTER indicator must be configured"),
    TRAILING_STOP_INDICATOR_REQUIRED("TRAILING_STOP_INDICATOR_REQUIRED",
            "TRAILING_STOP or HYBRID exit mode requires a trailing-stop indicator"),
    RISK_PERCENT_REQUIRES_TRAILING_STOP("RISK_PERCENT_REQUIRES_TRAILING_STOP",
            "RISK_PERCENT sizing requires TRAILING_STOP or HYBRID exit mode with a trailing-stop indicator"),
    PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED(
            "PORTFOLIO_MARGIN_LEVERAGE_UNSUPPORTED",
            "Bybit account is in Portfolio Margin mode; switch to Cross or Isolated Margin in Bybit settings to use %dx leverage");

    private final String code;
    private final String messageTemplate;

    TradingEngineBusinessError(String code, String messageTemplate) {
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
