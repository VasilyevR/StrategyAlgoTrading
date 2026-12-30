package rv.trading.strategy.contracts.indicator;

import rv.trading.strategy.contracts.enums.IndicatorCode;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class IndicatorMetricCatalog {

    private static final Map<IndicatorCode, List<String>> METRICS_BY_INDICATOR = buildCatalog();

    private IndicatorMetricCatalog() {
    }

    public static List<String> metricsFor(IndicatorCode indicatorCode) {
        if (indicatorCode == null) {
            return List.of();
        }
        return METRICS_BY_INDICATOR.getOrDefault(indicatorCode, List.of());
    }

    public static boolean isValidMetric(IndicatorCode indicatorCode, String metricKey) {
        if (indicatorCode == null || metricKey == null || metricKey.isBlank()) {
            return false;
        }
        return metricsFor(indicatorCode).contains(metricKey);
    }

    public static Map<IndicatorCode, List<String>> all() {
        return METRICS_BY_INDICATOR;
    }

    private static Map<IndicatorCode, List<String>> buildCatalog() {
        EnumMap<IndicatorCode, List<String>> catalog = new EnumMap<>(IndicatorCode.class);
        catalog.put(IndicatorCode.SMA_CROSS, List.of("fast", "slow"));
        catalog.put(IndicatorCode.MACD, List.of("macd", "signal", "histogram"));
        catalog.put(IndicatorCode.CMF, List.of("cmf"));
        catalog.put(IndicatorCode.SAR, List.of("sar", "close"));
        catalog.put(IndicatorCode.AO, List.of("ao"));
        catalog.put(IndicatorCode.ULTOSC, List.of("ultosc"));
        catalog.put(IndicatorCode.CCI, List.of("cci"));
        catalog.put(IndicatorCode.ROC, List.of("roc"));
        catalog.put(IndicatorCode.KAMA, List.of("kama", "close"));
        catalog.put(IndicatorCode.STOCH, List.of("k", "d"));
        catalog.put(IndicatorCode.STOCH_RVI, List.of("stochRvi"));
        catalog.put(IndicatorCode.ADX, List.of("adx"));
        catalog.put(IndicatorCode.CHOP, List.of("chop"));
        return Map.copyOf(catalog);
    }
}
