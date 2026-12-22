package rv.trading.strategy.engine.broker.bybit;

public final class BybitRequestSettings {

    public static final int TRANSIENT_RETRY_ATTEMPTS = 3;
    public static final long RETRY_BASE_DELAY_MILLIS = 300L;
    public static final long DEFAULT_CONNECT_TIMEOUT_MILLIS = 10_000L;
    public static final long DEFAULT_READ_TIMEOUT_MILLIS = 15_000L;

    private BybitRequestSettings() {
    }
}
