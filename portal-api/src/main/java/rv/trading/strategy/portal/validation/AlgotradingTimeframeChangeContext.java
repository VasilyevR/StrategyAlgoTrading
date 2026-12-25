package rv.trading.strategy.portal.validation;

import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;

public record AlgotradingTimeframeChangeContext(
        AlgotradingEntity bot,
        Long requestedTimeframeId
) {
}
