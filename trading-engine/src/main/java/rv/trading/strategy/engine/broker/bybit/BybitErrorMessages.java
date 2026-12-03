package rv.trading.strategy.engine.broker.bybit;

public final class BybitErrorMessages {

    public static final String EMPTY_BYBIT_RESPONSE = "Empty response from Bybit";
    public static final String MISSING_INSTRUMENT_CONFIG = "No active instrument configuration found for pair ";
    public static final String UNSUPPORTED_ORDER_TYPE = "Unsupported Bybit order type: ";
    public static final String EMPTY_ENDPOINT_RESPONSE_SUFFIX = " returned an empty response";
    public static final String ENDPOINT_FAILURE_SEPARATOR = " failed: ";
    public static final String JSON_SERIALIZATION_ERROR = "Failed to serialize Bybit request";
    public static final String INTERRUPTED_RETRY = "Interrupted while retrying Bybit request";

    private BybitErrorMessages() {
    }
}
