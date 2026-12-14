package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class MinimumLeverageConstraint implements BusinessConstraint<AlgotradingLeverageContext> {

    @Override
    public Optional<BusinessViolation> validate(AlgotradingLeverageContext context) {
        if (context.leverage() < 1) {
            return BusinessValidationChain.violation(PortalBusinessError.LEVERAGE_MINIMUM_REQUIRED);
        }
        return Optional.empty();
    }
}
