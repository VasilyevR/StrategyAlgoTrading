package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;

import java.util.List;

public interface AlgotradingRepository extends JpaRepository<AlgotradingEntity, Long> {
    List<AlgotradingEntity> findByStatus(AlgotradingStatus status);

    List<AlgotradingEntity> findByStatusNot(AlgotradingStatus status);

    List<AlgotradingEntity> findByBrokerClientIdIn(List<Long> brokerClientIds);

    List<AlgotradingEntity> findByBrokerClientIdInAndStatusNot(List<Long> brokerClientIds, AlgotradingStatus status);

    boolean existsByStrategyIdAndStatusNotAndLeverageGreaterThan(Long strategyId, AlgotradingStatus status, int leverage);
}
