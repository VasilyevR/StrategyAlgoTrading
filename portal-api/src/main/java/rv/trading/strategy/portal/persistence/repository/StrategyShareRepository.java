package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.StrategyShareEntity;

import java.util.List;
import java.util.Optional;

public interface StrategyShareRepository extends PortalRepository<StrategyShareEntity, Long> {

    @Override
    default String resourceName() {
        return "Strategy share";
    }

    Optional<StrategyShareEntity> findByStrategyIdAndUserId(Long strategyId, Long userId);

    List<StrategyShareEntity> findByUserId(Long userId);
}
