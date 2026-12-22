package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.Optional;

public interface BrokerRepository extends PortalRepository<BrokerEntity, Long> {

    @Override
    default String resourceName() {
        return "Broker";
    }

    Optional<BrokerEntity> findByCode(BrokerCode code);
}
