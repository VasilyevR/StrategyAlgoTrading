package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class OrchestratorTemplateNameUniqueConstraint implements BusinessConstraint<OrchestratorTemplateContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorTemplateContext context) {
        if (context.nameAlreadyExists()) {
            return BusinessValidationChain.violation(
                    PortalBusinessError.ORCHESTRATOR_TEMPLATE_NAME_EXISTS,
                    context.request().name()
            );
        }
        return Optional.empty();
    }
}
