package rv.trading.strategy.portal.web;

public final class PortalApiPaths {
    public static final String REFERENCE = "/api/reference";
    public static final String BROKERS = REFERENCE + "/brokers";
    public static final String INSTRUMENTS = REFERENCE + "/instruments";
    public static final String INSTRUMENT_PAIRS = REFERENCE + "/instrument-pairs";
    public static final String TIMEFRAMES = REFERENCE + "/timeframes";
    public static final String INDICATORS = REFERENCE + "/indicators";
    public static final String INDICATOR_PARAMETERS = REFERENCE + "/indicator-parameters";
    public static final String INDICATOR_PARAMETERS_SUFFIX = "/indicator-parameters";
    public static final String INDICATOR_ID_PARAMETERS_SUFFIX = "/indicators/{indicatorId}/parameters";
    public static final String ID_PATH = "/{id}";
    public static final String ID_PATH_PARAM = "id";
    public static final String INDICATOR_ID_PATH_PARAM = "indicatorId";
    public static final String INDICATOR_PARAMETER_PATH = REFERENCE + INDICATOR_ID_PARAMETERS_SUFFIX;

    private PortalApiPaths() {
    }
}
