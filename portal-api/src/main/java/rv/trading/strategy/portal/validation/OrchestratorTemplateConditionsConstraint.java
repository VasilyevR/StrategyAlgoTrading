package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class OrchestratorTemplateConditionsConstraint implements BusinessConstraint<OrchestratorTemplateContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorTemplateContext context) {
        return OrchestratorConditionsConstraint.validateConditions(
                context.request().conditions(),
                context.indicatorsById()
        );
    }
}
