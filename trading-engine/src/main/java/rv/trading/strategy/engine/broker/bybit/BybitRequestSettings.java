package rv.trading.strategy.engine.broker.bybit;

import java.time.Duration;

public final class BybitRequestSettings {

    public static final int TRANSIENT_RETRY_ATTEMPTS = 3;
    public static final long RETRY_BASE_DELAY_MILLIS = 300L;
    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    public static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private BybitRequestSettings() {
    }
}
