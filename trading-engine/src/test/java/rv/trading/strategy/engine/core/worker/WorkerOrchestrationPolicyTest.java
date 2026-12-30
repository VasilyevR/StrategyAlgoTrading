package rv.trading.strategy.engine.core.worker;

import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WorkerOrchestrationPolicyTest {

    private static final Instant FIRST_BAR_OPEN = Instant.parse("2025-01-01T10:00:00Z");
    private static final Instant SECOND_BAR_OPEN = Instant.parse("2025-01-01T10:05:00Z");
    private static final Instant THIRD_BAR_OPEN = Instant.parse("2025-01-01T10:10:00Z");

    private final OrchestratorConditionEvaluator evaluator = mock(OrchestratorConditionEvaluator.class);
    private final OrchestratorConditionConfig activation = condition(OrchestratorActionType.ACTIVATE);
    private final OrchestratorConditionConfig stepUp = condition(OrchestratorActionType.STEP_UP);
    private final OrchestratorConditionConfig stepDown = condition(OrchestratorActionType.STEP_DOWN);
    private final OrchestratorConditionConfig pause = condition(OrchestratorActionType.PAUSE);

    @Test
    void fallbackModeReturnsBaseTimeframeWhenNoActivationMatches() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_FALLBACK, null, List.of(TimeframeCode.H1, TimeframeCode.M15), activation),
                TimeframeCode.M15,
                evaluator);
        when(evaluator.matches(any(), eq(List.of(activation)))).thenReturn(false);

        assertThat(policy.resolveActivation(buffers(TimeframeCode.H1, TimeframeCode.M15)))
                .contains(TimeframeCode.M15);
    }

    @Test
    void stickyModeKeepsActiveTimeframeWhenNoActivationMatches() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_STICKY, null, List.of(TimeframeCode.H1, TimeframeCode.M15), activation),
                TimeframeCode.M15,
                evaluator);
        when(evaluator.matches(any(), eq(List.of(activation)))).thenReturn(false);

        assertThat(policy.resolveActivation(buffers(TimeframeCode.H1, TimeframeCode.M15))).isEmpty();
    }

    @Test
    void stickyModeSelectsHighestMatchingTimeframe() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_STICKY, null, List.of(TimeframeCode.H1, TimeframeCode.M15), activation),
                TimeframeCode.M15,
                evaluator);
        Map<TimeframeCode, BarSeriesBuffer> buffers = buffers(TimeframeCode.H1, TimeframeCode.M15);
        when(evaluator.matches(same(buffers.get(TimeframeCode.H1).series()), eq(List.of(activation))))
                .thenReturn(false);
        when(evaluator.matches(same(buffers.get(TimeframeCode.M15).series()), eq(List.of(activation))))
                .thenReturn(true);

        assertThat(policy.resolveActivation(buffers)).contains(TimeframeCode.M15);
    }

    @Test
    void stepLadderMovesOneTimeframeUpPerObserverBarOnlyOnce() {
        WorkerOrchestrationPolicy policy = steppingPolicy();
        BarSeries observerSeries = buffers(TimeframeCode.M5).get(TimeframeCode.M5).series();
        when(evaluator.matches(same(observerSeries), eq(List.of(stepUp)))).thenReturn(true);
        when(evaluator.matches(same(observerSeries), eq(List.of(stepDown)))).thenReturn(false);

        assertThat(policy.resolveStep(TimeframeCode.M15, observerSeries, FIRST_BAR_OPEN))
                .contains(TimeframeCode.H1);
        assertThat(policy.resolveStep(TimeframeCode.H1, observerSeries, FIRST_BAR_OPEN)).isEmpty();
    }

    @Test
    void stepLadderIgnoresConflictingStepsAndLadderBoundaries() {
        WorkerOrchestrationPolicy policy = steppingPolicy();
        BarSeries observerSeries = buffers(TimeframeCode.M5).get(TimeframeCode.M5).series();
        when(evaluator.matches(same(observerSeries), eq(List.of(stepUp)))).thenReturn(true);
        when(evaluator.matches(same(observerSeries), eq(List.of(stepDown)))).thenReturn(true);
        assertThat(policy.resolveStep(TimeframeCode.M15, observerSeries, FIRST_BAR_OPEN)).isEmpty();

        when(evaluator.matches(same(observerSeries), eq(List.of(stepDown)))).thenReturn(false);
        assertThat(policy.resolveStep(TimeframeCode.D1, observerSeries, SECOND_BAR_OPEN)).isEmpty();

        when(evaluator.matches(same(observerSeries), eq(List.of(stepUp)))).thenReturn(false);
        when(evaluator.matches(same(observerSeries), eq(List.of(stepDown)))).thenReturn(true);
        assertThat(policy.resolveStep(TimeframeCode.M15, observerSeries, THIRD_BAR_OPEN)).isEmpty();
    }

    @Test
    void pauseIsEvaluatedOnObserverTimeframeWhenConfigured() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_STICKY, TimeframeCode.M5, List.of(TimeframeCode.H1, TimeframeCode.M15), pause),
                TimeframeCode.M15,
                evaluator);
        Map<TimeframeCode, BarSeriesBuffer> buffers = buffers(TimeframeCode.M5, TimeframeCode.M15);
        when(evaluator.matches(same(buffers.get(TimeframeCode.M5).series()), eq(List.of(pause)))).thenReturn(true);
        when(evaluator.matches(same(buffers.get(TimeframeCode.M15).series()), eq(List.of(pause)))).thenReturn(false);

        assertThat(policy.isEntryPaused(buffers, TimeframeCode.M15)).isTrue();
    }

    @Test
    void pauseIsEvaluatedOnActiveTimeframeWhenObserverIsNotConfigured() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_STICKY, null, List.of(TimeframeCode.M15), pause),
                TimeframeCode.M15,
                evaluator);
        Map<TimeframeCode, BarSeriesBuffer> buffers = buffers(TimeframeCode.M15);
        when(evaluator.matches(same(buffers.get(TimeframeCode.M15).series()), eq(List.of(pause)))).thenReturn(true);

        assertThat(policy.isEntryPaused(buffers, TimeframeCode.M15)).isTrue();
    }

    @Test
    void pauseIsNotEvaluatedWithoutPauseConditions() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_STICKY, null, List.of(TimeframeCode.H1, TimeframeCode.M15), activation),
                TimeframeCode.M15,
                evaluator);

        assertThat(policy.isEntryPaused(buffers(TimeframeCode.H1, TimeframeCode.M15), TimeframeCode.M15)).isFalse();
        verifyNoInteractions(evaluator);
    }

    @Test
    void stepLadderIgnoresObserverBarsNotAfterLastStepBar() {
        WorkerOrchestrationPolicy policy = steppingPolicy();
        BarSeries observerSeries = buffers(TimeframeCode.M5).get(TimeframeCode.M5).series();
        when(evaluator.matches(same(observerSeries), eq(List.of(stepUp)))).thenReturn(true);
        when(evaluator.matches(same(observerSeries), eq(List.of(stepDown)))).thenReturn(false);

        assertThat(policy.resolveStep(TimeframeCode.M15, observerSeries, SECOND_BAR_OPEN))
                .contains(TimeframeCode.H1);
        assertThat(policy.resolveStep(TimeframeCode.H1, observerSeries, FIRST_BAR_OPEN)).isEmpty();
    }

    @Test
    void fallbackModeReturnsLowestLadderTimeframeEvenAfterRestartOnHigherTimeframe() {
        WorkerOrchestrationPolicy policy = new WorkerOrchestrationPolicy(
                config(OrchestratorMode.PRIORITY_FALLBACK, null, List.of(TimeframeCode.H1, TimeframeCode.M15), activation),
                TimeframeCode.H1,
                evaluator);
        when(evaluator.matches(any(), eq(List.of(activation)))).thenReturn(false);

        assertThat(policy.resolveActivation(buffers(TimeframeCode.H1, TimeframeCode.M15)))
                .contains(TimeframeCode.M15);
    }

    private WorkerOrchestrationPolicy steppingPolicy() {
        return new WorkerOrchestrationPolicy(
                config(OrchestratorMode.STEP_LADDER, TimeframeCode.M5,
                        List.of(TimeframeCode.D1, TimeframeCode.H1, TimeframeCode.M15), stepUp, stepDown),
                TimeframeCode.M15,
                evaluator);
    }

    private static OrchestratorConditionConfig condition(OrchestratorActionType actionType) {
        return new OrchestratorConditionConfig(
                IndicatorCode.MACD, Map.of(), "macd", ComparisonOperator.LT,
                OrchestratorRightOperandType.THRESHOLD, BigDecimal.ZERO, null, Map.of(), null, 1, actionType);
    }

    private static OrchestratorRuntimeConfig config(OrchestratorMode mode,
                                                    TimeframeCode observer,
                                                    List<TimeframeCode> timeframes,
                                                    OrchestratorConditionConfig... conditions) {
        return new OrchestratorRuntimeConfig(true, mode, observer, timeframes, List.of(conditions));
    }

    private static Map<TimeframeCode, BarSeriesBuffer> buffers(TimeframeCode... timeframes) {
        Map<TimeframeCode, BarSeriesBuffer> buffers = new EnumMap<>(TimeframeCode.class);
        for (TimeframeCode timeframe : timeframes) {
            buffers.put(timeframe, new BarSeriesBuffer());
        }
        return buffers;
    }
}
