package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;

public interface InstrumentPairRepository extends JpaRepository<InstrumentPairEntity, Long> {
}
