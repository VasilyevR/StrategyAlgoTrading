package rv.trading.strategy.contracts;

public final class InternalApiPaths {
    public static final String INTERNAL = "/internal";
    public static final String ALGOTRADINGS = INTERNAL + "/algotradings";
    public static final String ACTIVE_ALGOTRADINGS = ALGOTRADINGS + "/active";
    public static final String ALGOTRADING_BY_ID = ALGOTRADINGS + "/{id}";
    public static final String ALGOTRADING_STATUS = ALGOTRADING_BY_ID + "/status";
    public static final String ALGOTRADING_EXECUTION_HISTORY = ALGOTRADING_BY_ID + "/history";
    public static final String BROKER_CLIENT_CREDENTIALS = INTERNAL + "/broker-clients/{id}/credentials";
    public static final String SUBSCRIPTIONS = INTERNAL + "/subscriptions";
    public static final String POSITIONS = INTERNAL + "/positions";
    public static final String ORDERS = INTERNAL + "/orders";
    public static final String SIGNALS = INTERNAL + "/signals";
    public static final String ID_PATH_PARAM = "id";
    public static final String BROKER_CLIENT_IDS_PARAM = "brokerClientIds";
    public static final String ALGOTRADING_ID_PARAM = "algotradingId";
    public static final String STATUS_PARAM = "status";
    public static final String PAGE_PARAM = "page";
    public static final String SIZE_PARAM = "size";

    private InternalApiPaths() {
    }
}
