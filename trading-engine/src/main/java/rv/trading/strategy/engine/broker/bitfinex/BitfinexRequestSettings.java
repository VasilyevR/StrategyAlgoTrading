package rv.trading.strategy.engine.broker.bitfinex;

public final class BitfinexRequestSettings {

    public static final String DEFAULT_BASE_URL = "https://api.bitfinex.com";

    public static final long DEFAULT_CONNECT_TIMEOUT_MILLIS = 10_000L;

    public static final long DEFAULT_READ_TIMEOUT_MILLIS = 10_000L;

    public static final int TRANSIENT_RETRY_ATTEMPTS = 3;

    public static final long RETRY_BASE_DELAY_MILLIS = 300L;

    public static final int MARKET_FILL_POLL_ATTEMPTS = 3;

    public static final long MARKET_FILL_POLL_DELAY_MILLIS = 200L;

    private BitfinexRequestSettings() {
    }
}
