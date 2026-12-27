package rv.trading.strategy.engine.core.port.history;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.event.CandleEvent;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.time.Instant;
import java.util.List;

public interface MarketHistoryPort {

    List<CandleEvent> loadRecentCandles(long instrumentPairId, TimeframeCode timeframeCode, int limit);

    default List<CandleEvent> loadHistoricalRange(
            BrokerCode brokerCode,
            long instrumentPairId,
            String symbol,
            String marketCategory,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        return List.of();
    }

    default List<CandleEvent> loadCandlesInRange(
            long instrumentPairId,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        return List.of();
    }
}
