package rv.trading.strategy.collector.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.collector.persistence.entity.CandleCoverageEntity;

import java.util.List;

public interface CandleCoverageRepository extends JpaRepository<CandleCoverageEntity, Long> {

    List<CandleCoverageEntity> findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(
            long instrumentPairId,
            long timeframeId
    );
}
