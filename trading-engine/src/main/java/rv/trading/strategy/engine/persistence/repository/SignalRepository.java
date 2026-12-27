package rv.trading.strategy.engine.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rv.trading.strategy.contracts.enums.SignalStatus;
import rv.trading.strategy.contracts.enums.SignalType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.time.Instant;
import java.util.Optional;

public interface SignalRepository extends JpaRepository<SignalEntity, Long> {

    @Modifying
    @Query("delete from SignalEntity signal where signal.algotradingId = :algotradingId")
    void deleteByAlgotradingId(@Param("algotradingId") long algotradingId);

    Page<SignalEntity> findByAlgotradingId(long algotradingId, Pageable pageable);

    Optional<SignalEntity> findFirstByAlgotradingIdAndStatusOrderByCreatedAtDesc(
            long algotradingId,
            SignalStatus status
    );

    Optional<SignalEntity> findFirstByAlgotradingIdAndTimeframeCodeAndStatusOrderByCreatedAtDesc(
            long algotradingId,
            TimeframeCode timeframeCode,
            SignalStatus status
    );

    boolean existsByAlgotradingId(long algotradingId);

    boolean existsByAlgotradingIdAndTimeframeCodeAndCandleOpenTimeAndSignalType(
            long algotradingId, TimeframeCode timeframeCode, Instant candleOpenTime, SignalType signalType);
}
