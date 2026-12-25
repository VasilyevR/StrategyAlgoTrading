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
        List<CandleEvent> baseCandles = new ArrayList<>();
        List<CandleEvent> higherTimeframeCandles = new ArrayList<>();
        Duration maxWarmupDuration = Duration.ofDays(BacktestConstants.MAX_HISTORY_RANGE_DAYS);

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
            if (replayFetched == null) {
                continue;
            }
            for (CandleEvent candle : replayFetched) {
                if (candle == null) {
                    continue;
                }
                if (timeframe == baseTimeframe) {
                    baseCandles.add(candle);
                } else {
                    higherTimeframeCandles.add(candle);
                }
            }
        }

        baseCandles.sort(Comparator.comparing(CandleEvent::openTime, Comparator.nullsLast(Comparator.naturalOrder())));
        higherTimeframeCandles.sort(Comparator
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
        worker.warmUp();

        if (worker.isStopped()) {
            String error = runtimeConfigPort.getLastErrorMessage();
            throw new IllegalArgumentException(
                    error != null && !error.isBlank() ? error : "Backtest worker failed during warm-up");
        }

        replay(worker, brokerPort, clock, config, runtimeConfigPort, baseCandles, higherTimeframeCandles);

        if (!baseCandles.isEmpty()) {
            CandleEvent lastCandle = baseCandles.get(baseCandles.size() - 1);
            Instant closeTime = lastCandle.closeTime() != null ? lastCandle.closeTime() : request.to();
            clock.advanceTo(closeTime);
            brokerPort.closeOpenPositionAtEnd(
                    config.brokerClientId(),
                    config.instrumentPairId(),
                    lastCandle.close(),
                    closeTime
            );
        }

        return metricsCalculator.buildReport(
                request,
                brokerCode,
                config.symbol(),
                ledger,
                runtimeConfigPort.getSwitches(),
                false
        );
    }

    private void replay(
            AlgotradingWorker worker,
            SimulatedBrokerExecutionPort brokerPort,
            BacktestClock clock,
            AlgotradingRuntimeConfig config,
            BacktestRuntimeConfigPort runtimeConfigPort,
            List<CandleEvent> baseCandles,
            List<CandleEvent> higherTimeframeCandles
    ) {
        int higherIndex = 0;
        for (CandleEvent baseCandle : baseCandles) {
            if (worker.isStopped()) {
                log.warn("Backtest worker stopped early for algotradingId={}, reason={}",
                        config.algotradingId(), runtimeConfigPort.getLastErrorMessage());
                break;
            }
            List<TickEvent> ticks = buildOhlcTicks(baseCandle);
            for (TickEvent tick : ticks) {
                clock.advanceTo(tick.timestamp());
                brokerPort.updateMarketPrice(tick.lastPrice());
                brokerPort.evaluateStopTrigger(
                        config.brokerClientId(),
                        config.instrumentPairId(),
                        tick.lastPrice(),
                        tick.timestamp()
                );
                worker.onTick(tick);
            }
            Instant closeTime = baseCandle.closeTime() != null ? baseCandle.closeTime() : baseCandle.openTime();
            clock.advanceTo(closeTime);
            worker.onCandleClosed(baseCandle);

            while (higherIndex < higherTimeframeCandles.size()) {
                CandleEvent higherCandle = higherTimeframeCandles.get(higherIndex);
                Instant higherCloseTime = higherCandle.closeTime() != null
                        ? higherCandle.closeTime()
                        : higherCandle.openTime();
                if (higherCloseTime != null && !higherCloseTime.isAfter(closeTime)) {
                    worker.onCandleClosed(higherCandle);
                    higherIndex++;
                } else {
                    break;
                }
            }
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
