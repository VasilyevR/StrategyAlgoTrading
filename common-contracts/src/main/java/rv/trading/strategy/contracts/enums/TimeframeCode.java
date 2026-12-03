package rv.trading.strategy.contracts.enums;

import java.time.Duration;

public enum TimeframeCode {
    M1(Duration.ofMinutes(1)),
    M5(Duration.ofMinutes(5)),
    M15(Duration.ofMinutes(15)),
    H1(Duration.ofHours(1)),
    H4(Duration.ofHours(4)),
    D1(Duration.ofDays(1)),
    W1(Duration.ofDays(7));

    private final Duration duration;

    TimeframeCode(Duration duration) {
        this.duration = duration;
    }

    public Duration duration() {
        return duration;
    }
}
