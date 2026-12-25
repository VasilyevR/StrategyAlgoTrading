package rv.trading.strategy.engine.core.backtest;

import lombok.RequiredArgsConstructor;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.engine.core.port.history.MarketHistoryPort;

import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
public class BacktestWarmupHistoryPort implements MarketHistoryPort {

    private final Map<TimeframeCode, List<CandleEvent>> warmupCandlesByTimeframe;

    @Override
    public List<CandleEvent> loadRecentCandles(long instrumentPairId, TimeframeCode timeframeCode, int limit) {
        List<CandleEvent> candles = warmupCandlesByTimeframe.get(timeframeCode);
        if (candles == null || candles.isEmpty()) {
            return List.of();
        }
        int effectiveLimit = Math.max(1, limit);
        if (candles.size() <= effectiveLimit) {
            return candles;
        }
        return candles.subList(candles.size() - effectiveLimit, candles.size());
    }
}
