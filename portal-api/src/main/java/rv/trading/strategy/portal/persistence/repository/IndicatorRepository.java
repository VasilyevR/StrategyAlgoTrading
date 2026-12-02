package rv.trading.strategy.portal.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;

import java.util.List;
import java.util.Optional;

public interface IndicatorRepository extends JpaRepository<IndicatorEntity, Long> {
    List<IndicatorEntity> findAllByOrderByIdAsc();

    Optional<IndicatorEntity> findByCode(IndicatorCode code);
}
