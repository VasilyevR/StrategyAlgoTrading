package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.SizingMode;

import java.util.List;

public interface AlgotradingRepository extends PortalRepository<AlgotradingEntity, Long> {

    @Override
    default String resourceName() {
        return "Algotrading";
    }

    List<AlgotradingEntity> findByStatus(AlgotradingStatus status);

    List<AlgotradingEntity> findByStatusNot(AlgotradingStatus status);

    List<AlgotradingEntity> findByBrokerClientIdIn(List<Long> brokerClientIds);

    List<AlgotradingEntity> findByBrokerClientIdInAndStatusNot(List<Long> brokerClientIds, AlgotradingStatus status);

    List<AlgotradingEntity> findByBrokerClientIdAndStatus(Long brokerClientId, AlgotradingStatus status);

    boolean existsByStrategyIdAndStatusNotAndLeverageGreaterThan(Long strategyId, AlgotradingStatus status, int leverage);

    boolean existsByStrategyIdAndStatusNotAndSizingMode(Long strategyId, AlgotradingStatus status, SizingMode sizingMode);
}
