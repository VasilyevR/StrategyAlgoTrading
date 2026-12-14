package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class BotNoOpenExecutionConstraint implements BusinessConstraint<BotExecutionSummaryView> {

    @Override
    public Optional<BusinessViolation> validate(BotExecutionSummaryView summary) {
        if (summary.hasOpenPosition() || summary.hasActiveOrders()) {
            return BusinessValidationChain.violation(PortalBusinessError.BOT_HAS_ACTIVE_EXECUTION);
        }
        return Optional.empty();
    }
}
