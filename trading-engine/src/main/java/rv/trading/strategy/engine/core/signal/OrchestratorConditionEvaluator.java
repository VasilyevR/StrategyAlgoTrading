package rv.trading.strategy.engine.core.signal;

import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluation;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluator;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class OrchestratorConditionEvaluator {

    private final IndicatorRegistry indicatorRegistry;

    public OrchestratorConditionEvaluator(IndicatorRegistry indicatorRegistry) {
        this.indicatorRegistry = indicatorRegistry;
    }

    public boolean matches(BarSeries series, List<OrchestratorConditionConfig> conditions) {
        if (series == null || series.isEmpty() || conditions == null || conditions.isEmpty()) {
            return false;
        }
        Map<Integer, List<OrchestratorConditionConfig>> groups = new LinkedHashMap<>();
        for (OrchestratorConditionConfig condition : conditions) {
            groups.computeIfAbsent(condition.conditionGroup(), ignored -> new ArrayList<>()).add(condition);
        }
        for (List<OrchestratorConditionConfig> group : groups.values()) {
            if (matchesGroup(series, group)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesGroup(BarSeries series, List<OrchestratorConditionConfig> group) {
        for (OrchestratorConditionConfig condition : group) {
            if (!matchesCondition(series, condition)) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesCondition(BarSeries series, OrchestratorConditionConfig condition) {
        Optional<BigDecimal> leftValue = evaluateMetric(
                series, condition.leftIndicatorCode(), condition.leftParams(), condition.leftMetricKey());
        if (leftValue.isEmpty()) {
            return false;
        }

        Optional<BigDecimal> rightValue = resolveRightValue(series, condition);
        if (rightValue.isEmpty()) {
            return false;
        }

        return compare(leftValue.get(), rightValue.get(), condition.operator());
    }

    private Optional<BigDecimal> resolveRightValue(BarSeries series, OrchestratorConditionConfig condition) {
        if (condition.rightOperandType() == OrchestratorRightOperandType.THRESHOLD) {
            return Optional.ofNullable(condition.rightThreshold());
        }
        return evaluateMetric(
                series, condition.rightIndicatorCode(), condition.rightParams(), condition.rightMetricKey());
    }

    private Optional<BigDecimal> evaluateMetric(BarSeries series,
                                                IndicatorCode indicatorCode,
                                                Map<String, Object> params,
                                                String metricKey) {
        if (indicatorCode == null || metricKey == null || metricKey.isBlank()) {
            return Optional.empty();
        }
        IndicatorEvaluator evaluator = indicatorRegistry.getEvaluator(indicatorCode.name());
        Map<String, Object> safeParams = params == null ? Map.of() : params;
        IndicatorEvaluation evaluation = evaluator.evaluate(series, IndicatorRole.FILTER, safeParams);
        if (evaluation == null || evaluation.snapshot() == null) {
            return Optional.empty();
        }
        return toBigDecimal(evaluation.snapshot().get(metricKey));
    }

    private static Optional<BigDecimal> toBigDecimal(Object raw) {
        if (raw == null) {
            return Optional.empty();
        }
        if (raw instanceof BigDecimal decimal) {
            return Optional.of(decimal);
        }
        if (raw instanceof Number number) {
            double value = number.doubleValue();
            if (!Double.isFinite(value)) {
                return Optional.empty();
            }
            return Optional.of(BigDecimal.valueOf(value));
        }
        return Optional.empty();
    }

    private static boolean compare(BigDecimal left, BigDecimal right, ComparisonOperator operator) {
        int cmp = left.compareTo(right);
        return switch (operator) {
            case LT -> cmp < 0;
            case LTE -> cmp <= 0;
            case GT -> cmp > 0;
            case GTE -> cmp >= 0;
            case EQ -> cmp == 0;
        };
    }
}
