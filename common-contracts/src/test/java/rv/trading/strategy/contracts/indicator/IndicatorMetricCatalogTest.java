package rv.trading.strategy.contracts.indicator;

import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.enums.IndicatorCode;

import static org.assertj.core.api.Assertions.assertThat;

class IndicatorMetricCatalogTest {

    @Test
    void everyIndicatorCodeHasNonEmptyMetricKeys() {
        for (IndicatorCode code : IndicatorCode.values()) {
            assertThat(IndicatorMetricCatalog.metricsFor(code))
                    .as("Metrics for %s", code)
                    .isNotEmpty();
        }
    }

    @Test
    void validatesKnownAndUnknownMetrics() {
        assertThat(IndicatorMetricCatalog.isValidMetric(IndicatorCode.MACD, "macd")).isTrue();
        assertThat(IndicatorMetricCatalog.isValidMetric(IndicatorCode.MACD, "histogram")).isTrue();
        assertThat(IndicatorMetricCatalog.isValidMetric(IndicatorCode.ADX, "adx")).isTrue();
        assertThat(IndicatorMetricCatalog.isValidMetric(IndicatorCode.CHOP, "chop")).isTrue();
        assertThat(IndicatorMetricCatalog.isValidMetric(IndicatorCode.MACD, "unknown")).isFalse();
        assertThat(IndicatorMetricCatalog.isValidMetric(null, "macd")).isFalse();
        assertThat(IndicatorMetricCatalog.isValidMetric(IndicatorCode.MACD, " ")).isFalse();
    }
}
