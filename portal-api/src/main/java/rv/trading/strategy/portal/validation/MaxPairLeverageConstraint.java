package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class MaxPairLeverageConstraint implements BusinessConstraint<AlgotradingLeverageContext> {

    @Override
    public Optional<BusinessViolation> validate(AlgotradingLeverageContext context) {
        if (context.leverage() > 1 && context.pair() != null) {
            Integer maxLeverage = context.pair().getMaxLeverage();
            if (maxLeverage != null && context.leverage() > maxLeverage) {
                return BusinessValidationChain.violation(
                        PortalBusinessError.LEVERAGE_EXCEEDS_PAIR_MAX,
                        context.leverage(),
                        maxLeverage
                );
            }
        }
        return Optional.empty();
    }
}
