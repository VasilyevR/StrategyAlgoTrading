package rv.trading.strategy.contracts.enums;

import java.time.Duration;

public final class TimeframeDurations {

    private static final Duration DEFAULT_DURATION = Duration.ofMinutes(1);

    private TimeframeDurations() {
    }

    public static Duration duration(TimeframeCode timeframeCode) {
        if (timeframeCode == null) {
            return DEFAULT_DURATION;
        }
        return timeframeCode.duration();
    }
}
