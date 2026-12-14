package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;

import java.util.Optional;

public class BotNotActiveConstraint implements BusinessConstraint<AlgotradingEntity> {

    @Override
    public Optional<BusinessViolation> validate(AlgotradingEntity entity) {
        if (entity.getStatus() == AlgotradingStatus.ACTIVE) {
            return BusinessValidationChain.violation(PortalBusinessError.BOT_STOP_REQUIRED);
        }
        return Optional.empty();
    }
}
