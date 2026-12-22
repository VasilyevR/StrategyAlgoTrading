package rv.trading.strategy.engine.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PositionRepository extends JpaRepository<PositionEntity, Long> {

    List<PositionEntity> findByBrokerClientIdInOrderByOpenedAtDesc(Collection<Long> brokerClientIds);

    List<PositionEntity> findByBrokerClientIdInAndStatusOrderByOpenedAtDesc(
            Collection<Long> brokerClientIds,
            PositionStatus status
    );

    Optional<PositionEntity> findFirstByBrokerClientIdAndInstrumentPairIdAndStatus(
            Long brokerClientId,
            Long instrumentPairId,
            PositionStatus status
    );

    List<PositionEntity> findByAlgotradingIdAndStatus(long algotradingId, PositionStatus status);

    @Query("select distinct p.algotradingId from PositionEntity p "
            + "where p.algotradingId in :algotradingIds and p.status = :status")
    List<Long> findDistinctAlgotradingIdsByStatus(@Param("algotradingIds") Collection<Long> algotradingIds,
                                                  @Param("status") PositionStatus status);

    boolean existsByAlgotradingId(long algotradingId);

    boolean existsByAlgotradingIdAndStatus(long algotradingId, PositionStatus status);

    @Modifying
    @Query("update PositionEntity position set position.algotradingId = null "
            + "where position.algotradingId = :algotradingId")
    void clearAlgotradingReferences(@Param("algotradingId") long algotradingId);
}
