package rv.trading.strategy.engine.core.signal;

import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluator;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.validation.TradingEngineBusinessError;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
public final class StrategyConfigValidator {

    private final IndicatorRegistry indicatorRegistry;
    private final List<BusinessConstraint<AlgotradingRuntimeConfig>> configConstraints;
    private final List<BusinessConstraint<List<StrategyIndicatorConfig>>> indicatorConstraints;

    public StrategyConfigValidator(IndicatorRegistry indicatorRegistry) {
        this.indicatorRegistry = indicatorRegistry;
        this.configConstraints = List.of(
                config -> config == null
                        ? BusinessValidationChain.violation(TradingEngineBusinessError.CONFIG_REQUIRED)
                        : Optional.empty(),
                config -> isNonPositive(config.algotradingId())
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "algotradingId must be positive")
                        : Optional.empty(),
                config -> isNonPositive(config.brokerClientId())
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "brokerClientId must be positive")
                        : Optional.empty(),
                config -> isNonPositive(config.instrumentPairId())
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "instrumentPairId must be positive")
                        : Optional.empty(),
                config -> config.symbol() == null || config.symbol().isBlank()
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "symbol must not be blank")
                        : Optional.empty(),
                config -> config.timeframeCode() == null
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "timeframeCode must not be null")
                        : Optional.empty(),
                config -> config.directionMode() == null
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "directionMode must not be null")
                        : Optional.empty(),
                config -> config.exitMode() == null
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "exitMode must not be null")
                        : Optional.empty(),
                config -> config.sizingMode() == null
                        ? BusinessValidationChain.violation(
                                TradingEngineBusinessError.INVALID_REQUIRED_FIELD, "sizingMode must not be null")
                        : Optional.empty(),
                config -> validatePositive(config.orderVolume(), "orderVolume"),
                config -> validatePositive(config.tickSize(), "tickSize"),
                config -> validatePositive(config.stepSize(), "stepSize"),
                config -> config.leverage() != null && config.leverage() < 1
                        ? BusinessValidationChain.violation(TradingEngineBusinessError.LEVERAGE_MINIMUM_REQUIRED)
                        : Optional.empty(),
                config -> effectiveLeverage(config) > 1 && config.exitMode() == ExitMode.SIGNAL_MARKET
                        ? BusinessValidationChain.violation(TradingEngineBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP)
                        : Optional.empty(),
                config -> {
                    validateIndicators(config.indicators());
                    return Optional.empty();
                },
                config -> requiresTrailingStop(config.exitMode()) && !hasTrailingStopIndicator(config.indicators())
                        ? BusinessValidationChain.violation(TradingEngineBusinessError.TRAILING_STOP_INDICATOR_REQUIRED)
                        : Optional.empty(),
                config -> config.sizingMode() == SizingMode.RISK_PERCENT && !hasProtectiveTrailingStop(config)
                        ? BusinessValidationChain.violation(TradingEngineBusinessError.RISK_PERCENT_REQUIRES_TRAILING_STOP)
                        : Optional.empty()
        );
        this.indicatorConstraints = List.of(
                indicators -> indicators == null || indicators.isEmpty()
                        ? BusinessValidationChain.violation(TradingEngineBusinessError.INDICATORS_REQUIRED)
                        : Optional.empty(),
                this::validateIndicatorEntries
        );
    }

    public void validate(AlgotradingRuntimeConfig config) {
        BusinessValidationChain.validate(config, configConstraints);
    }

    public void validateIndicators(List<StrategyIndicatorConfig> indicators) {
        BusinessValidationChain.validate(indicators, indicatorConstraints);
    }

    private Optional<BusinessViolation> validateIndicatorEntries(List<StrategyIndicatorConfig> indicators) {
        Set<String> aliases = new HashSet<>();
        boolean hasDirectionalIndicator = false;
        for (StrategyIndicatorConfig indicator : indicators) {
            if (indicator == null) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.INDICATOR_REQUIRED);
            }

            IndicatorCode code = indicator.indicatorCode();
            if (code == null) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.INDICATOR_CODE_REQUIRED);
            }
            String alias = indicator.alias();
            if (alias == null || alias.isBlank()) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.INDICATOR_ALIAS_REQUIRED);
            }
            if (indicator.role() == null) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.INDICATOR_ROLE_REQUIRED);
            }
            if (isInvalidConditionGroup(indicator.conditionGroup())) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.INVALID_CONDITION_GROUP);
            }
            if (indicator.params() == null) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.INDICATOR_PARAMS_REQUIRED);
            }
            if (!aliases.add(alias)) {
                return BusinessValidationChain.violation(TradingEngineBusinessError.DUPLICATE_INDICATOR_ALIAS, alias);
            }

            IndicatorEvaluator evaluator = indicatorRegistry.getEvaluator(code.name());
            evaluator.validateParams(indicator.params());
            if (isDirectional(indicator.role())) {
                hasDirectionalIndicator = true;
            }
        }

        if (!hasDirectionalIndicator) {
            return BusinessValidationChain.violation(TradingEngineBusinessError.TRIGGER_INDICATOR_REQUIRED);
        }
        return Optional.empty();
    }

    private boolean hasTrailingStopIndicator(List<StrategyIndicatorConfig> indicators) {
        return indicators.stream()
                .filter(indicator -> indicator.role() == IndicatorRole.TRAILING_STOP)
                .anyMatch(indicator -> indicatorRegistry.getTrailingStopIndicator(indicator.indicatorCode().name())
                        .isPresent());
    }

    private boolean hasProtectiveTrailingStop(AlgotradingRuntimeConfig config) {
        return config.exitMode() != ExitMode.SIGNAL_MARKET && hasTrailingStopIndicator(config.indicators());
    }

    private static boolean requiresTrailingStop(ExitMode exitMode) {
        return exitMode == ExitMode.TRAILING_STOP || exitMode == ExitMode.HYBRID;
    }

    private static boolean isDirectional(IndicatorRole role) {
        return role == IndicatorRole.TRIGGER || role == IndicatorRole.FILTER;
    }

    private static int effectiveLeverage(AlgotradingRuntimeConfig config) {
        return config.leverage() == null ? 1 : config.leverage();
    }

    private static Optional<BusinessViolation> validatePositive(BigDecimal value, String fieldName) {
        if (value == null || value.signum() <= 0) {
            return BusinessValidationChain.violation(TradingEngineBusinessError.NON_POSITIVE_NUMERIC_FIELD, fieldName);
        }
        return Optional.empty();
    }

    private static boolean isNonPositive(long value) {
        return value <= 0;
    }

    private static boolean isInvalidConditionGroup(int conditionGroup) {
        return conditionGroup < 1;
    }
}
