package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;

import java.util.List;
import java.util.Optional;

public interface BrokerClientRepository extends JpaRepository<BrokerClientEntity, Long> {
    List<BrokerClientEntity> findByUserId(Long userId);

    Optional<BrokerClientEntity> findByIdAndUserId(Long id, Long userId);
}
