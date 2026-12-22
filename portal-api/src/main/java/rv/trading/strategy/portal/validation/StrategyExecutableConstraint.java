package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class StrategyExecutableConstraint implements BusinessConstraint<Boolean> {

    @Override
    public Optional<BusinessViolation> validate(Boolean executable) {
        if (!Boolean.TRUE.equals(executable)) {
            return BusinessValidationChain.violation(PortalBusinessError.STRATEGY_EXECUTION_NOT_ALLOWED);
        }
        return Optional.empty();
    }
}
