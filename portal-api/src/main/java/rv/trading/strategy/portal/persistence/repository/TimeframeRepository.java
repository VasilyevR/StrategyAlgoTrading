package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.util.Optional;

public interface TimeframeRepository extends JpaRepository<TimeframeEntity, Long> {
    Optional<TimeframeEntity> findByCode(TimeframeCode code);
}
