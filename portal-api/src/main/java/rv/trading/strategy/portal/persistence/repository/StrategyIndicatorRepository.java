package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;

import java.util.List;

public interface StrategyIndicatorRepository extends JpaRepository<StrategyIndicatorEntity, Long> {
    List<StrategyIndicatorEntity> findByStrategyId(Long strategyId);
}
