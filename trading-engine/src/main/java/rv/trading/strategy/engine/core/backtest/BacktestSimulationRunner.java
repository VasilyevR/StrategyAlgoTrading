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
        Set<TimeframeCode> timeframes = resolveTimeframes(config);
        TimeframeCode baseTimeframe = resolveBaseTimeframe(timeframes);
        Map<TimeframeCode, List<CandleEvent>> warmupByTimeframe = new EnumMap<>(TimeframeCode.class);
        Map<TimeframeCode, List<CandleEvent>> replayByTimeframe = new EnumMap<>(TimeframeCode.class);
        List<CandleEvent> monitoredClosedCandles = new ArrayList<>();
        Duration maxWarmupDuration = Duration.ofDays(BacktestConstants.MAX_HISTORY_RANGE_DAYS);
        long fetchStartNanos = System.nanoTime();

        for (TimeframeCode timeframe : timeframes) {
            Duration warmupDuration = timeframe.duration().multipliedBy(BacktestConstants.WARMUP_BARS);
            if (warmupDuration.compareTo(maxWarmupDuration) > 0) {
                warmupDuration = maxWarmupDuration;
            }
            Instant warmupFrom = request.from().minus(warmupDuration);
            List<CandleEvent> warmupFetched = marketHistoryPort.loadHistoricalRange(
                    brokerCode,
                    config.instrumentPairId(),
                    config.symbol(),
                    marketCategory,
                    timeframe,
                    warmupFrom,
                    request.from()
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

            List<CandleEvent> replayFetched = marketHistoryPort.loadHistoricalRange(
                    brokerCode,
                    config.instrumentPairId(),
                    config.symbol(),
                    marketCategory,
                    timeframe,
                    request.from(),
                    request.to()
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
                replayByTimeframe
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

        replay(worker, brokerPort, clock, config, runtimeConfigPort, driverSeries, monitoredClosedCandles);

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
            Map<TimeframeCode, List<CandleEvent>> replayByTimeframe
    ) {
        List<CandleEvent> baseCandles = replayByTimeframe.getOrDefault(baseTimeframe, List.of());
        if (!request.tickMode().usesMinuteStream()) {
            return new BacktestDriverSeries(new ArrayList<>(baseCandles), false);
        }
        if (replayByTimeframe.containsKey(TimeframeCode.M1)) {
            return new BacktestDriverSeries(new ArrayList<>(replayByTimeframe.get(TimeframeCode.M1)), true);
        }
        List<CandleEvent> fetchedMinuteCandles = marketHistoryPort.loadHistoricalRange(
                brokerCode,
                config.instrumentPairId(),
                config.symbol(),
                marketCategory,
                TimeframeCode.M1,
                request.from(),
                request.to()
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
            List<CandleEvent> monitoredClosedCandles
    ) {
        int monitoredIndex = 0;
        boolean minuteStreamActive = driverSeries.minuteStreamActive();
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
        return timeframes;
    }

    private static TimeframeCode resolveBaseTimeframe(Set<TimeframeCode> timeframes) {
        return timeframes.stream()
                .min(Comparator.comparing(TimeframeCode::duration))
                .orElseThrow(() -> new IllegalArgumentException("At least one timeframe is required for backtest"));
    }
}
