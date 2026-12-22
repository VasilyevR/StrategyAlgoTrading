package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;

import java.util.List;

public interface StrategyIndicatorRepository extends PortalRepository<StrategyIndicatorEntity, Long> {

    @Override
    default String resourceName() {
        return "Strategy indicator";
    }

    List<StrategyIndicatorEntity> findByStrategyId(Long strategyId);
}
