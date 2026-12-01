package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.Optional;

public interface BrokerRepository extends JpaRepository<BrokerEntity, Long> {
    Optional<BrokerEntity> findByCode(BrokerCode code);
}
