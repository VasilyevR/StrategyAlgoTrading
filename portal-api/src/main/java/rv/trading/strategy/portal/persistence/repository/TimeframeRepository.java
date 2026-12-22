package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.util.Optional;

public interface TimeframeRepository extends PortalRepository<TimeframeEntity, Long> {

    @Override
    default String resourceName() {
        return "Timeframe";
    }

    Optional<TimeframeEntity> findByCode(TimeframeCode code);
}
