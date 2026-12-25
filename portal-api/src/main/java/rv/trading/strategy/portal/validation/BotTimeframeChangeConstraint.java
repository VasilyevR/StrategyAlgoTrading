package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;

import java.util.Optional;

public class BotTimeframeChangeConstraint implements BusinessConstraint<AlgotradingTimeframeChangeContext> {

    @Override
    public Optional<BusinessViolation> validate(AlgotradingTimeframeChangeContext context) {
        Long requestedTimeframeId = context.requestedTimeframeId();
        if (requestedTimeframeId != null
                && !requestedTimeframeId.equals(context.bot().getTimeframeId())
                && context.bot().getStatus() == AlgotradingStatus.ACTIVE) {
            return BusinessValidationChain.violation(PortalBusinessError.BOT_TIMEFRAME_CHANGE_REQUIRES_STOPPED);
        }
        return Optional.empty();
    }
}
