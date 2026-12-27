package rv.trading.strategy.collector.service;

import rv.trading.strategy.contracts.enums.TimeframeCode;

public record CandleSeriesKey(
        long instrumentPairId,
        TimeframeCode timeframeCode
) {
}
