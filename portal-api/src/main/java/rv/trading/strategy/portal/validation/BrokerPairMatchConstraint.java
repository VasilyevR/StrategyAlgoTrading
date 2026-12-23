package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class BrokerPairMatchConstraint implements BusinessConstraint<BrokerPairMatchContext> {

    @Override
    public Optional<BusinessViolation> validate(BrokerPairMatchContext context) {
        if (context.clientBrokerId() == null
                || context.pairBrokerId() == null
                || !context.clientBrokerId().equals(context.pairBrokerId())) {
            return BusinessValidationChain.violation(PortalBusinessError.BOT_BROKER_PAIR_MISMATCH);
        }
        return Optional.empty();
    }
}
