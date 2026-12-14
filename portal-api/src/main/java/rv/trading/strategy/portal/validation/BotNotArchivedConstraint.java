package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;

import java.util.Optional;

public class BotNotArchivedConstraint implements BusinessConstraint<AlgotradingEntity> {

    private final PortalBusinessError error;

    public BotNotArchivedConstraint() {
        this(PortalBusinessError.BOT_ARCHIVED_READ_ONLY);
    }

    public BotNotArchivedConstraint(PortalBusinessError error) {
        this.error = error;
    }

    @Override
    public Optional<BusinessViolation> validate(AlgotradingEntity entity) {
        if (entity.getStatus() == AlgotradingStatus.ARCHIVED) {
            return BusinessValidationChain.violation(error);
        }
        return Optional.empty();
    }
}
