package rv.trading.strategy.collector.feed;

import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.time.Instant;
import java.util.List;

public interface HistoricalCandleProvider {

    BrokerCode brokerCode();

    String normalizeMarketCategory(String marketCategory);

    List<CandleEvent> fetchHistoricalRange(
            long instrumentPairId,
            String symbol,
            String marketCategory,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    );
}
