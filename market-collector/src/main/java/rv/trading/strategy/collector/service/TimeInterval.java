package rv.trading.strategy.collector.service;

import java.time.Instant;

public record TimeInterval(
        Instant from,
        Instant to
) {
}
