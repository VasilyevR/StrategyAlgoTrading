package rv.trading.strategy.engine.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.core.worker.WorkerPersistenceService;
import rv.trading.strategy.engine.persistence.repository.OrderRepository;
import rv.trading.strategy.engine.persistence.repository.PositionRepository;
import rv.trading.strategy.engine.persistence.repository.SignalRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExecutionHistoryCleanupServiceTest {

    private static final long ALGOTRADING_ID = 581L;

    @Mock
    private PositionRepository positionRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private SignalRepository signalRepository;

    private ExecutionHistoryCleanupService cleanupService;

    @BeforeEach
    void setUp() {
        cleanupService = new ExecutionHistoryCleanupService(positionRepository, orderRepository, signalRepository);
    }

    @Test
    void executionSummaryReportsOpenPositionActiveOrdersAndHistory() {
        when(positionRepository.existsByAlgotradingIdAndStatus(ALGOTRADING_ID, PositionStatus.OPEN))
                .thenReturn(true);
        when(orderRepository.existsByAlgotradingIdAndStatusIn(
                ALGOTRADING_ID, WorkerPersistenceService.ACTIVE_ORDER_STATUSES))
                .thenReturn(true);

        BotExecutionSummaryView summary = cleanupService.executionSummary(ALGOTRADING_ID);

        assertThat(summary).isEqualTo(new BotExecutionSummaryView(ALGOTRADING_ID, true, true, true));
    }

    @Test
    void executionSummaryReportsClosedHistoryWhenSignalExistsWithoutOpenPositionOrActiveOrders() {
        when(positionRepository.existsByAlgotradingIdAndStatus(ALGOTRADING_ID, PositionStatus.OPEN))
                .thenReturn(false);
        when(orderRepository.existsByAlgotradingIdAndStatusIn(
                ALGOTRADING_ID, WorkerPersistenceService.ACTIVE_ORDER_STATUSES))
                .thenReturn(false);
        when(positionRepository.existsByAlgotradingId(ALGOTRADING_ID)).thenReturn(false);
        when(orderRepository.existsByAlgotradingId(ALGOTRADING_ID)).thenReturn(false);
        when(signalRepository.existsByAlgotradingId(ALGOTRADING_ID)).thenReturn(true);

        BotExecutionSummaryView summary = cleanupService.executionSummary(ALGOTRADING_ID);

        assertThat(summary).isEqualTo(new BotExecutionSummaryView(ALGOTRADING_ID, true, false, false));
    }

    @Test
    void executionSummaryReportsEmptyHistoryWhenNoRecordsExist() {
        BotExecutionSummaryView summary = cleanupService.executionSummary(ALGOTRADING_ID);

        assertThat(summary).isEqualTo(new BotExecutionSummaryView(ALGOTRADING_ID, false, false, false));
    }

    @Test
    void removesBotOrdersAndTheirReferencesBeforeRemovingSignals() {
        cleanupService.deleteByAlgotradingId(ALGOTRADING_ID);

        InOrder deletionOrder = inOrder(positionRepository, orderRepository, signalRepository);
        deletionOrder.verify(orderRepository).clearParentOrderReferencesToBotOrders(ALGOTRADING_ID);
        deletionOrder.verify(orderRepository).clearPositionAndParentOrderReferences(ALGOTRADING_ID);
        deletionOrder.verify(positionRepository).clearAlgotradingReferences(ALGOTRADING_ID);
        deletionOrder.verify(orderRepository).deleteByAlgotradingId(ALGOTRADING_ID);
        deletionOrder.verify(orderRepository).clearSignalReferencesToBotSignals(ALGOTRADING_ID);
        deletionOrder.verify(signalRepository).deleteByAlgotradingId(ALGOTRADING_ID);
    }
}
