package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class LeveragedMarketTypeConstraint implements BusinessConstraint<AlgotradingLeverageContext> {

    @Override
    public Optional<BusinessViolation> validate(AlgotradingLeverageContext context) {
        if (context.leverage() > 1
                && context.pair() != null
                && !isLeveragedMarketType(context.pair().getMarketType())) {
            return BusinessValidationChain.violation(PortalBusinessError.LEVERAGE_UNSUPPORTED_MARKET);
        }
        return Optional.empty();
    }

    private static boolean isLeveragedMarketType(InstrumentMarketType marketType) {
        return marketType == InstrumentMarketType.LINEAR_PERPETUAL
                || marketType == InstrumentMarketType.MARGIN;
    }
}
