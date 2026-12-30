package rv.trading.strategy.engine.core.indicator.evaluator;

import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.adx.ADXIndicator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluation;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluator;
import rv.trading.strategy.engine.core.indicator.IndicatorParamKeys;
import rv.trading.strategy.engine.core.indicator.IndicatorParams;
import rv.trading.strategy.engine.core.indicator.IndicatorSnapshotKeys;
import rv.trading.strategy.engine.core.indicator.IndicatorSupport;
import rv.trading.strategy.engine.core.indicator.TrendIndicatorDefaultParameter;

import java.util.Map;

@Component
public final class AdxIndicatorEvaluator implements IndicatorEvaluator {

    @Override
    public String code() {
        return IndicatorCode.ADX.name();
    }

    @Override
    public void validateParams(Map<String, Object> params) {
        lookbackPeriod(params);
        trendThreshold(params);
    }

    @Override
    public IndicatorEvaluation evaluateIndicator(BarSeries series, IndicatorRole role, Map<String, Object> params) {
        if (role == IndicatorRole.TRAILING_STOP) {
            return IndicatorSupport.empty(Map.of());
        }
        int period = lookbackPeriod(params);
        double trendThreshold = trendThreshold(params);
        ADXIndicator adx = new ADXIndicator(series, period);
        if (!IndicatorSupport.hasBars(series, adx.getCountOfUnstableBars() + 1)) {
            return IndicatorSupport.empty(Map.of());
        }
        double current = IndicatorSupport.value(adx.getValue(series.getEndIndex()));
        if (!IndicatorSupport.finite(current)) {
            return IndicatorSupport.empty(Map.of());
        }
        // ADX has no direction, so as a FILTER it gates both directions at once; as a TRIGGER it emits nothing.
        boolean trendGatePassed = role == IndicatorRole.FILTER && current >= trendThreshold;
        return IndicatorSupport.evaluation(trendGatePassed, trendGatePassed,
                Map.of(IndicatorSnapshotKeys.ADX, current));
    }

    private static int lookbackPeriod(Map<String, Object> params) {
        return IndicatorParams.positiveInt(IndicatorCode.ADX, params, IndicatorParamKeys.PERIOD,
                TrendIndicatorDefaultParameter.ADX_PERIOD.intValue());
    }

    private static double trendThreshold(Map<String, Object> params) {
        return IndicatorParams.percentageValue(IndicatorCode.ADX, params, IndicatorParamKeys.TREND_THRESHOLD,
                TrendIndicatorDefaultParameter.ADX_TREND_THRESHOLD.doubleValue());
    }
}
