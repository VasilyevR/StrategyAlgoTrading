package rv.trading.strategy.engine.core.backtest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.event.TickEvent;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;
import rv.trading.strategy.engine.core.sizing.PositionSizer;
import rv.trading.strategy.engine.core.worker.AlgotradingWorker;
import rv.trading.strategy.engine.core.worker.BarSeriesBuffer;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Component
@RequiredArgsConstructor
public class BacktestSimulationRunner {

    private final MarketHistoryPort marketHistoryPort;

    private final StrategyConfigValidator configValidator;

    private final SignalBitMaskEvaluator signalEvaluator;

    private final IndicatorRegistry indicatorRegistry;

    private final OrchestratorConditionEvaluator orchestratorConditionEvaluator;

    private final BacktestMetricsCalculator metricsCalculator;

    public BacktestReport run(
            BacktestRequest request,
            AlgotradingRuntimeConfig config,
            BrokerCode brokerCode,
            String marketCategory
    ) {
        return run(request, config, brokerCode, marketCategory, BacktestProgressListener.NO_OP);
    }

    public BacktestReport run(
            BacktestRequest request,
            AlgotradingRuntimeConfig config,
            BrokerCode brokerCode,
            String marketCategory,
            BacktestProgressListener progressListener
    ) {
        Set<TimeframeCode> timeframes = resolveTimeframes(config);
        TimeframeCode baseTimeframe = resolveBaseTimeframe(timeframes);
        Map<TimeframeCode, List<CandleEvent>> warmupByTimeframe = new EnumMap<>(TimeframeCode.class);
        Map<TimeframeCode, List<CandleEvent>> replayByTimeframe = new EnumMap<>(TimeframeCode.class);
        List<CandleEvent> monitoredClosedCandles = new ArrayList<>();
        int totalFetchCalls = countPlannedFetchCalls(request, timeframes);
        AtomicInteger completedFetchCalls = new AtomicInteger();
        Duration maxWarmupDuration = Duration.ofDays(BacktestConstants.MAX_HISTORY_RANGE_DAYS);
        long fetchStartNanos = System.nanoTime();
        progressListener.onProgress(BacktestConstants.PROGRESS_PERCENT_START,
                BacktestConstants.PROGRESS_STAGE_STARTING);

        for (TimeframeCode timeframe : timeframes) {
            Duration warmupDuration = timeframe.duration().multipliedBy(BacktestConstants.WARMUP_BARS);
            if (warmupDuration.compareTo(maxWarmupDuration) > 0) {
                warmupDuration = maxWarmupDuration;
            }
            Instant warmupFrom = request.from().minus(warmupDuration);
            List<CandleEvent> warmupFetched = loadCandlesInRange(
                    config.instrumentPairId(),
                    timeframe,
                    warmupFrom,
                    request.from(),
                    () -> reportFetchProgress(progressListener, completedFetchCalls, totalFetchCalls)
            );
            List<CandleEvent> warmupList = new ArrayList<>();
            if (warmupFetched != null) {
                for (CandleEvent candle : warmupFetched) {
                    if (candle != null && candle.openTime() != null && candle.openTime().isBefore(request.from())) {
                        warmupList.add(candle);
                    }
                }
            }
            warmupByTimeframe.put(timeframe, warmupList);

            List<CandleEvent> replayFetched = loadCandlesInRange(
                    config.instrumentPairId(),
                    timeframe,
                    request.from(),
                    request.to(),
                    () -> reportFetchProgress(progressListener, completedFetchCalls, totalFetchCalls)
            );
            List<CandleEvent> nonNullReplay = new ArrayList<>();
            if (replayFetched != null) {
                for (CandleEvent candle : replayFetched) {
                    if (candle != null) {
                        nonNullReplay.add(candle);
                        monitoredClosedCandles.add(candle);
                    }
                }
            }
            replayByTimeframe.put(timeframe, nonNullReplay);
        }

        BacktestDriverSeries driverSeries = resolveDriverCandles(
                request,
                config,
                brokerCode,
                marketCategory,
                baseTimeframe,
                replayByTimeframe,
                progressListener,
                completedFetchCalls,
                totalFetchCalls
        );
        long fetchMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - fetchStartNanos);
        List<CandleEvent> driverCandles = driverSeries.candles();
        driverCandles.sort(Comparator.comparing(CandleEvent::openTime, Comparator.nullsLast(Comparator.naturalOrder())));
        monitoredClosedCandles.sort(Comparator
                .comparing(CandleEvent::closeTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(candle -> candle.timeframeCode().duration()));

        BacktestClock clock = new BacktestClock(request.from());
        BacktestRuntimeConfigPort runtimeConfigPort = new BacktestRuntimeConfigPort(config, clock);
        BacktestOrderLedger ledger = new BacktestOrderLedger(request.initialBalance(), clock, runtimeConfigPort);
        BacktestWorkerPersistenceService persistence = new BacktestWorkerPersistenceService(ledger);
        SimulatedBrokerExecutionPort brokerPort = new SimulatedBrokerExecutionPort(
                ledger, request.feeRatePercent(), request.slippagePercent());
        PositionSizer positionSizer = new PositionSizer(brokerPort, indicatorRegistry);
        BacktestWarmupHistoryPort warmupPort = new BacktestWarmupHistoryPort(warmupByTimeframe);

        AlgotradingWorker worker = new AlgotradingWorker(clock);
        worker.initialize(
                config,
                new BarSeriesBuffer(),
                configValidator,
                warmupPort,
                brokerPort,
                runtimeConfigPort,
                persistence,
                positionSizer,
                signalEvaluator,
                indicatorRegistry,
                orchestratorConditionEvaluator
        );
        long replayStartNanos = System.nanoTime();
        worker.warmUp();

        if (worker.isStopped()) {
            String error = runtimeConfigPort.getLastErrorMessage();
            throw new IllegalArgumentException(
                    error != null && !error.isBlank() ? error : "Backtest worker failed during warm-up");
        }

        replay(worker, brokerPort, clock, config, runtimeConfigPort, driverSeries,
                monitoredClosedCandles, progressListener);

        if (!driverCandles.isEmpty()) {
            CandleEvent lastCandle = driverCandles.get(driverCandles.size() - 1);
            Instant closeTime = lastCandle.closeTime() != null ? lastCandle.closeTime() : request.to();
            clock.advanceTo(closeTime);
            brokerPort.closeOpenPositionAtEnd(
                    config.brokerClientId(),
                    config.instrumentPairId(),
                    lastCandle.close(),
                    closeTime
            );
        }
        long replayMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - replayStartNanos);

        BacktestReport report = metricsCalculator.buildReport(
                request,
                brokerCode,
                config.symbol(),
                ledger,
                runtimeConfigPort.getSwitches(),
                false
        );
        log.info(
                "Backtest completed for algotradingId={}, tickMode={}, driverCandles={}, trades={}, fetchMs={}, replayMs={}",
                config.algotradingId(),
                request.tickMode(),
                driverCandles.size(),
                report.totalTrades(),
                fetchMs,
                replayMs
        );
        return report;
    }

    private BacktestDriverSeries resolveDriverCandles(
            BacktestRequest request,
            AlgotradingRuntimeConfig config,
            BrokerCode brokerCode,
            String marketCategory,
            TimeframeCode baseTimeframe,
            Map<TimeframeCode, List<CandleEvent>> replayByTimeframe,
            BacktestProgressListener progressListener,
            AtomicInteger completedFetchCalls,
            int totalFetchCalls
    ) {
        List<CandleEvent> baseCandles = replayByTimeframe.getOrDefault(baseTimeframe, List.of());
        if (!request.tickMode().usesMinuteStream()) {
            return new BacktestDriverSeries(new ArrayList<>(baseCandles), false);
        }
        if (replayByTimeframe.containsKey(TimeframeCode.M1)) {
            return new BacktestDriverSeries(new ArrayList<>(replayByTimeframe.get(TimeframeCode.M1)), true);
        }
        List<CandleEvent> fetchedMinuteCandles = loadCandlesInRange(
                config.instrumentPairId(),
                TimeframeCode.M1,
                request.from(),
                request.to(),
                () -> reportFetchProgress(progressListener, completedFetchCalls, totalFetchCalls)
        );
        List<CandleEvent> minuteCandles = new ArrayList<>();
        if (fetchedMinuteCandles != null) {
            for (CandleEvent candle : fetchedMinuteCandles) {
                if (candle != null) {
                    minuteCandles.add(candle);
                }
            }
        }
        if (minuteCandles.isEmpty()) {
            log.warn("No M1 candles returned for algotradingId={}, falling back to {} candles",
                    config.algotradingId(), baseTimeframe);
            return new BacktestDriverSeries(new ArrayList<>(baseCandles), false);
        }
        return new BacktestDriverSeries(minuteCandles, true);
    }

    private void replay(
            AlgotradingWorker worker,
            SimulatedBrokerExecutionPort brokerPort,
            BacktestClock clock,
            AlgotradingRuntimeConfig config,
            BacktestRuntimeConfigPort runtimeConfigPort,
            BacktestDriverSeries driverSeries,
            List<CandleEvent> monitoredClosedCandles,
            BacktestProgressListener progressListener
    ) {
        int monitoredIndex = 0;
        boolean minuteStreamActive = driverSeries.minuteStreamActive();
        int totalDriverCandles = driverSeries.candles().size();
        int processedDriverCandles = 0;
        int lastReportedPercent = BacktestConstants.FETCH_PROGRESS_MAX_PERCENT;
        for (CandleEvent driverCandle : driverSeries.candles()) {
            if (worker.isStopped()) {
                log.warn("Backtest worker stopped early for algotradingId={}, reason={}",
                        config.algotradingId(), runtimeConfigPort.getLastErrorMessage());
                break;
            }
            List<TickEvent> ticks = minuteStreamActive
                    ? buildMinuteOhlcTicks(driverCandle)
                    : buildOhlcTicks(driverCandle);
            for (TickEvent tick : ticks) {
                clock.advanceTo(tick.timestamp());
                brokerPort.updateMarketPrice(tick.lastPrice());
                brokerPort.evaluateStopTrigger(
                        config.brokerClientId(),
                        config.instrumentPairId(),
                        tick.lastPrice(),
                        tick.timestamp()
                );
                if (!minuteStreamActive) {
                    worker.onTick(tick);
                }
            }
            if (minuteStreamActive && !ticks.isEmpty()) {
                worker.onTick(ticks.get(ticks.size() - 1));
            }
            Instant closeTime = driverCandle.closeTime() != null ? driverCandle.closeTime() : driverCandle.openTime();
            clock.advanceTo(closeTime);

            while (monitoredIndex < monitoredClosedCandles.size()) {
                CandleEvent monitoredCandle = monitoredClosedCandles.get(monitoredIndex);
                Instant monitoredCloseTime = monitoredCandle.closeTime() != null
                        ? monitoredCandle.closeTime()
                        : monitoredCandle.openTime();
                if (monitoredCloseTime != null && !monitoredCloseTime.isAfter(closeTime)) {
                    worker.onCandleClosed(monitoredCandle);
                    monitoredIndex++;
                } else {
                    break;
                }
            }
            processedDriverCandles++;
            int percent = BacktestConstants.FETCH_PROGRESS_MAX_PERCENT
                    + (int) ((processedDriverCandles * (long) BacktestConstants.REPLAY_PROGRESS_PERCENT_RANGE)
                    / totalDriverCandles);
            if (percent > lastReportedPercent) {
                progressListener.onProgress(percent, BacktestConstants.PROGRESS_STAGE_SIMULATING_TRADES);
                lastReportedPercent = percent;
            }
        }

        while (!worker.isStopped() && monitoredIndex < monitoredClosedCandles.size()) {
            CandleEvent monitoredCandle = monitoredClosedCandles.get(monitoredIndex);
            Instant monitoredCloseTime = monitoredCandle.closeTime() != null
                    ? monitoredCandle.closeTime()
                    : monitoredCandle.openTime();
            if (monitoredCloseTime != null) {
                clock.advanceTo(monitoredCloseTime);
            }
            worker.onCandleClosed(monitoredCandle);
            monitoredIndex++;
        }
    }

    List<CandleEvent> loadCandlesInRange(
            long instrumentPairId,
            TimeframeCode timeframe,
            Instant from,
            Instant to,
            Runnable afterLoad
    ) {
        boolean chunkedMinuteRange = timeframe == TimeframeCode.M1
                && Duration.between(from, to).compareTo(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS)) > 0;
        Duration chunkDuration = Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS);
        List<CandleEvent> candles = new ArrayList<>();
        Instant chunkFrom = from;
        do {
            Instant chunkTo = chunkedMinuteRange && chunkFrom.plus(chunkDuration).isBefore(to)
                    ? chunkFrom.plus(chunkDuration)
                    : to;
            List<CandleEvent> fetched = marketHistoryPort.loadCandlesInRange(
                    instrumentPairId, timeframe, chunkFrom, chunkTo);
            if (fetched != null) {
                candles.addAll(fetched);
            }
            afterLoad.run();
            chunkFrom = chunkTo;
        } while (chunkFrom.isBefore(to));
        if (chunkedMinuteRange) {
            candles.sort(Comparator.nullsLast(Comparator.comparing(CandleEvent::openTime,
                    Comparator.nullsLast(Comparator.naturalOrder()))));
        }
        return candles;
    }

    private int countPlannedFetchCalls(BacktestRequest request, Set<TimeframeCode> timeframes) {
        int calls = 0;
        Duration maxWarmupDuration = Duration.ofDays(BacktestConstants.MAX_HISTORY_RANGE_DAYS);
        for (TimeframeCode timeframe : timeframes) {
            Duration warmupDuration = timeframe.duration().multipliedBy(BacktestConstants.WARMUP_BARS);
            if (warmupDuration.compareTo(maxWarmupDuration) > 0) {
                warmupDuration = maxWarmupDuration;
            }
            Instant warmupFrom = request.from().minus(warmupDuration);
            calls += rangeLoadCallCount(timeframe, warmupFrom, request.from());
            calls += rangeLoadCallCount(timeframe, request.from(), request.to());
        }
        if (request.tickMode().usesMinuteStream() && !timeframes.contains(TimeframeCode.M1)) {
            calls += rangeLoadCallCount(TimeframeCode.M1, request.from(), request.to());
        }
        return calls;
    }

    private int rangeLoadCallCount(TimeframeCode timeframe, Instant from, Instant to) {
        if (timeframe != TimeframeCode.M1
                || Duration.between(from, to).compareTo(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS)) <= 0) {
            return 1;
        }
        int calls = 0;
        Instant chunkFrom = from;
        Duration chunkDuration = Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS);
        while (chunkFrom.isBefore(to)) {
            calls++;
            chunkFrom = chunkFrom.plus(chunkDuration).isBefore(to) ? chunkFrom.plus(chunkDuration) : to;
        }
        return calls;
    }

    private void reportFetchProgress(
            BacktestProgressListener progressListener,
            AtomicInteger completedFetchCalls,
            int totalFetchCalls
    ) {
        int completed = completedFetchCalls.incrementAndGet();
        int percent = (int) ((completed * (long) BacktestConstants.FETCH_PROGRESS_MAX_PERCENT) / totalFetchCalls);
        progressListener.onProgress(percent, BacktestConstants.PROGRESS_STAGE_LOADING_MARKET_DATA);
    }

    private static List<TickEvent> buildOhlcTicks(CandleEvent candle) {
        BigDecimal open = candle.open();
        BigDecimal high = candle.high();
        BigDecimal low = candle.low();
        BigDecimal close = candle.close();
        boolean bullish = close.compareTo(open) >= 0;

        BigDecimal second = bullish ? low : high;
        BigDecimal third = bullish ? high : low;

        Instant start = candle.openTime() != null ? candle.openTime() : candle.closeTime();
        Duration duration = candle.timeframeCode().duration();
        Duration quarter = duration.dividedBy(4);

        return List.of(
                new TickEvent(candle.instrumentPairId(), candle.symbol(), open, open, open, start),
                new TickEvent(candle.instrumentPairId(), candle.symbol(), second, second, second, start.plus(quarter)),
                new TickEvent(candle.instrumentPairId(), candle.symbol(), third, third, third, start.plus(quarter.multipliedBy(2))),
                new TickEvent(candle.instrumentPairId(), candle.symbol(), close, close, close, start.plus(quarter.multipliedBy(3)))
        );
    }

    private static List<TickEvent> buildMinuteOhlcTicks(CandleEvent candle) {
        BigDecimal open = candle.open();
        BigDecimal high = candle.high();
        BigDecimal low = candle.low();
        BigDecimal close = candle.close();
        boolean bullish = close.compareTo(open) >= 0;

        BigDecimal second = bullish ? low : high;
        BigDecimal third = bullish ? high : low;

        Duration duration = candle.timeframeCode().duration();
        Instant start = candle.openTime() != null ? candle.openTime() : candle.closeTime().minus(duration);
        Instant end = candle.closeTime() != null ? candle.closeTime() : start.plus(duration);
        Duration quarter = Duration.between(start, end).dividedBy(4);
        Instant closeTickTime = end.minusSeconds(1);

        return List.of(
                new TickEvent(candle.instrumentPairId(), candle.symbol(), open, open, open, start),
                new TickEvent(candle.instrumentPairId(), candle.symbol(), second, second, second, start.plus(quarter)),
                new TickEvent(candle.instrumentPairId(), candle.symbol(), third, third, third, start.plus(quarter.multipliedBy(2))),
                new TickEvent(candle.instrumentPairId(), candle.symbol(), close, close, close, closeTickTime)
        );
    }

    private static Set<TimeframeCode> resolveTimeframes(AlgotradingRuntimeConfig config) {
        Set<TimeframeCode> timeframes = EnumSet.of(config.timeframeCode());
        if (config.orchestrator() != null && config.orchestrator().enabled()
                && config.orchestrator().timeframes() != null) {
            timeframes.addAll(config.orchestrator().timeframes());
        }
        if (config.orchestrator() != null && config.orchestrator().enabled()
                && config.orchestrator().observerTimeframe() != null) {
            timeframes.add(config.orchestrator().observerTimeframe());
        }
        return timeframes;
    }

    private static TimeframeCode resolveBaseTimeframe(Set<TimeframeCode> timeframes) {
        return timeframes.stream()
                .min(Comparator.comparing(TimeframeCode::duration))
                .orElseThrow(() -> new IllegalArgumentException("At least one timeframe is required for backtest"));
    }
}
