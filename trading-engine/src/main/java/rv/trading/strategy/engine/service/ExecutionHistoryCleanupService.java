package rv.trading.strategy.engine.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.core.worker.WorkerPersistenceService;
import rv.trading.strategy.engine.persistence.repository.OrderRepository;
import rv.trading.strategy.engine.persistence.repository.PositionRepository;
import rv.trading.strategy.engine.persistence.repository.SignalRepository;

@Service
public class ExecutionHistoryCleanupService {

    private final PositionRepository positionRepository;

    private final OrderRepository orderRepository;

    private final SignalRepository signalRepository;

    public ExecutionHistoryCleanupService(PositionRepository positionRepository,
                                          OrderRepository orderRepository,
                                          SignalRepository signalRepository) {
        this.positionRepository = positionRepository;
        this.orderRepository = orderRepository;
        this.signalRepository = signalRepository;
    }

    @Transactional(readOnly = true)
    public BotExecutionSummaryView executionSummary(long algotradingId) {
        boolean hasOpenPosition = positionRepository.existsByAlgotradingIdAndStatus(
                algotradingId, PositionStatus.OPEN);
        boolean hasActiveOrders = orderRepository.existsByAlgotradingIdAndStatusIn(
                algotradingId, WorkerPersistenceService.ACTIVE_ORDER_STATUSES);
        boolean hasHistory = hasOpenPosition
                || hasActiveOrders
                || positionRepository.existsByAlgotradingId(algotradingId)
                || orderRepository.existsByAlgotradingId(algotradingId)
                || signalRepository.existsByAlgotradingId(algotradingId);
        return new BotExecutionSummaryView(algotradingId, hasHistory, hasOpenPosition, hasActiveOrders);
    }

    @Transactional
    public void deleteByAlgotradingId(long algotradingId) {
        orderRepository.clearParentOrderReferencesToBotOrders(algotradingId);
        orderRepository.clearPositionAndParentOrderReferences(algotradingId);
        positionRepository.clearAlgotradingReferences(algotradingId);
        orderRepository.deleteByAlgotradingId(algotradingId);
        orderRepository.clearSignalReferencesToBotSignals(algotradingId);
        signalRepository.deleteByAlgotradingId(algotradingId);
    }
}
