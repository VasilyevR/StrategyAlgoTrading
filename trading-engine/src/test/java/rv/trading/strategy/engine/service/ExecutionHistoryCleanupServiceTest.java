package rv.trading.strategy.engine.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.engine.persistence.repository.OrderRepository;
import rv.trading.strategy.engine.persistence.repository.SignalRepository;

import static org.mockito.Mockito.inOrder;

@ExtendWith(MockitoExtension.class)
class ExecutionHistoryCleanupServiceTest {

    private static final long ALGOTRADING_ID = 581L;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private SignalRepository signalRepository;

    private ExecutionHistoryCleanupService cleanupService;

    @BeforeEach
    void setUp() {
        cleanupService = new ExecutionHistoryCleanupService(orderRepository, signalRepository);
    }

    @Test
    void removesBotOrdersAndTheirReferencesBeforeRemovingSignals() {
        cleanupService.deleteByAlgotradingId(ALGOTRADING_ID);

        InOrder deletionOrder = inOrder(orderRepository, signalRepository);
        deletionOrder.verify(orderRepository).clearParentOrderReferencesToBotOrders(ALGOTRADING_ID);
        deletionOrder.verify(orderRepository).clearPositionAndParentOrderReferences(ALGOTRADING_ID);
        deletionOrder.verify(orderRepository).deleteByAlgotradingId(ALGOTRADING_ID);
        deletionOrder.verify(orderRepository).clearSignalReferencesToBotSignals(ALGOTRADING_ID);
        deletionOrder.verify(signalRepository).deleteByAlgotradingId(ALGOTRADING_ID);
    }
}
