package rv.trading.strategy.engine.core.worker;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.event.BotControlEvent;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.port.execution.BrokerExecutionPort;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.AccountMarginGuard;
import rv.trading.strategy.engine.core.sizing.PositionSizer;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
@Component
public class AlgotradingWorkerManager implements SmartLifecycle {
    private static final long DEFAULT_STARTUP_RETRY_DELAY_MILLIS = 5_000L;

    private final ConcurrentHashMap<Long, WorkerSlot> workers = new ConcurrentHashMap<>();
    private final AtomicReference<Thread> startupRetryThread = new AtomicReference<>();
    private final ReentrantLock lifecycleLock = new ReentrantLock();
    private long lifecycleGeneration;

    private final RuntimeConfigPort runtimeConfigPort;

    private final StrategyConfigValidator configValidator;

    private final MarketHistoryPort marketHistoryPort;

    private final BrokerExecutionPort brokerExecutionPort;

    private final WorkerPersistenceService persistenceService;

    private final PositionSizer positionSizer;

    private final AccountMarginGuard accountMarginGuard;

    private final SignalBitMaskEvaluator signalEvaluator;

    private final OrchestratorConditionEvaluator orchestratorConditionEvaluator;

    private final IndicatorRegistry indicatorRegistry;
    private final long startupRetryDelayMillis;

    private volatile boolean running;

    AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                             StrategyConfigValidator configValidator,
                             MarketHistoryPort marketHistoryPort,
                             BrokerExecutionPort brokerExecutionPort,
                             WorkerPersistenceService persistenceService,
                             PositionSizer positionSizer,
                             SignalBitMaskEvaluator signalEvaluator,
                             IndicatorRegistry indicatorRegistry) {
        this(runtimeConfigPort, configValidator, marketHistoryPort, brokerExecutionPort,
                persistenceService, positionSizer, signalEvaluator,
                new OrchestratorConditionEvaluator(indicatorRegistry), indicatorRegistry);
    }

    @Autowired
    public AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                                    StrategyConfigValidator configValidator,
                                    MarketHistoryPort marketHistoryPort,
                                    BrokerExecutionPort brokerExecutionPort,
                                    WorkerPersistenceService persistenceService,
                                    PositionSizer positionSizer,
                                    AccountMarginGuard accountMarginGuard,
                                    SignalBitMaskEvaluator signalEvaluator,
                                    OrchestratorConditionEvaluator orchestratorConditionEvaluator,
                                    IndicatorRegistry indicatorRegistry) {
        this(runtimeConfigPort, configValidator, marketHistoryPort, brokerExecutionPort,
                persistenceService, positionSizer, accountMarginGuard, signalEvaluator,
                indicatorRegistry, orchestratorConditionEvaluator, DEFAULT_STARTUP_RETRY_DELAY_MILLIS);
    }

    AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                             StrategyConfigValidator configValidator,
                             MarketHistoryPort marketHistoryPort,
                             BrokerExecutionPort brokerExecutionPort,
                             WorkerPersistenceService persistenceService,
                             PositionSizer positionSizer,
                             SignalBitMaskEvaluator signalEvaluator,
                             OrchestratorConditionEvaluator orchestratorConditionEvaluator,
                             IndicatorRegistry indicatorRegistry) {
        this(runtimeConfigPort, configValidator, marketHistoryPort, brokerExecutionPort,
                persistenceService, positionSizer, new AccountMarginGuard(), signalEvaluator,
                indicatorRegistry, orchestratorConditionEvaluator, DEFAULT_STARTUP_RETRY_DELAY_MILLIS);
    }

    AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                             StrategyConfigValidator configValidator,
                             MarketHistoryPort marketHistoryPort,
                             BrokerExecutionPort brokerExecutionPort,
                             WorkerPersistenceService persistenceService,
                             PositionSizer positionSizer,
                             SignalBitMaskEvaluator signalEvaluator,
                             IndicatorRegistry indicatorRegistry,
                             long startupRetryDelayMillis) {
        this(runtimeConfigPort, configValidator, marketHistoryPort, brokerExecutionPort,
                persistenceService, positionSizer, signalEvaluator, indicatorRegistry,
                new OrchestratorConditionEvaluator(indicatorRegistry), startupRetryDelayMillis);
    }

    AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                             StrategyConfigValidator configValidator,
                             MarketHistoryPort marketHistoryPort,
                             BrokerExecutionPort brokerExecutionPort,
                             WorkerPersistenceService persistenceService,
                             PositionSizer positionSizer,
                             SignalBitMaskEvaluator signalEvaluator,
                             IndicatorRegistry indicatorRegistry,
                             OrchestratorConditionEvaluator orchestratorConditionEvaluator,
                             long startupRetryDelayMillis) {
        this(runtimeConfigPort, configValidator, marketHistoryPort, brokerExecutionPort,
                persistenceService, positionSizer, new AccountMarginGuard(), signalEvaluator,
                indicatorRegistry, orchestratorConditionEvaluator, startupRetryDelayMillis);
    }

    AlgotradingWorkerManager(RuntimeConfigPort runtimeConfigPort,
                             StrategyConfigValidator configValidator,
                             MarketHistoryPort marketHistoryPort,
                             BrokerExecutionPort brokerExecutionPort,
                             WorkerPersistenceService persistenceService,
                             PositionSizer positionSizer,
                             AccountMarginGuard accountMarginGuard,
                             SignalBitMaskEvaluator signalEvaluator,
                             IndicatorRegistry indicatorRegistry,
                             OrchestratorConditionEvaluator orchestratorConditionEvaluator,
                             long startupRetryDelayMillis) {
        this.runtimeConfigPort = runtimeConfigPort;
        this.configValidator = configValidator;
        this.marketHistoryPort = marketHistoryPort;
        this.brokerExecutionPort = brokerExecutionPort;
        this.persistenceService = persistenceService;
        this.positionSizer = positionSizer;
        this.accountMarginGuard = accountMarginGuard;
        this.signalEvaluator = signalEvaluator;
        this.orchestratorConditionEvaluator = orchestratorConditionEvaluator;
        this.indicatorRegistry = indicatorRegistry;
        this.startupRetryDelayMillis = Math.max(0L, startupRetryDelayMillis);
    }

    public void startWorker(AlgotradingRuntimeConfig config) {
        if (config == null) {
            return;
        }

        AtomicReference<WorkerSlot> newSlot = new AtomicReference<>();
        workers.compute(config.algotradingId(), (algotradingId, existing) -> {
            if (existing != null && !existing.closed && !existing.worker.isStopped()) {
                log.debug("Worker already active: algotradingId={}", algotradingId);
                return existing;
            }
            if (existing != null) {
                existing.close();
                existing.thread.interrupt();
            }

            AlgotradingWorker worker = new AlgotradingWorker();
            worker.initialize(config, new BarSeriesBuffer(), configValidator, marketHistoryPort,
                    brokerExecutionPort, runtimeConfigPort, persistenceService, positionSizer,
                    signalEvaluator, indicatorRegistry, orchestratorConditionEvaluator, accountMarginGuard);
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
                    && slot.worker.acceptsTimeframe(candle.timeframeCode()) && candle.closed()) {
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
        long generation;
        lifecycleLock.lock();
        try {
            if (running) {
                return;
            }
            running = true;
            generation = ++lifecycleGeneration;
        } finally {
            lifecycleLock.unlock();
        }
        try {
            if (!tryLoadActiveConfigs(generation)) {
                scheduleStartupRetry(generation);
            }
        } catch (RuntimeException exception) {
            lifecycleLock.lock();
            try {
                if (generation == lifecycleGeneration) {
                    running = false;
                }
            } finally {
                lifecycleLock.unlock();
            }
            throw exception;
        }
    }

    @Override
    public void stop() {
        lifecycleLock.lock();
        try {
            running = false;
            lifecycleGeneration++;
            Thread retryThread = startupRetryThread.getAndSet(null);
            if (retryThread != null) {
                retryThread.interrupt();
            }
            for (Long algotradingId : List.copyOf(workers.keySet())) {
                stopWorker(algotradingId, false);
            }
        } finally {
            lifecycleLock.unlock();
        }
    }

    private boolean tryLoadActiveConfigs(long generation) {
        try {
            List<AlgotradingRuntimeConfig> configs = runtimeConfigPort.loadActiveConfigs();
            lifecycleLock.lock();
            try {
                if (!running || generation != lifecycleGeneration) {
                    return true;
                }
                for (AlgotradingRuntimeConfig config : configs) {
                    startWorker(config);
                }
            } finally {
                lifecycleLock.unlock();
            }
            return true;
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            log.warn("Portal API unavailable during startup, will retry loading active configs in background: {}",
                    exception.getMessage());
            return false;
        }
    }

    private void scheduleStartupRetry(long generation) {
        lifecycleLock.lock();
        try {
            if (!running || generation != lifecycleGeneration) {
                return;
            }
            Thread thread = Thread.ofVirtual()
                    .name("algotrading-startup-retry")
                    .unstarted(() -> {
                        try {
                            while (running && !Thread.currentThread().isInterrupted()) {
                                if (startupRetryDelayMillis > 0L) {
                                    Thread.sleep(startupRetryDelayMillis);
                                }
                                if (!running || tryLoadActiveConfigs(generation)) {
                                    break;
                                }
                            }
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                        } catch (RuntimeException exception) {
                            log.error("Failed to load active configs during startup retry", exception);
                        } finally {
                            startupRetryThread.compareAndSet(Thread.currentThread(), null);
                        }
                    });
            if (startupRetryThread.compareAndSet(null, thread)) {
                thread.start();
            }
        } finally {
            lifecycleLock.unlock();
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
