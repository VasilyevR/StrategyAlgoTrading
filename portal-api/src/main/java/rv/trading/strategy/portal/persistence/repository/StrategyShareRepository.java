package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.StrategyShareEntity;

import java.util.List;
import java.util.Optional;

public interface StrategyShareRepository extends JpaRepository<StrategyShareEntity, Long> {
    Optional<StrategyShareEntity> findByStrategyIdAndUserId(Long strategyId, Long userId);

    List<StrategyShareEntity> findByUserId(Long userId);
}
