package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;

import java.util.List;
import java.util.Optional;

public class OrchestratorModeConstraint implements BusinessConstraint<OrchestratorRuleContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorRuleContext context) {
        return validateMode(
                context.request().mode(),
                context.request().observerTimeframeId(),
                context.request().conditions()
        );
    }

    public static Optional<BusinessViolation> validateMode(OrchestratorMode mode,
                                                           Long observerTimeframeId,
                                                           List<BotOrchestratorConditionRequest> conditions) {
        OrchestratorMode resolvedMode = mode == null ? OrchestratorMode.PRIORITY_STICKY : mode;
        if (resolvedMode == OrchestratorMode.STEP_LADDER && observerTimeframeId == null) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_OBSERVER_TIMEFRAME_REQUIRED);
        }
        if (conditions == null) {
            return Optional.empty();
        }
        if (resolvedMode == OrchestratorMode.STEP_LADDER && !hasStepCondition(conditions)) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_STEP_CONDITION_REQUIRED);
        }
        for (BotOrchestratorConditionRequest condition : conditions) {
            Optional<BusinessViolation> violation = validateActionForMode(resolvedMode, resolveAction(condition));
            if (violation.isPresent()) {
                return violation;
            }
        }
        return Optional.empty();
    }

    public static OrchestratorActionType resolveAction(BotOrchestratorConditionRequest condition) {
        return condition.actionType() == null ? OrchestratorActionType.ACTIVATE : condition.actionType();
    }

    private static Optional<BusinessViolation> validateActionForMode(OrchestratorMode mode,
                                                                     OrchestratorActionType actionType) {
        if (isAllowedInMode(mode, actionType)) {
            return Optional.empty();
        }
        return BusinessValidationChain.violation(
                PortalBusinessError.ORCHESTRATOR_ACTION_NOT_ALLOWED_FOR_MODE, actionType.name(), mode.name());
    }

    private static boolean isAllowedInMode(OrchestratorMode mode, OrchestratorActionType actionType) {
        return switch (actionType) {
            case PAUSE -> true;
            case ACTIVATE -> mode != OrchestratorMode.STEP_LADDER;
            case STEP_UP, STEP_DOWN -> mode == OrchestratorMode.STEP_LADDER;
        };
    }

    private static boolean hasStepCondition(List<BotOrchestratorConditionRequest> conditions) {
        return conditions.stream()
                .map(OrchestratorModeConstraint::resolveAction)
                .anyMatch(actionType -> actionType == OrchestratorActionType.STEP_UP
                        || actionType == OrchestratorActionType.STEP_DOWN);
    }
}
