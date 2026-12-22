package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;

import java.util.List;
import java.util.Optional;

public interface BrokerClientRepository extends PortalRepository<BrokerClientEntity, Long> {

    @Override
    default String resourceName() {
        return "Broker client";
    }

    List<BrokerClientEntity> findByUserId(Long userId);

    Optional<BrokerClientEntity> findByIdAndUserId(Long id, Long userId);
}
