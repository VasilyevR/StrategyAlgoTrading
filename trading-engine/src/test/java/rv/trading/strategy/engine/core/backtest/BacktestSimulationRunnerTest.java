package rv.trading.strategy.engine.core.backtest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.engine.core.indicator.IndicatorParamKeys;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.indicator.IndicatorSnapshotKeys;
import rv.trading.strategy.engine.core.indicator.evaluator.SarIndicatorEvaluator;
import rv.trading.strategy.engine.core.indicator.evaluator.SmaCrossIndicatorEvaluator;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;
import rv.trading.strategy.engine.core.signal.SignalBitMaskEvaluator;
import rv.trading.strategy.engine.core.signal.StrategyConfigValidator;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class BacktestSimulationRunnerTest {

    private static final long ALGOTRADING_ID = 10L;

    private static final long BROKER_CLIENT_ID = 20L;

    private static final long INSTRUMENT_PAIR_ID = 30L;

    private static final String SYMBOL = "BTCUSDT";

    private static final String MARKET_CATEGORY = "linear";

    @Mock
    private MarketHistoryPort marketHistoryPort;

    private BacktestSimulationRunner runner;

    @BeforeEach
    void setUp() {
        IndicatorRegistry indicatorRegistry = new IndicatorRegistry(List.of(
                new SmaCrossIndicatorEvaluator(),
                new SarIndicatorEvaluator()
        ));
        StrategyConfigValidator validator = new StrategyConfigValidator(indicatorRegistry);
        SignalBitMaskEvaluator signalEvaluator = new SignalBitMaskEvaluator(indicatorRegistry);
        OrchestratorConditionEvaluator orchestratorEvaluator = new OrchestratorConditionEvaluator(indicatorRegistry);
        BacktestMetricsCalculator metricsCalculator = new BacktestMetricsCalculator();
        runner = new BacktestSimulationRunner(
                marketHistoryPort,
                validator,
                signalEvaluator,
                indicatorRegistry,
                orchestratorEvaluator,
                metricsCalculator
        );
    }

    @Test
    void runsRealWorkerWithWarmupCandlesOverSmaCrossoverAndComputesReport() {
        Instant from = Instant.parse("2026-01-01T04:00:00Z");
        List<CandleEvent> warmupCandles = buildCandles(
                TimeframeCode.H1,
                Instant.parse("2026-01-01T00:00:00Z"),
                new double[]{100, 100, 98, 96}
        );
        List<CandleEvent> replayCandles = buildCandles(
                TimeframeCode.H1,
                from,
                new double[]{94, 92, 95, 100, 108, 115, 120, 118, 112, 105, 98, 95}
        );
        Instant to = replayCandles.get(replayCandles.size() - 1).closeTime();
        Instant expectedWarmupFrom = from.minus(TimeframeCode.H1.duration().multipliedBy(BacktestConstants.WARMUP_BARS));

        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.H1,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                null
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.1"), new BigDecimal("0.05"), BacktestTickMode.OHLC_4_TICKS
        );

        given(marketHistoryPort.loadCandlesInRange(
                INSTRUMENT_PAIR_ID,
                TimeframeCode.H1, expectedWarmupFrom, from
        )).willReturn(warmupCandles);
        given(marketHistoryPort.loadCandlesInRange(
                INSTRUMENT_PAIR_ID,
                TimeframeCode.H1, from, to
        )).willReturn(replayCandles);

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        assertThat(report.algotradingId()).isEqualTo(ALGOTRADING_ID);
        assertThat(report.brokerCode()).isEqualTo(BrokerCode.BYBIT);
        assertThat(report.symbol()).isEqualTo(SYMBOL);
        assertThat(report.cached()).isFalse();
        assertThat(report.totalTrades()).isGreaterThan(0);
        assertThat(report.winningTrades() + report.losingTrades()).isEqualTo(report.totalTrades());
        assertThat(report.totalCommission()).isGreaterThan(BigDecimal.ZERO);
        assertThat(report.finalBalance()).isEqualTo(report.initialBalance().add(report.netPnl()));
        assertThat(report.timeframeSummaries()).isNotEmpty();
    }

    @Test
    void triggersIntraBarTrailingStopWithRiskPercentSizingAndUpdatesBalance() {
        Instant from = Instant.parse("2026-01-01T06:00:00Z");
        List<CandleEvent> warmupCandles = buildCandles(
                TimeframeCode.H1,
                Instant.parse("2026-01-01T00:00:00Z"),
                new double[]{70, 75, 80, 85, 92, 100}
        );
        List<CandleEvent> candles = buildCandles(
                TimeframeCode.H1,
                from,
                new double[]{98, 97, 96, 102, 110, 120, 128, 124, 105, 88}
        );
        Instant to = candles.get(candles.size() - 1).closeTime();
        Instant warmupFrom = from.minus(TimeframeCode.H1.duration().multipliedBy(BacktestConstants.WARMUP_BARS));

        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.H1,
                ExitMode.TRAILING_STOP,
                SizingMode.RISK_PERCENT,
                new BigDecimal("2"),
                5,
                List.of(
                        smaCrossIndicator(2, 4),
                        new StrategyIndicatorConfig(
                                IndicatorCode.SAR,
                                "Parabolic SAR",
                                IndicatorRole.TRAILING_STOP,
                                2,
                                Map.of(
                                        IndicatorParamKeys.ACCELERATION_START, 0.02,
                                        IndicatorParamKeys.ACCELERATION_INCREMENT, 0.02,
                                        IndicatorParamKeys.MAX_ACCELERATION, 0.2
                                )
                        )
                ),
                null
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.OHLC_4_TICKS
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.H1), eq(warmupFrom), eq(from)
        )).willReturn(warmupCandles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.H1), eq(from), eq(to)
        )).willReturn(candles);

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        assertThat(report.totalTrades()).isGreaterThan(0);
        assertThat(report.trades())
                .anySatisfy(trade -> assertThat(trade.exitReason()).isEqualTo(BacktestExitReason.TRAILING_STOP.name()));
        assertThat(report.finalBalance()).isEqualTo(report.initialBalance().add(report.netPnl()));
    }

    @Test
    void replaysBaseTimeframeTicksAndDeliversHigherTimeframeCandlesAtBoundaries() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        double[] m15Closes = {
                100, 99, 98, 97,
                96, 95, 97, 101,
                105, 110, 114, 118,
                116, 112, 106, 100
        };
        double[] h1Closes = {97, 101, 118, 100};
        List<CandleEvent> m15Candles = buildCandles(TimeframeCode.M15, from, m15Closes);
        List<CandleEvent> h1Candles = buildCandles(TimeframeCode.H1, from, h1Closes);
        Instant to = m15Candles.get(m15Candles.size() - 1).closeTime();

        OrchestratorRuntimeConfig orchestrator = new OrchestratorRuntimeConfig(
                true,
                OrchestratorMode.PRIORITY_STICKY,
                null,
                List.of(TimeframeCode.H1, TimeframeCode.M15),
                List.of(new OrchestratorConditionConfig(
                        IndicatorCode.SMA_CROSS,
                        Map.of(IndicatorParamKeys.FAST_PERIOD, 2, IndicatorParamKeys.SLOW_PERIOD, 4),
                        IndicatorSnapshotKeys.FAST,
                        ComparisonOperator.GT,
                        OrchestratorRightOperandType.THRESHOLD,
                        BigDecimal.ZERO,
                        null,
                        null,
                        null,
                        1,
                        OrchestratorActionType.ACTIVATE
                ))
        );
        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.M15,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                orchestrator
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.OHLC_4_TICKS
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M15), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M15), eq(from), eq(to)
        )).willReturn(m15Candles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.H1), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.H1), eq(from), eq(to)
        )).willReturn(h1Candles);

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        assertThat(report.orchestratorSwitchCount()).isGreaterThan(0);
        assertThat(report.orchestratorSwitches())
                .hasSize(report.orchestratorSwitchCount())
                .allSatisfy(sw -> {
                    assertThat(sw.switchedAt()).isAfterOrEqualTo(from);
                    assertThat(sw.switchedAt()).isBeforeOrEqualTo(to);
                });
        assertThat(report.totalTrades()).isGreaterThan(0);
        assertThat(report.timeframeSummaries()).isNotEmpty();
    }

    @Test
    void usesMinuteStreamForIntraBarEntryWithoutFetchingMinuteWarmupAndDeliversMonitoredCandlesAtCloseBoundaries() {
        Instant from = Instant.parse("2026-01-01T01:00:00Z");
        List<CandleEvent> m15Warmup = buildCandles(
                TimeframeCode.M15,
                Instant.parse("2026-01-01T00:00:00Z"),
                new double[]{100, 99, 98, 97}
        );
        CandleEvent firstM15 = new CandleEvent(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                TimeframeCode.M15,
                from,
                from.plus(Duration.ofMinutes(15)),
                new BigDecimal("97"),
                new BigDecimal("140"),
                new BigDecimal("96"),
                new BigDecimal("112"),
                BigDecimal.TEN,
                true
        );
        CandleEvent secondM15 = new CandleEvent(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                TimeframeCode.M15,
                from.plus(Duration.ofMinutes(15)),
                from.plus(Duration.ofMinutes(30)),
                new BigDecimal("112"),
                new BigDecimal("120"),
                new BigDecimal("110"),
                new BigDecimal("118"),
                BigDecimal.TEN,
                true
        );
        CandleEvent thirdM15 = new CandleEvent(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                TimeframeCode.M15,
                from.plus(Duration.ofMinutes(30)),
                from.plus(Duration.ofMinutes(45)),
                new BigDecimal("118"),
                new BigDecimal("121"),
                new BigDecimal("114"),
                new BigDecimal("116"),
                BigDecimal.TEN,
                true
        );
        CandleEvent fourthM15 = new CandleEvent(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                TimeframeCode.M15,
                from.plus(Duration.ofMinutes(45)),
                from.plus(Duration.ofMinutes(60)),
                new BigDecimal("116"),
                new BigDecimal("117"),
                new BigDecimal("100"),
                new BigDecimal("102"),
                BigDecimal.TEN,
                true
        );
        List<CandleEvent> m15Replay = List.of(firstM15, secondM15, thirdM15, fourthM15);
        List<CandleEvent> h1Replay = buildCandles(TimeframeCode.H1, from, new double[]{102});
        double[] minuteCloses = new double[60];
        for (int i = 0; i < 60; i++) {
            if (i < 5) {
                minuteCloses[i] = 97;
            } else if (i == 5) {
                minuteCloses[i] = 108;
            } else if (i < 15) {
                minuteCloses[i] = 112;
            } else if (i < 45) {
                minuteCloses[i] = 118;
            } else {
                minuteCloses[i] = 102;
            }
        }
        List<CandleEvent> m1Replay = buildCandles(TimeframeCode.M1, from, minuteCloses);
        Instant to = from.plus(Duration.ofMinutes(60));

        OrchestratorRuntimeConfig orchestrator = new OrchestratorRuntimeConfig(
                true,
                OrchestratorMode.PRIORITY_STICKY,
                null,
                List.of(TimeframeCode.H1, TimeframeCode.M15),
                List.of(new OrchestratorConditionConfig(
                        IndicatorCode.SMA_CROSS,
                        Map.of(IndicatorParamKeys.FAST_PERIOD, 2, IndicatorParamKeys.SLOW_PERIOD, 4),
                        IndicatorSnapshotKeys.FAST,
                        ComparisonOperator.GT,
                        OrchestratorRightOperandType.THRESHOLD,
                        BigDecimal.ZERO,
                        null,
                        null,
                        null,
                        1,
                        OrchestratorActionType.ACTIVATE
                ))
        );
        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.M15,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                orchestrator
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.M1_STREAM
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M15), any(Instant.class), eq(from)
        )).willReturn(m15Warmup);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M15), eq(from), eq(to)
        )).willReturn(m15Replay);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.H1), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.H1), eq(from), eq(to)
        )).willReturn(h1Replay);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), eq(from), eq(to)
        )).willReturn(m1Replay);

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        verify(marketHistoryPort, never()).loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), any(Instant.class), eq(from)
        );
        verify(marketHistoryPort, times(1)).loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), eq(from), eq(to)
        );
        assertThat(report.totalTrades()).isGreaterThan(0);
        assertThat(report.trades().getFirst().openedAt())
                .isAfterOrEqualTo(from.plus(Duration.ofMinutes(5)))
                .isBefore(from.plus(Duration.ofMinutes(15)));
        assertThat(report.trades().getFirst().entryPrice())
                .isGreaterThan(new BigDecimal("100"))
                .isLessThan(new BigDecimal("120"));
        assertThat(report.timeframeSummaries())
                .extracting(summary -> summary.timeframeCode())
                .doesNotContain(TimeframeCode.M1);
        assertThat(report.orchestratorSwitches())
                .allSatisfy(sw -> assertThat(sw.switchedAt()).isEqualTo(to));
    }

    @Test
    void reusesMinuteReplayCandlesWithoutFetchingTwiceWhenBotTimeframeIsM1() {
        Instant from = Instant.parse("2026-01-01T00:04:00Z");
        List<CandleEvent> warmupCandles = buildCandles(
                TimeframeCode.M1,
                Instant.parse("2026-01-01T00:00:00Z"),
                new double[]{100, 100, 98, 96}
        );
        List<CandleEvent> replayCandles = buildCandles(
                TimeframeCode.M1,
                from,
                new double[]{94, 92, 95, 100, 108, 115, 120, 118, 112, 105, 98, 95}
        );
        Instant to = replayCandles.get(replayCandles.size() - 1).closeTime();

        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.M1,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                null
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.M1_STREAM
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), any(Instant.class), eq(from)
        )).willReturn(warmupCandles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), eq(from), eq(to)
        )).willReturn(replayCandles);

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        verify(marketHistoryPort, times(1)).loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), eq(from), eq(to)
        );
        assertThat(report.totalTrades()).isGreaterThan(0);
    }

    @Test
    void chunksLongM1RangesAndMergesCandlesChronologically() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = from.plus(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS + 1L));
        Instant middle = from.plus(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS));
        List<CandleEvent> firstChunk = List.of(
                candleAt(TimeframeCode.M1, from.plus(Duration.ofDays(10))),
                candleAt(TimeframeCode.M1, from.plus(Duration.ofDays(1)))
        );
        CandleEvent secondChunkCandle = candleAt(TimeframeCode.M1, middle);
        given(marketHistoryPort.loadCandlesInRange(INSTRUMENT_PAIR_ID, TimeframeCode.M1, from, middle))
                .willReturn(firstChunk);
        given(marketHistoryPort.loadCandlesInRange(INSTRUMENT_PAIR_ID, TimeframeCode.M1, middle, to))
                .willReturn(List.of(secondChunkCandle));

        List<CandleEvent> candles = runner.loadCandlesInRange(
                INSTRUMENT_PAIR_ID, TimeframeCode.M1, from, to, () -> {
                });

        assertThat(candles)
                .extracting(CandleEvent::openTime)
                .containsExactly(
                        from.plus(Duration.ofDays(1)),
                        from.plus(Duration.ofDays(10)),
                        middle
                );
        verify(marketHistoryPort).loadCandlesInRange(INSTRUMENT_PAIR_ID, TimeframeCode.M1, from, middle);
        verify(marketHistoryPort).loadCandlesInRange(INSTRUMENT_PAIR_ID, TimeframeCode.M1, middle, to);
    }

    @Test
    void reportsMonotonicProgressFromStartThroughFetchAndReplay() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = from.plus(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS + 1L));
        Instant warmupFrom = from.minus(TimeframeCode.M1.duration().multipliedBy(BacktestConstants.WARMUP_BARS));
        List<CandleEvent> warmup = buildCandles(TimeframeCode.M1, warmupFrom, new double[]{100, 100, 98, 96});
        List<CandleEvent> firstChunk = buildCandles(TimeframeCode.M1, from.plus(Duration.ofDays(1)),
                new double[]{94, 92, 95});
        List<CandleEvent> secondChunk = buildCandles(TimeframeCode.M1, from.plus(Duration.ofDays(
                BacktestConstants.M1_RANGE_CHUNK_DAYS)), new double[]{100, 108, 115});
        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.M1,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                null
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.M1_STREAM
        );
        given(marketHistoryPort.loadCandlesInRange(INSTRUMENT_PAIR_ID, TimeframeCode.M1, warmupFrom, from))
                .willReturn(warmup);
        given(marketHistoryPort.loadCandlesInRange(
                INSTRUMENT_PAIR_ID, TimeframeCode.M1, from,
                from.plus(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS))))
                .willReturn(firstChunk);
        given(marketHistoryPort.loadCandlesInRange(
                INSTRUMENT_PAIR_ID,
                TimeframeCode.M1,
                from.plus(Duration.ofDays(BacktestConstants.M1_RANGE_CHUNK_DAYS)),
                to
        )).willReturn(secondChunk);
        List<Integer> progressPercents = new ArrayList<>();
        List<String> progressStages = new ArrayList<>();

        runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY,
                (percent, stage) -> {
                    progressPercents.add(percent);
                    progressStages.add(stage);
                });

        assertThat(progressPercents).isSorted();
        assertThat(progressPercents.getFirst()).isZero();
        assertThat(progressPercents).contains(BacktestConstants.FETCH_PROGRESS_MAX_PERCENT,
                BacktestConstants.REPLAY_PROGRESS_MAX_PERCENT);
        assertThat(progressPercents.getLast()).isEqualTo(BacktestConstants.REPLAY_PROGRESS_MAX_PERCENT);
        assertThat(progressStages.getFirst()).isEqualTo(BacktestConstants.PROGRESS_STAGE_STARTING);
        assertThat(progressStages).contains(BacktestConstants.PROGRESS_STAGE_LOADING_MARKET_DATA,
                BacktestConstants.PROGRESS_STAGE_SIMULATING_TRADES);
    }

    @Test
    void triggersTrailingStopOnIntraMinuteWickInMinuteStreamMode() {
        Instant from = Instant.parse("2026-01-01T01:00:00Z");
        List<CandleEvent> m15Warmup = buildCandles(
                TimeframeCode.M15,
                Instant.parse("2025-12-31T23:30:00Z"),
                new double[]{100, 99, 98, 97, 96, 95}
        );
        List<CandleEvent> m15Replay = buildCandles(
                TimeframeCode.M15,
                from,
                new double[]{96, 104, 112, 120}
        );
        Instant to = from.plus(Duration.ofMinutes(60));

        List<CandleEvent> m1Replay = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            Instant openTime = from.plus(Duration.ofMinutes(i));
            Instant closeTime = openTime.plus(Duration.ofMinutes(1));
            BigDecimal open = BigDecimal.valueOf(i < 15 ? 96 : i < 30 ? 104 : i < 45 ? 112 : 120);
            BigDecimal close = open;
            BigDecimal high = open.add(BigDecimal.ONE);
            BigDecimal low = open.subtract(BigDecimal.ONE);
            if (i == 50) {
                open = BigDecimal.valueOf(120);
                high = BigDecimal.valueOf(122);
                low = BigDecimal.valueOf(60);
                close = BigDecimal.valueOf(121);
            }
            m1Replay.add(new CandleEvent(
                    INSTRUMENT_PAIR_ID,
                    SYMBOL,
                    TimeframeCode.M1,
                    openTime,
                    closeTime,
                    open,
                    high,
                    low,
                    close,
                    BigDecimal.TEN,
                    true
            ));
        }

        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.M15,
                ExitMode.TRAILING_STOP,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(
                        smaCrossIndicator(2, 4),
                        new StrategyIndicatorConfig(
                                IndicatorCode.SAR,
                                "Parabolic SAR",
                                IndicatorRole.TRAILING_STOP,
                                2,
                                Map.of(
                                        IndicatorParamKeys.ACCELERATION_START, 0.02,
                                        IndicatorParamKeys.ACCELERATION_INCREMENT, 0.02,
                                        IndicatorParamKeys.MAX_ACCELERATION, 0.2
                                )
                        )
                ),
                null
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.M1_STREAM
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M15), any(Instant.class), eq(from)
        )).willReturn(m15Warmup);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M15), eq(from), eq(to)
        )).willReturn(m15Replay);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID),
                eq(TimeframeCode.M1), eq(from), eq(to)
        )).willReturn(m1Replay);

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        assertThat(report.totalTrades()).isGreaterThan(0);
        assertThat(report.trades())
                .anySatisfy(trade -> {
                    assertThat(trade.exitReason()).isEqualTo(BacktestExitReason.TRAILING_STOP.name());
                    assertThat(trade.closedAt()).isBetween(
                            from.plus(Duration.ofMinutes(50)),
                            from.plus(Duration.ofMinutes(51)).minusSeconds(1)
                    );
                });
    }

    @Test
    void stepLadderShiftsTimeframeOnObserverCandleCloseOutsideTradingTimeframes() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        List<CandleEvent> m15Candles = flatCandles(TimeframeCode.M15, from, repeated(100, 32));
        List<CandleEvent> observerWarmup = buildCandles(
                TimeframeCode.H4, Instant.parse("2025-12-31T12:00:00Z"), new double[]{120, 120});
        List<CandleEvent> observerCandles = flatCandles(TimeframeCode.H4, from, new double[]{120});
        Instant to = m15Candles.get(m15Candles.size() - 1).closeTime();

        OrchestratorRuntimeConfig orchestrator = new OrchestratorRuntimeConfig(
                true,
                OrchestratorMode.STEP_LADDER,
                TimeframeCode.H4,
                List.of(TimeframeCode.M15, TimeframeCode.H1),
                List.of(smaCondition(ComparisonOperator.GT, new BigDecimal("100"), OrchestratorActionType.STEP_UP))
        );
        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.M15,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(20, 40)),
                orchestrator
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.OHLC_4_TICKS
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.M15), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.M15), eq(from), eq(to)
        )).willReturn(m15Candles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H4), any(Instant.class), eq(from)
        )).willReturn(observerWarmup);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H4), eq(from), eq(to)
        )).willReturn(observerCandles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H1), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H1), eq(from), eq(to)
        )).willReturn(List.of());

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        assertThat(report.orchestratorSwitches())
                .singleElement()
                .satisfies(sw -> {
                    assertThat(sw.fromTimeframe()).isEqualTo(TimeframeCode.M15);
                    assertThat(sw.toTimeframe()).isEqualTo(TimeframeCode.H1);
                    assertThat(sw.switchedAt()).isEqualTo(from.plus(Duration.ofHours(4)));
                });
    }

    @Test
    void fallbackModeReturnsToBaseTimeframeWhileStickyModeStays() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        double[] h1Closes = {90, 120, 120, 90, 90, 90, 90, 90};
        List<CandleEvent> h1Candles = flatCandles(TimeframeCode.H1, from, h1Closes);
        List<CandleEvent> m15Candles = flatCandles(TimeframeCode.M15, from, minuteCloses(h1Closes));
        Instant to = m15Candles.get(m15Candles.size() - 1).closeTime();

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.M15), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.M15), eq(from), eq(to)
        )).willReturn(m15Candles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H1), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H1), eq(from), eq(to)
        )).willReturn(h1Candles);

        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.05"), new BigDecimal("0.02"), BacktestTickMode.OHLC_4_TICKS
        );
        BacktestReport fallback = runner.run(
                request, activationOrchestratedConfig(OrchestratorMode.PRIORITY_FALLBACK), BrokerCode.BYBIT, MARKET_CATEGORY);
        BacktestReport sticky = runner.run(
                request, activationOrchestratedConfig(OrchestratorMode.PRIORITY_STICKY), BrokerCode.BYBIT, MARKET_CATEGORY);

        assertThat(fallback.orchestratorSwitches()).hasSize(2);
        assertThat(fallback.orchestratorSwitches().get(0).toTimeframe()).isEqualTo(TimeframeCode.H1);
        assertThat(fallback.orchestratorSwitches().get(1).toTimeframe()).isEqualTo(TimeframeCode.M15);
        assertThat(fallback.orchestratorSwitches().get(1).switchedAt()).isEqualTo(from.plus(Duration.ofHours(4)));
        assertThat(sticky.orchestratorSwitches())
                .singleElement()
                .satisfies(sw -> assertThat(sw.toTimeframe()).isEqualTo(TimeframeCode.H1));
    }

    @Test
    void pauseOnObserverTimeframeBlocksNewEntriesButKeepsOpenPositionManaged() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        List<CandleEvent> warmupCandles = buildCandles(
                TimeframeCode.H1, Instant.parse("2025-12-31T20:00:00Z"), new double[]{100, 100, 100, 100});
        List<CandleEvent> candles = buildCandles(
                TimeframeCode.H1, from, new double[]{90, 80, 85, 95, 110, 120, 105, 90, 80, 85, 100, 120, 130});
        Instant to = candles.get(candles.size() - 1).closeTime();

        OrchestratorRuntimeConfig orchestrator = new OrchestratorRuntimeConfig(
                true,
                OrchestratorMode.PRIORITY_STICKY,
                TimeframeCode.H4,
                List.of(TimeframeCode.H1),
                List.of(smaCondition(ComparisonOperator.GT, BigDecimal.ZERO, OrchestratorActionType.PAUSE))
        );
        AlgotradingRuntimeConfig config = baseConfig(
                TimeframeCode.H1,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                orchestrator
        );
        BacktestRequest request = new BacktestRequest(
                ALGOTRADING_ID, from, to, new BigDecimal("10000"),
                new BigDecimal("0.1"), new BigDecimal("0.05"), BacktestTickMode.OHLC_4_TICKS
        );

        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H1), any(Instant.class), eq(from)
        )).willReturn(warmupCandles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H1), eq(from), eq(to)
        )).willReturn(candles);
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H4), any(Instant.class), eq(from)
        )).willReturn(List.of());
        given(marketHistoryPort.loadCandlesInRange(
                eq(INSTRUMENT_PAIR_ID), eq(TimeframeCode.H4), eq(from), eq(to)
        )).willReturn(List.of());

        BacktestReport report = runner.run(request, config, BrokerCode.BYBIT, MARKET_CATEGORY);

        Instant pauseStart = from.plus(Duration.ofHours(4));
        assertThat(report.trades())
                .isNotEmpty()
               .allSatisfy(trade -> {
                   assertThat(trade.openedAt()).isBefore(pauseStart);
                   assertThat(trade.closedAt()).isAfterOrEqualTo(pauseStart);
               });
        BacktestReport withoutPause = runner.run(request, baseConfig(
                TimeframeCode.H1,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(2, 4)),
                null
        ), BrokerCode.BYBIT, MARKET_CATEGORY);
        assertThat(withoutPause.trades())
                .anySatisfy(trade -> assertThat(trade.openedAt()).isAfterOrEqualTo(pauseStart));
    }

    private static OrchestratorConditionConfig smaCondition(
            ComparisonOperator operator,
            BigDecimal threshold,
            OrchestratorActionType actionType
    ) {
        return new OrchestratorConditionConfig(
                IndicatorCode.SMA_CROSS,
                Map.of(IndicatorParamKeys.FAST_PERIOD, 2, IndicatorParamKeys.SLOW_PERIOD, 2),
                IndicatorSnapshotKeys.FAST,
                operator,
                OrchestratorRightOperandType.THRESHOLD,
                threshold,
                null,
                null,
                null,
                1,
                actionType
        );
    }

    private static AlgotradingRuntimeConfig activationOrchestratedConfig(OrchestratorMode mode) {
        return baseConfig(
                TimeframeCode.M15,
                ExitMode.SIGNAL_MARKET,
                SizingMode.FIXED_VOLUME,
                BigDecimal.ONE,
                1,
                List.of(smaCrossIndicator(20, 40)),
                new OrchestratorRuntimeConfig(
                        true,
                        mode,
                        null,
                        List.of(TimeframeCode.H1, TimeframeCode.M15),
                        List.of(smaCondition(ComparisonOperator.GT, new BigDecimal("100"), OrchestratorActionType.ACTIVATE))
                )
        );
    }

    private static double[] repeated(double value, int count) {
        double[] values = new double[count];
        for (int i = 0; i < count; i++) {
            values[i] = value;
        }
        return values;
    }

    private static double[] minuteCloses(double[] hourlyCloses) {
        double[] minuteCloses = new double[hourlyCloses.length * 4];
        for (int i = 0; i < minuteCloses.length; i++) {
            minuteCloses[i] = hourlyCloses[i / 4];
        }
        return minuteCloses;
    }

    private static List<CandleEvent> flatCandles(TimeframeCode timeframe, Instant start, double[] closes) {
        Duration duration = timeframe.duration();
        List<CandleEvent> candles = new ArrayList<>();
        for (int i = 0; i < closes.length; i++) {
            Instant openTime = start.plus(duration.multipliedBy(i));
            BigDecimal close = BigDecimal.valueOf(closes[i]);
            candles.add(new CandleEvent(
                    INSTRUMENT_PAIR_ID,
                    SYMBOL,
                    timeframe,
                    openTime,
                    openTime.plus(duration),
                    close,
                    close,
                    close,
                    close,
                    BigDecimal.TEN,
                    true
            ));
        }
        return candles;
    }

    private static AlgotradingRuntimeConfig baseConfig(
            TimeframeCode timeframeCode,
            ExitMode exitMode,
            SizingMode sizingMode,
            BigDecimal orderVolume,
            int leverage,
            List<StrategyIndicatorConfig> indicators,
            OrchestratorRuntimeConfig orchestrator
    ) {
        return new AlgotradingRuntimeConfig(
                ALGOTRADING_ID,
                BROKER_CLIENT_ID,
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                timeframeCode,
                DirectionMode.LONG_ONLY,
                exitMode,
                sizingMode,
                orderVolume,
                new BigDecimal("0.01"),
                new BigDecimal("0.01"),
                new BigDecimal("0.01"),
                new BigDecimal("100"),
                new BigDecimal("10"),
                leverage,
                indicators,
                orchestrator
        );
    }

    private static StrategyIndicatorConfig smaCrossIndicator(int fast, int slow) {
        return new StrategyIndicatorConfig(
                IndicatorCode.SMA_CROSS,
                "SMA Cross",
                IndicatorRole.TRIGGER,
                1,
                Map.of(
                        IndicatorParamKeys.FAST_PERIOD, fast,
                        IndicatorParamKeys.SLOW_PERIOD, slow
                )
        );
    }

    private static List<CandleEvent> buildCandles(TimeframeCode timeframe, Instant start, double[] closes) {
        Duration duration = timeframe.duration();
        List<CandleEvent> candles = new ArrayList<>();
        for (int i = 0; i < closes.length; i++) {
            Instant openTime = start.plus(duration.multipliedBy(i));
            Instant closeTime = openTime.plus(duration);
            BigDecimal close = BigDecimal.valueOf(closes[i]);
            BigDecimal open = i == 0 ? close : BigDecimal.valueOf(closes[i - 1]);
            BigDecimal high = open.max(close).add(BigDecimal.ONE);
            BigDecimal low = open.min(close).subtract(BigDecimal.ONE);
            candles.add(new CandleEvent(
                    INSTRUMENT_PAIR_ID,
                    SYMBOL,
                    timeframe,
                    openTime,
                    closeTime,
                    open,
                    high,
                    low,
                    close,
                    BigDecimal.TEN,
                    true
            ));
        }
        return candles;
    }

    private static CandleEvent candleAt(TimeframeCode timeframe, Instant openTime) {
        return new CandleEvent(
                INSTRUMENT_PAIR_ID,
                SYMBOL,
                timeframe,
                openTime,
                openTime.plus(timeframe.duration()),
                BigDecimal.ONE,
                BigDecimal.TEN,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.TEN,
                true
        );
    }
}
