package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;

import java.util.List;
import java.util.Optional;

public interface IndicatorRepository extends PortalRepository<IndicatorEntity, Long> {

    @Override
    default String resourceName() {
        return "Indicator";
    }

    List<IndicatorEntity> findAllByOrderByIdAsc();

    Optional<IndicatorEntity> findByCode(IndicatorCode code);
}
