package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;

public interface InstrumentRepository extends JpaRepository<InstrumentEntity, Long> {
}
