package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class OrchestratorRuleNotDuplicateConstraint implements BusinessConstraint<OrchestratorRuleContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorRuleContext context) {
        if (context.creating() && context.ruleAlreadyExists()) {
            return BusinessValidationChain.violation(PortalBusinessError.ORCHESTRATOR_RULE_ALREADY_EXISTS);
        }
        return Optional.empty();
    }
}
