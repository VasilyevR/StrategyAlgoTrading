package rv.trading.strategy.engine.core.signal;

import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluation;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluator;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;
import rv.trading.strategy.engine.core.indicator.IndicatorSnapshotKeys;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OrchestratorConditionEvaluatorTest {

    @Test
    void evaluatesMultipleThresholdConditionsAsLogicalAnd() {
        IndicatorRegistry registry = new IndicatorRegistry(List.of(
                stub(IndicatorCode.MACD, Map.of(
                        IndicatorSnapshotKeys.MACD, -1.5,
                        IndicatorSnapshotKeys.HISTOGRAM, 0.25
                )),
                stub(IndicatorCode.AO, Map.of(IndicatorSnapshotKeys.AO, -0.4))
        ));
        OrchestratorConditionEvaluator evaluator = new OrchestratorConditionEvaluator(registry);
        BarSeries series = oneBarSeries();

        List<OrchestratorConditionConfig> conditions = List.of(
                thresholdCondition(IndicatorCode.MACD, IndicatorSnapshotKeys.MACD,
                        ComparisonOperator.LT, BigDecimal.ZERO),
                thresholdCondition(IndicatorCode.MACD, IndicatorSnapshotKeys.HISTOGRAM,
                        ComparisonOperator.GT, BigDecimal.ZERO),
                thresholdCondition(IndicatorCode.AO, IndicatorSnapshotKeys.AO,
                        ComparisonOperator.LT, BigDecimal.ZERO)
        );

        assertThat(evaluator.matchesAll(series, conditions)).isTrue();

        List<OrchestratorConditionConfig> failing = List.of(
                thresholdCondition(IndicatorCode.MACD, IndicatorSnapshotKeys.MACD,
                        ComparisonOperator.LT, BigDecimal.ZERO),
                thresholdCondition(IndicatorCode.MACD, IndicatorSnapshotKeys.HISTOGRAM,
                        ComparisonOperator.GT, new BigDecimal("0.5"))
        );

        assertThat(evaluator.matchesAll(series, failing)).isFalse();
    }

    @Test
    void evaluatesCrossIndicatorMetricComparisons() {
        IndicatorRegistry registry = new IndicatorRegistry(List.of(
                stub(IndicatorCode.SMA_CROSS, Map.of(
                        IndicatorSnapshotKeys.FAST, 105.0,
                        IndicatorSnapshotKeys.SLOW, 100.0
                )),
                stub(IndicatorCode.KAMA, Map.of(IndicatorSnapshotKeys.KAMA, 102.0)),
                stub(IndicatorCode.SAR, Map.of(IndicatorSnapshotKeys.SAR, 99.5))
        ));
        OrchestratorConditionEvaluator evaluator = new OrchestratorConditionEvaluator(registry);
        BarSeries series = oneBarSeries();

        List<OrchestratorConditionConfig> conditions = List.of(
                metricCondition(IndicatorCode.SMA_CROSS, IndicatorSnapshotKeys.FAST,
                        ComparisonOperator.GT, IndicatorCode.SMA_CROSS, IndicatorSnapshotKeys.SLOW),
                metricCondition(IndicatorCode.KAMA, IndicatorSnapshotKeys.KAMA,
                        ComparisonOperator.GT, IndicatorCode.SAR, IndicatorSnapshotKeys.SAR)
        );

        assertThat(evaluator.matchesAll(series, conditions)).isTrue();
    }

    @Test
    void returnsFalseWhenSeriesIsEmptyOrSnapshotMissingMetric() {
        IndicatorRegistry registry = new IndicatorRegistry(List.of(
                stub(IndicatorCode.MACD, Map.of())
        ));
        OrchestratorConditionEvaluator evaluator = new OrchestratorConditionEvaluator(registry);
        List<OrchestratorConditionConfig> conditions = List.of(
                thresholdCondition(IndicatorCode.MACD, IndicatorSnapshotKeys.MACD,
                        ComparisonOperator.LT, BigDecimal.ZERO)
        );

        assertThat(evaluator.matchesAll(new BaseBarSeriesBuilder().withName("empty").build(), conditions)).isFalse();
        assertThat(evaluator.matchesAll(oneBarSeries(), conditions)).isFalse();
    }

    private static BarSeries oneBarSeries() {
        BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        series.addBar(series.barBuilder()
                .timePeriod(Duration.ofMinutes(1))
                .endTime(now.plusSeconds(60))
                .openPrice(100)
                .highPrice(105)
                .lowPrice(95)
                .closePrice(102)
                .volume(10)
                .build());
        return series;
    }

    private static OrchestratorConditionConfig thresholdCondition(IndicatorCode left, String leftMetric,
                                                                  ComparisonOperator op, BigDecimal threshold) {
        return new OrchestratorConditionConfig(
                left, Map.of(), leftMetric, op,
                OrchestratorRightOperandType.THRESHOLD, threshold,
                null, Map.of(), null
        );
    }

    private static OrchestratorConditionConfig metricCondition(IndicatorCode left, String leftMetric,
                                                               ComparisonOperator op,
                                                               IndicatorCode right, String rightMetric) {
        return new OrchestratorConditionConfig(
                left, Map.of(), leftMetric, op,
                OrchestratorRightOperandType.INDICATOR_METRIC, null,
                right, Map.of(), rightMetric
        );
    }

    private static IndicatorEvaluator stub(IndicatorCode code, Map<String, Object> snapshot) {
        return new IndicatorEvaluator() {
            @Override
            public String code() {
                return code.name();
            }

            @Override
            public void validateParams(Map<String, Object> params) {
            }

            @Override
            public IndicatorEvaluation evaluateIndicator(BarSeries series,
                                                         rv.trading.strategy.contracts.enums.IndicatorRole role,
                                                         Map<String, Object> params) {
                return new IndicatorEvaluation(new BitSet(), snapshot);
            }
        };
    }
}
