package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class AdminCannotDisableSelfConstraint implements BusinessConstraint<Boolean> {

    @Override
    public Optional<BusinessViolation> validate(Boolean disablingSelf) {
        if (Boolean.TRUE.equals(disablingSelf)) {
            return BusinessValidationChain.violation(PortalBusinessError.ADMIN_SELF_DISABLE_FORBIDDEN);
        }
        return Optional.empty();
    }
}
