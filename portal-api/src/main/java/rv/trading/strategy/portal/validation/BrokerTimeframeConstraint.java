package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class BrokerTimeframeConstraint implements BusinessConstraint<BrokerTimeframeContext> {

    @Override
    public Optional<BusinessViolation> validate(BrokerTimeframeContext context) {
        if (context.brokerCode() == BrokerCode.BITFINEX && context.timeframeCode() == TimeframeCode.H4) {
            return BusinessValidationChain.violation(
                    PortalBusinessError.UNSUPPORTED_BROKER_TIMEFRAME,
                    context.timeframeCode(),
                    context.brokerCode()
            );
        }
        return Optional.empty();
    }
}
