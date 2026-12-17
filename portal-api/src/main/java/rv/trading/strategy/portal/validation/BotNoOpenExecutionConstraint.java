package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class BotNoOpenExecutionConstraint implements BusinessConstraint<BotExecutionSummaryView> {

    private final PortalBusinessError error;

    public BotNoOpenExecutionConstraint() {
        this(PortalBusinessError.BOT_HAS_ACTIVE_EXECUTION);
    }

    public BotNoOpenExecutionConstraint(PortalBusinessError error) {
        this.error = error;
    }

    @Override
    public Optional<BusinessViolation> validate(BotExecutionSummaryView summary) {
        if (summary.hasOpenPosition() || summary.hasActiveOrders()) {
            return BusinessValidationChain.violation(error);
        }
        return Optional.empty();
    }
}
