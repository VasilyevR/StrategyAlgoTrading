package rv.trading.strategy.engine.core.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.event.BotControlEvent;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.PositionSizer;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class AlgotradingWorkerManager implements SmartLifecycle {

    private static final Logger LOGGER = LoggerFactory.getLogger(AlgotradingWorkerManager.class);

    private final ConcurrentHashMap<Long, WorkerSlot> workers = new ConcurrentHashMap<>();

    private final RuntimeConfigPort runtimeConfigPort;

    private final StrategyConfigValidator configValidator;

    private final MarketHistoryPort marketHistoryPort;

    private final BrokerExecutionPort brokerExecutionPort;

    private final WorkerPersistenceService persistenceService;

    private final PositionSizer positionSizer;

    private final SignalBitMaskEvaluator signalEvaluator;

    private final IndicatorRegistry indicatorRegistry;

    private volatile boolean running;

    public AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                                    StrategyConfigValidator configValidator,
                                    MarketHistoryPort marketHistoryPort,
                                    BrokerExecutionPort brokerExecutionPort,
                                    WorkerPersistenceService persistenceService,
                                    PositionSizer positionSizer,
                                    SignalBitMaskEvaluator signalEvaluator,
                                    IndicatorRegistry indicatorRegistry) {
        this.runtimeConfigPort = runtimeConfigPort;
        this.configValidator = configValidator;
        this.marketHistoryPort = marketHistoryPort;
        this.brokerExecutionPort = brokerExecutionPort;
        this.persistenceService = persistenceService;
        this.positionSizer = positionSizer;
        this.signalEvaluator = signalEvaluator;
        this.indicatorRegistry = indicatorRegistry;
    }

    public void startWorker(AlgotradingRuntimeConfig config) {
        if (config == null) {
            return;
        }

        AtomicReference<WorkerSlot> newSlot = new AtomicReference<>();
        workers.compute(config.algotradingId(), (algotradingId, existing) -> {
            if (existing != null && !existing.closed && !existing.worker.isStopped()) {
                LOGGER.debug("Worker already active: algotradingId={}", algotradingId);
                return existing;
            }
            if (existing != null) {
                existing.close();
                existing.thread.interrupt();
            }

            AlgotradingWorker worker = new AlgotradingWorker();
            worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                    brokerExecutionPort, runtimeConfigPort, persistenceService, positionSizer,
                    signalEvaluator, indicatorRegistry);
            WorkerSlot slot = new WorkerSlot(algotradingId, worker);
            slot.enqueue(worker::warmUp);
            newSlot.set(slot);
            return slot;
        });

        WorkerSlot createdSlot = newSlot.get();
        if (createdSlot != null) {
            createdSlot.start();
        }
    }

    public void stopWorker(long algotradingId) {
        stopWorker(algotradingId, true);
    }

    public void reloadWorker(long algotradingId) {
        stopWorker(algotradingId, false);
        runtimeConfigPort.loadConfig(algotradingId).ifPresent(this::startWorker);
    }

    public void dispatchTick(TickEvent tick) {
        if (tick == null) {
            return;
        }
        for (WorkerSlot slot : workers.values()) {
            AlgotradingRuntimeConfig config = slot.worker.getConfig();
            if (config != null && config.instrumentPairId() == tick.instrumentPairId()) {
                slot.enqueue(() -> slot.worker.onTick(tick));
            }
        }
    }

    public void dispatchCandle(CandleEvent candle) {
        if (candle == null) {
            return;
        }
        for (WorkerSlot slot : workers.values()) {
            AlgotradingRuntimeConfig config = slot.worker.getConfig();
            if (config != null && config.instrumentPairId() == candle.instrumentPairId()
                    && config.timeframeCode() == candle.timeframeCode() && candle.closed()) {
                slot.enqueue(() -> slot.worker.onCandleClosed(candle));
            }
        }
    }

    public void ensureStopLossForOpenPosition(Long algotradingId, Long positionId) {
        if (algotradingId == null || positionId == null) {
            return;
        }
        WorkerSlot slot = workers.get(algotradingId);
        if (slot != null && !slot.closed && !slot.worker.isStopped()) {
            slot.enqueue(() -> slot.worker.ensureStopLossForPosition(positionId));
        }
    }

    public void handleControlEvent(BotControlEvent event) {
        if (event == null || event.command() == null) {
            return;
        }
        switch (event.command()) {
            case START -> runtimeConfigPort.loadConfig(event.algotradingId())
                    .ifPresent(this::startWorker);
            case STOP -> stopWorker(event.algotradingId());
            case RELOAD_PARAMS -> reloadWorker(event.algotradingId());
        }
    }

    @Override
    public void start() {
        running = true;
        for (AlgotradingRuntimeConfig config : runtimeConfigPort.loadActiveConfigs()) {
            startWorker(config);
        }
    }

    @Override
    public void stop() {
        running = false;
        for (Long algotradingId : List.copyOf(workers.keySet())) {
            stopWorker(algotradingId, false);
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void stopWorker(long algotradingId, boolean reportStatus) {
        WorkerSlot slot = workers.remove(algotradingId);
        if (slot == null) {
            return;
        }
        slot.close();
        if (reportStatus) {
            slot.worker.stop();
        } else {
            slot.worker.shutdown();
        }
        slot.thread.interrupt();
    }

    private final class WorkerSlot {

        private final long algotradingId;

        private final AlgotradingWorker worker;

        private final BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();

        private final Thread thread;

        private volatile boolean closed;

        private WorkerSlot(long algotradingId, AlgotradingWorker worker) {
            this.algotradingId = algotradingId;
            this.worker = worker;
            this.thread = Thread.ofVirtual()
                    .name("algotrading-worker-" + algotradingId)
                    .unstarted(this::run);
        }

        private void start() {
            thread.start();
        }

        private void enqueue(Runnable task) {
            if (closed) {
                return;
            }
            tasks.offer(task);
            if (closed) {
                tasks.remove(task);
            }
        }

        private void close() {
            closed = true;
            tasks.clear();
        }

        private void run() {
            try {
                while (!closed && !worker.isStopped()) {
                    Runnable task;
                    try {
                        task = tasks.take();
                    } catch (InterruptedException interrupted) {
                        break;
                    }
                    if (!closed) {
                        task.run();
                    }
                }
            } finally {
                workers.remove(algotradingId, this);
            }
        }
    }
}
