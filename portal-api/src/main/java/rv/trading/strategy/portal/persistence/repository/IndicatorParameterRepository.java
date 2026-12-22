package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;

import java.util.Collection;
import java.util.List;

public interface IndicatorParameterRepository extends PortalRepository<IndicatorParameterEntity, Long> {

    @Override
    default String resourceName() {
        return "Indicator parameter";
    }

    List<IndicatorParameterEntity> findByIndicatorId(Long indicatorId);

    List<IndicatorParameterEntity> findByIndicatorIdIn(Collection<Long> indicatorIds);
}
