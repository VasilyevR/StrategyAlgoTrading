package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class StrategyOwnerEditableConstraint implements BusinessConstraint<Boolean> {

    @Override
    public Optional<BusinessViolation> validate(Boolean owned) {
        if (!Boolean.TRUE.equals(owned)) {
            return BusinessValidationChain.violation(PortalBusinessError.STRATEGY_READ_ONLY);
        }
        return Optional.empty();
    }
}
