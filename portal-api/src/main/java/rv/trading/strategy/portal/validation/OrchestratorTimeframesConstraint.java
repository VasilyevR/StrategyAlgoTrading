package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class OrchestratorTimeframesConstraint implements BusinessConstraint<OrchestratorRuleContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorRuleContext context) {
        List<Long> requestedIds = context.request().timeframeIds();
        if (requestedIds == null) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_MIN_TIMEFRAMES_REQUIRED);
        }
        Set<Long> distinctRequested = requestedIds.stream().collect(Collectors.toSet());
        if (distinctRequested.size() < minimumTimeframes(context.request().conditions())
                || context.resolvedTimeframes().size() != distinctRequested.size()) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_MIN_TIMEFRAMES_REQUIRED);
        }
        Set<Long> resolvedIds = context.resolvedTimeframes().stream()
                .map(TimeframeEntity::getId)
                .collect(Collectors.toSet());
        if (context.creating() && !resolvedIds.contains(context.bot().getTimeframeId())) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_BOT_TIMEFRAME_NOT_INCLUDED);
        }
        return Optional.empty();
    }

    private static int minimumTimeframes(List<BotOrchestratorConditionRequest> conditions) {
        boolean switchesTimeframes = conditions != null && conditions.stream()
                .anyMatch(condition -> OrchestratorModeConstraint.resolveAction(condition)
                        != OrchestratorActionType.PAUSE);
        return switchesTimeframes ? 2 : 1;
    }
}
