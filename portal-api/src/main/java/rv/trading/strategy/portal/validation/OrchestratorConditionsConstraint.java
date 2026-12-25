package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.indicator.IndicatorMetricCatalog;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class OrchestratorConditionsConstraint implements BusinessConstraint<OrchestratorRuleContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorRuleContext context) {
        return validateConditions(context.request().conditions(), context.indicatorsById());
    }

    public static Optional<BusinessViolation> validateConditions(
            List<BotOrchestratorConditionRequest> conditions,
            Map<Long, IndicatorEntity> indicatorsById) {
        if (conditions == null || conditions.isEmpty()) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_MIN_CONDITIONS_REQUIRED);
        }
        for (BotOrchestratorConditionRequest condition : conditions) {
            Optional<BusinessViolation> violation = validateCondition(indicatorsById, condition);
            if (violation.isPresent()) {
                return violation;
            }
        }
        return Optional.empty();
    }

    private static Optional<BusinessViolation> validateCondition(
            Map<Long, IndicatorEntity> indicatorsById,
            BotOrchestratorConditionRequest condition) {
        IndicatorEntity left = indicatorsById.get(condition.leftIndicatorId());
        if (left == null || !IndicatorMetricCatalog.isValidMetric(left.getCode(), condition.leftMetricKey())) {
            return BusinessValidationChain.violation(
                    PortalBusinessError.ORCHESTRATOR_INVALID_METRIC_KEY,
                    condition.leftMetricKey(),
                    left == null ? "UNKNOWN" : left.getCode()
            );
        }
        if (condition.rightOperandType() == OrchestratorRightOperandType.THRESHOLD) {
            if (condition.rightThreshold() == null) {
                return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_THRESHOLD_REQUIRED);
            }
            return Optional.empty();
        }
        if (condition.rightIndicatorId() == null || condition.rightMetricKey() == null
                || condition.rightMetricKey().isBlank()) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_RIGHT_INDICATOR_REQUIRED);
        }
        IndicatorEntity right = indicatorsById.get(condition.rightIndicatorId());
        if (right == null || !IndicatorMetricCatalog.isValidMetric(right.getCode(), condition.rightMetricKey())) {
            return BusinessValidationChain.violation(
                    PortalBusinessError.ORCHESTRATOR_INVALID_METRIC_KEY,
                    condition.rightMetricKey(),
                    right == null ? "UNKNOWN" : right.getCode()
            );
        }
        return Optional.empty();
    }
}
