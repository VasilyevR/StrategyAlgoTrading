package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class OrchestratorTemplateModeConstraint implements BusinessConstraint<OrchestratorTemplateContext> {

    @Override
    public Optional<BusinessViolation> validate(OrchestratorTemplateContext context) {
        return OrchestratorModeConstraint.validateMode(
                context.request().mode(),
                context.request().observerTimeframeId(),
                context.request().conditions()
        );
    }
}
