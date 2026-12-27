package rv.trading.strategy.engine.core.backtest;

import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.SignalStatus;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.worker.WorkerPersistenceService;
import rv.trading.strategy.engine.persistence.entity.OrderEntity;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.entity.SignalEntity;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

public class BacktestWorkerPersistenceService extends WorkerPersistenceService {

    private final BacktestOrderLedger ledger;

    public BacktestWorkerPersistenceService(BacktestOrderLedger ledger) {
        super(null, null, null);
        this.ledger = ledger;
    }

    @Override
    public Optional<PositionEntity> loadOpenPosition(long brokerClientId, long instrumentPairId) {
        return ledger.findOpenPosition(brokerClientId, instrumentPairId);
    }

    @Override
    public boolean hasActiveOrders(long brokerClientId, long instrumentPairId) {
        return ledger.hasActiveNonStopOrders(brokerClientId, instrumentPairId);
    }

    @Override
    public Optional<OrderSide> loadLatestExecutedSignalDirection(long algotradingId) {
        return ledger.getSignals().stream()
                .filter(signal -> signal.getAlgotradingId() == algotradingId)
                .filter(signal -> signal.getStatus() == SignalStatus.EXECUTED)
                .max(Comparator.comparing(SignalEntity::getId))
                .map(SignalEntity::getSignalType)
                .flatMap(WorkerPersistenceService::directionFor);
    }

    @Override
    public Optional<OrderSide> loadLatestExecutedSignalDirection(long algotradingId, TimeframeCode timeframeCode) {
        return ledger.getSignals().stream()
                .filter(signal -> signal.getAlgotradingId() == algotradingId)
                .filter(signal -> signal.getTimeframeCode() == timeframeCode)
                .filter(signal -> signal.getStatus() == SignalStatus.EXECUTED)
                .max(Comparator.comparing(SignalEntity::getId))
                .map(SignalEntity::getSignalType)
                .flatMap(WorkerPersistenceService::directionFor);
    }

    @Override
    public boolean signalExists(SignalEntity candidate) {
        return ledger.getSignals().stream().anyMatch(signal ->
                Objects.equals(signal.getAlgotradingId(), candidate.getAlgotradingId())
                        && signal.getTimeframeCode() == candidate.getTimeframeCode()
                        && Objects.equals(signal.getCandleOpenTime(), candidate.getCandleOpenTime())
                        && signal.getSignalType() == candidate.getSignalType());
    }

    @Override
    public SignalEntity saveDetectedSignal(SignalEntity signal) {
        signal.setStatus(SignalStatus.DETECTED);
        return ledger.saveSignal(signal);
    }

    @Override
    public SignalEntity updateSignalStatus(SignalEntity signal, SignalStatus status, String errorMessage) {
        signal.setStatus(status);
        signal.setErrorMessage(errorMessage);
        return ledger.saveSignal(signal);
    }

    @Override
    public void markSignalExecuted(Long signalId) {
        ledger.findSignalById(signalId)
                .filter(signal -> signal.getStatus() == SignalStatus.DETECTED)
                .ifPresent(signal -> {
                    signal.setStatus(SignalStatus.EXECUTED);
                    ledger.saveSignal(signal);
                });
    }

    @Override
    public OrderEntity saveOrder(OrderEntity order) {
        return ledger.saveOrder(order);
    }

    @Override
    public PositionEntity savePosition(PositionEntity position) {
        return ledger.savePosition(position);
    }

    @Override
    public Optional<OrderEntity> loadStopOrder(Long positionId) {
        return ledger.findActiveStopOrder(positionId);
    }

    @Override
    public Optional<OrderEntity> findOrderByClientOrderId(String clientOrderId) {
        return ledger.findOrderByClientOrderId(clientOrderId);
    }

    @Override
    public List<OrderEntity> loadActiveOrders() {
        return List.of();
    }

    @Override
    public Optional<PositionEntity> loadPositionById(Long positionId) {
        return ledger.findPositionById(positionId);
    }
}
