package rv.trading.strategy.contracts;

public final class InternalApiPaths {
    public static final String INTERNAL = "/internal";
    public static final String ALGOTRADINGS = INTERNAL + "/algotradings";
    public static final String ACTIVE_ALGOTRADINGS = ALGOTRADINGS + "/active";
    public static final String ALGOTRADING_BY_ID = ALGOTRADINGS + "/{id}";
    public static final String ALGOTRADING_STATUS = ALGOTRADING_BY_ID + "/status";
    public static final String ALGOTRADING_TIMEFRAME = ALGOTRADINGS + "/{id}/timeframe";
    public static final String ALGOTRADING_EXECUTION_HISTORY = ALGOTRADING_BY_ID + "/history";
    public static final String ALGOTRADING_EXECUTION_SUMMARY = ALGOTRADING_BY_ID + "/execution-summary";
    public static final String ALGOTRADING_KELLY_RISK = ALGOTRADINGS + "/{id}/kelly-risk";
    public static final String ALGOTRADINGS_WITH_CLOSED_POSITIONS = ALGOTRADINGS + "/closed-positions";
    public static final String BROKER_CLIENT_CREDENTIALS = INTERNAL + "/broker-clients/{id}/credentials";
    public static final String SUBSCRIPTIONS = INTERNAL + "/subscriptions";
    public static final String POSITIONS = INTERNAL + "/positions";
    public static final String ORDERS = INTERNAL + "/orders";
    public static final String SIGNALS = INTERNAL + "/signals";
    public static final String INSTRUMENT_METADATA = INTERNAL + "/instrument-metadata";
    public static final String CANDLES_HISTORY = INTERNAL + "/candles/history";
    public static final String INTERNAL_CANDLES_RANGE = INTERNAL + "/candles/range";
    public static final String BACKTEST = INTERNAL + "/backtest";
    public static final String BACKTEST_JOBS = BACKTEST + "/jobs";
    public static final String BACKTEST_JOB_BY_ID = BACKTEST_JOBS + "/{jobId}";

    private InternalApiPaths() {
    }
}
