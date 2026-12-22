package rv.trading.strategy.engine.persistence.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    @Modifying
    @Query("update OrderEntity child set child.parentOrderId = null "
            + "where child.parentOrderId in "
            + "(select parent.id from OrderEntity parent where parent.algotradingId = :algotradingId)")
    void clearParentOrderReferencesToBotOrders(@Param("algotradingId") long algotradingId);

    @Modifying
    @Query("update OrderEntity executionOrder set executionOrder.positionId = null, "
            + "executionOrder.parentOrderId = null "
            + "where executionOrder.algotradingId = :algotradingId")
    void clearPositionAndParentOrderReferences(@Param("algotradingId") long algotradingId);

    @Modifying
    @Query("delete from OrderEntity executionOrder where executionOrder.algotradingId = :algotradingId")
    void deleteByAlgotradingId(@Param("algotradingId") long algotradingId);

    @Modifying
    @Query("update OrderEntity executionOrder set executionOrder.signalId = null "
            + "where executionOrder.signalId in "
            + "(select signal.id from SignalEntity signal where signal.algotradingId = :algotradingId)")
    void clearSignalReferencesToBotSignals(@Param("algotradingId") long algotradingId);

    Page<OrderEntity> findByBrokerClientIdIn(Collection<Long> brokerClientIds, Pageable pageable);

    List<OrderEntity> findByStatusIn(Collection<OrderStatus> statuses);

    boolean existsByBrokerClientIdAndInstrumentPairIdAndStatusIn(
            Long brokerClientId,
            Long instrumentPairId,
            Collection<OrderStatus> statuses
    );

    boolean existsByAlgotradingId(long algotradingId);

    boolean existsByAlgotradingIdAndStatusIn(long algotradingId, Collection<OrderStatus> statuses);

    Optional<OrderEntity> findFirstByPositionIdAndOrderTypeAndStatusIn(
            Long positionId,
            OrderType orderType,
            Collection<OrderStatus> statuses
    );

    Optional<OrderEntity> findByClientOrderId(String clientOrderId);
}
