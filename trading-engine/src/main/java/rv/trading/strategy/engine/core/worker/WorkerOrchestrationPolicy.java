package rv.trading.strategy.engine.core.worker;

import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.engine.core.signal.OrchestratorConditionEvaluator;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class WorkerOrchestrationPolicy {

    private final OrchestratorRuntimeConfig orchestrator;
    private final TimeframeCode baseTimeframe;
    private final OrchestratorConditionEvaluator evaluator;
    private final List<OrchestratorConditionConfig> activationConditions;
    private final List<OrchestratorConditionConfig> stepUpConditions;
    private final List<OrchestratorConditionConfig> stepDownConditions;
    private final List<OrchestratorConditionConfig> pauseConditions;
    private final List<TimeframeCode> ladder;
    private Instant lastStepBarOpenTime;

    WorkerOrchestrationPolicy(OrchestratorRuntimeConfig orchestrator,
                              TimeframeCode baseTimeframe,
                              OrchestratorConditionEvaluator evaluator) {
        this.orchestrator = orchestrator != null && orchestrator.enabled() ? orchestrator : null;
        this.baseTimeframe = baseTimeframe;
        this.evaluator = evaluator;
        this.activationConditions = conditionsOf(this.orchestrator, OrchestratorActionType.ACTIVATE);
        this.stepUpConditions = conditionsOf(this.orchestrator, OrchestratorActionType.STEP_UP);
        this.stepDownConditions = conditionsOf(this.orchestrator, OrchestratorActionType.STEP_DOWN);
        this.pauseConditions = conditionsOf(this.orchestrator, OrchestratorActionType.PAUSE);
        this.ladder = this.orchestrator == null
                ? List.of()
                : this.orchestrator.timeframes().stream()
                .distinct()
                .sorted(Comparator.comparing(TimeframeCode::duration))
                .toList();
    }

    Set<TimeframeCode> monitoredTimeframes() {
        if (orchestrator == null) {
            return Set.of();
        }
        Set<TimeframeCode> monitored = new LinkedHashSet<>(orchestrator.timeframes());
        if (observerTimeframe() != null) {
            monitored.add(observerTimeframe());
        }
        return monitored;
    }

    TimeframeCode observerTimeframe() {
        return orchestrator == null ? null : orchestrator.observerTimeframe();
    }

    boolean isStepTimeframe(TimeframeCode timeframeCode) {
        return orchestrator != null
                && orchestrator.mode() == OrchestratorMode.STEP_LADDER
                && timeframeCode != null
                && timeframeCode == observerTimeframe();
    }

    Optional<TimeframeCode> resolveActivation(Map<TimeframeCode, BarSeriesBuffer> buffers) {
        if (orchestrator == null || orchestrator.mode() == OrchestratorMode.STEP_LADDER) {
            return Optional.empty();
        }
        if (activationConditions.isEmpty()) {
            return Optional.empty();
        }
        for (TimeframeCode candidate : orchestrator.timeframes()) {
            BarSeriesBuffer candidateBuffer = buffers.get(candidate);
            if (candidateBuffer != null && matchesAny(candidateBuffer.series(), activationConditions)) {
                return Optional.of(candidate);
            }
        }
        return fallbackTimeframe();
    }

    Optional<TimeframeCode> resolveStep(TimeframeCode activeTimeframe, BarSeries observerSeries, Instant barOpenTime) {
        if (barOpenTime == null || (lastStepBarOpenTime != null && !barOpenTime.isAfter(lastStepBarOpenTime))) {
            return Optional.empty();
        }
        lastStepBarOpenTime = barOpenTime;
        boolean stepUp = matchesAny(observerSeries, stepUpConditions);
        boolean stepDown = matchesAny(observerSeries, stepDownConditions);
        if (stepUp == stepDown) {
            return Optional.empty();
        }
        int index = ladder.indexOf(activeTimeframe);
        if (index < 0) {
            return Optional.empty();
        }
        int targetIndex = stepUp ? index + 1 : index - 1;
        if (targetIndex < 0 || targetIndex >= ladder.size()) {
            return Optional.empty();
        }
        return Optional.of(ladder.get(targetIndex));
    }

    boolean isEntryPaused(Map<TimeframeCode, BarSeriesBuffer> buffers, TimeframeCode activeTimeframe) {
        if (orchestrator == null || pauseConditions.isEmpty()) {
            return false;
        }
        TimeframeCode pauseTimeframe = observerTimeframe() != null ? observerTimeframe() : activeTimeframe;
        BarSeriesBuffer pauseBuffer = buffers.get(pauseTimeframe);
        return pauseBuffer != null && matchesAny(pauseBuffer.series(), pauseConditions);
    }

    private boolean matchesAny(BarSeries series, List<OrchestratorConditionConfig> conditions) {
        return !conditions.isEmpty() && evaluator.matches(series, conditions);
    }

    private Optional<TimeframeCode> fallbackTimeframe() {
        if (orchestrator.mode() != OrchestratorMode.PRIORITY_FALLBACK) {
            return Optional.empty();
        }
        return Optional.of(ladder.isEmpty() ? baseTimeframe : ladder.getFirst());
    }

    private static List<OrchestratorConditionConfig> conditionsOf(OrchestratorRuntimeConfig config,
                                                                  OrchestratorActionType actionType) {
        if (config == null) {
            return List.of();
        }
        return config.conditions().stream()
                .filter(condition -> condition.actionType() == actionType)
                .toList();
    }
}
