package rv.trading.strategy.engine.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.engine.persistence.repository.OrderRepository;
import rv.trading.strategy.engine.persistence.repository.SignalRepository;

@Service
public class ExecutionHistoryCleanupService {

    private final OrderRepository orderRepository;

    private final SignalRepository signalRepository;

    public ExecutionHistoryCleanupService(OrderRepository orderRepository, SignalRepository signalRepository) {
        this.orderRepository = orderRepository;
        this.signalRepository = signalRepository;
    }

    @Transactional
    public void deleteByAlgotradingId(long algotradingId) {
        orderRepository.clearParentOrderReferencesToBotOrders(algotradingId);
        orderRepository.clearPositionAndParentOrderReferences(algotradingId);
        orderRepository.deleteByAlgotradingId(algotradingId);
        orderRepository.clearSignalReferencesToBotSignals(algotradingId);
        signalRepository.deleteByAlgotradingId(algotradingId);
    }
}
