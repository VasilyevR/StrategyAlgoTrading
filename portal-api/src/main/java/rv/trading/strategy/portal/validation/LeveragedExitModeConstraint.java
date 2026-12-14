package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class LeveragedExitModeConstraint implements BusinessConstraint<AlgotradingLeverageContext> {

    @Override
    public Optional<BusinessViolation> validate(AlgotradingLeverageContext context) {
        if (context.leverage() > 1 && context.strategy() != null) {
            ExitMode exitMode = context.strategy().getExitMode();
            if (exitMode != ExitMode.TRAILING_STOP && exitMode != ExitMode.HYBRID) {
                return BusinessValidationChain.violation(PortalBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP);
            }
        }
        return Optional.empty();
    }
}
