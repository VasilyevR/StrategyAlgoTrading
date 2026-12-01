package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;

import java.util.List;

public interface StrategyRepository extends JpaRepository<StrategyEntity, Long> {
    List<StrategyEntity> findByUserId(Long userId);

    List<StrategyEntity> findByUserIdIsNull();
}
