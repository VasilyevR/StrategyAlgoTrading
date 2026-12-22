package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class StrategyCopyAllowedConstraint implements BusinessConstraint<Boolean> {

    @Override
    public Optional<BusinessViolation> validate(Boolean copyAllowed) {
        if (!Boolean.TRUE.equals(copyAllowed)) {
            return BusinessValidationChain.violation(PortalBusinessError.STRATEGY_COPY_NOT_ALLOWED);
        }
        return Optional.empty();
    }
}
