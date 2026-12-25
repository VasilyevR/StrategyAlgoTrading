package rv.trading.strategy.collector.feed.bitfinex;

import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.util.Optional;

public final class BitfinexTimeframeMapper {

    private BitfinexTimeframeMapper() {
    }

    public static Optional<String> map(TimeframeCode timeframeCode) {
        if (timeframeCode == null) {
            return Optional.empty();
        }
        return switch (timeframeCode) {
            case M1 -> Optional.of(BitfinexConstants.INTERVAL_1_MINUTE);
            case M5 -> Optional.of(BitfinexConstants.INTERVAL_5_MINUTES);
            case M15 -> Optional.of(BitfinexConstants.INTERVAL_15_MINUTES);
            case H1 -> Optional.of(BitfinexConstants.INTERVAL_1_HOUR);
            case H4 -> Optional.of(BitfinexConstants.INTERVAL_4_HOURS);
            case D1 -> Optional.of(BitfinexConstants.INTERVAL_1_DAY);
            case W1 -> Optional.of(BitfinexConstants.INTERVAL_1_WEEK);
        };
    }

    public static Optional<TimeframeCode> reverse(String interval) {
        if (interval == null) {
            return Optional.empty();
        }
        for (TimeframeCode timeframeCode : TimeframeCode.values()) {
            Optional<String> mapped = map(timeframeCode);
            if (mapped.isPresent() && mapped.get().equals(interval)) {
                return Optional.of(timeframeCode);
            }
        }
        return Optional.empty();
    }
}
