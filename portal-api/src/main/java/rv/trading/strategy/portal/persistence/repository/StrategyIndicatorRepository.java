package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;

import java.util.List;

public interface StrategyIndicatorRepository extends PortalRepository<StrategyIndicatorEntity, Long> {

    @Override
    default String resourceName() {
        return "Strategy indicator";
    }

    List<StrategyIndicatorEntity> findByStrategyId(Long strategyId);

    boolean existsByStrategyIdAndRole(Long strategyId, IndicatorRole role);
}
