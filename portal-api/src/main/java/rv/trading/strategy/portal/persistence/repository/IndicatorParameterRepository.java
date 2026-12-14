package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;

import java.util.Collection;
import java.util.List;

public interface IndicatorParameterRepository extends JpaRepository<IndicatorParameterEntity, Long> {
    List<IndicatorParameterEntity> findByIndicatorId(Long indicatorId);

    List<IndicatorParameterEntity> findByIndicatorIdIn(Collection<Long> indicatorIds);
}
