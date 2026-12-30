package rv.trading.strategy.engine.core.indicator.evaluator;

import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.ChopIndicator;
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
public final class ChopIndicatorEvaluator implements IndicatorEvaluator {

    @Override
    public String code() {
        return IndicatorCode.CHOP.name();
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
        ChopIndicator chop = new ChopIndicator(series, period);
        if (!IndicatorSupport.hasBars(series, chop.getCountOfUnstableBars() + 1)) {
            return IndicatorSupport.empty(Map.of());
        }
        double current = IndicatorSupport.value(chop.getValue(series.getEndIndex()));
        if (!IndicatorSupport.finite(current)) {
            return IndicatorSupport.empty(Map.of());
        }
        // CHOP has no direction, so as a FILTER it gates both directions at once; as a TRIGGER it emits nothing.
        boolean trendGatePassed = role == IndicatorRole.FILTER && current <= trendThreshold;
        return IndicatorSupport.evaluation(trendGatePassed, trendGatePassed,
                Map.of(IndicatorSnapshotKeys.CHOP, current));
    }

    private static int lookbackPeriod(Map<String, Object> params) {
        int period = IndicatorParams.positiveInt(IndicatorCode.CHOP, params, IndicatorParamKeys.PERIOD,
                TrendIndicatorDefaultParameter.CHOP_PERIOD.intValue());
        IndicatorParams.require(IndicatorCode.CHOP, period >= 2,
                IndicatorParamKeys.PERIOD + " must be at least 2");
        return period;
    }

    private static double trendThreshold(Map<String, Object> params) {
        return IndicatorParams.percentageValue(IndicatorCode.CHOP, params, IndicatorParamKeys.TREND_THRESHOLD,
                TrendIndicatorDefaultParameter.CHOP_TREND_THRESHOLD.doubleValue());
    }
}
