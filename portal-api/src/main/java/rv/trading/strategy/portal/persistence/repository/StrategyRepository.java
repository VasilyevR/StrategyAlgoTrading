package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.StrategyEntity;

import java.util.List;

public interface StrategyRepository extends PortalRepository<StrategyEntity, Long> {

    @Override
    default String resourceName() {
        return "Strategy";
    }

    List<StrategyEntity> findByUserId(Long userId);

    List<StrategyEntity> findByUserIdIsNull();
}
