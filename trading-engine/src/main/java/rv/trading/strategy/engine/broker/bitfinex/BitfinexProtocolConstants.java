package rv.trading.strategy.engine.broker.bitfinex;

import java.util.List;

public final class BitfinexProtocolConstants {

    public static final String API_PATH_PREFIX = "/api";

    public static final String HEADER_API_KEY = "bfx-apikey";

    public static final String HEADER_NONCE = "bfx-nonce";

    public static final String HEADER_SIGNATURE = "bfx-signature";

    public static final String HMAC_SHA384_ALGORITHM = "HmacSHA384";

    public static final int REDUCE_ONLY_FLAG = 1024;

    public static final String EMPTY_JSON_OBJECT = "{}";

    public static final String FIELD_TYPE = "type";

    public static final String FIELD_SYMBOL = "symbol";

    public static final String FIELD_AMOUNT = "amount";

    public static final String FIELD_PRICE = "price";

    public static final String FIELD_CID = "cid";

    public static final String FIELD_FLAGS = "flags";

    public static final String FIELD_ID = "id";

    public static final String ORDER_TYPE_MARKET = "MARKET";

    public static final String ORDER_TYPE_STOP = "STOP";

    public static final String ORDER_TYPE_LIMIT = "LIMIT";

    public static final String ORDER_TYPE_EXCHANGE_MARKET = "EXCHANGE MARKET";

    public static final String ORDER_TYPE_EXCHANGE_STOP = "EXCHANGE STOP";

    public static final String ORDER_TYPE_EXCHANGE_LIMIT = "EXCHANGE LIMIT";

    public static final String MARKET_CATEGORY_SPOT = "spot";

    public static final String WALLET_TYPE_EXCHANGE = "exchange";

    public static final String QUOTE_TESTUSD = "TESTUSD";

    public static final String QUOTE_USD = "USD";

    public static final String QUOTE_UST = "UST";

    public static final String TRADING_SYMBOL_PREFIX = "t";

    public static final String SYMBOL_DELIMITER = ":";

    public static final String PAPER_QUOTE_SUFFIX = SYMBOL_DELIMITER + QUOTE_TESTUSD;

    public static final String ERROR_ARRAY_MARKER = "error";

    public static final String NOTIFICATION_SUCCESS = "SUCCESS";

    public static final String NOTIFICATION_ERROR = "ERROR";

    public static final String STATUS_EXECUTED = "EXECUTED";

    public static final String STATUS_PARTIALLY_FILLED = "PARTIALLY FILLED";

    public static final String STATUS_ACTIVE = "ACTIVE";

    public static final String STATUS_CANCELED = "CANCELED";

    public static final int MARGIN_INFO_PAYLOAD_INDEX = 1;

    public static final int MARGIN_NET_INDEX = 3;

    public static final int WALLET_TYPE_INDEX = 0;

    public static final int WALLET_CURRENCY_INDEX = 1;

    public static final int WALLET_BALANCE_INDEX = 2;

    public static final int WALLET_AVAILABLE_INDEX = 4;

    public static final int ERROR_CODE_INDEX = 1;

    public static final int ERROR_MESSAGE_INDEX = 2;

    public static final int NOTIFICATION_ORDER_INDEX = 4;

    public static final int NOTIFICATION_STATUS_INDEX = 6;

    public static final int NOTIFICATION_TEXT_INDEX = 7;

    public static final int ORDER_ID_INDEX = 0;

    public static final int ORDER_CID_INDEX = 2;

    public static final int ORDER_AMOUNT_INDEX = 6;

    public static final int ORDER_AMOUNT_ORIG_INDEX = 7;

    public static final int ORDER_STATUS_INDEX = 13;

    public static final int ORDER_PRICE_AVG_INDEX = 17;

    public static final List<String> INSUFFICIENT_FUNDS_KEYWORDS = List.of(
            "not enough",
            "insufficient",
            "balance",
            "margin"
    );

    public static final List<String> ALREADY_CANCELED_KEYWORDS = List.of(
            "not found",
            "already canceled",
            "already cancelled",
            "does not exist",
            "invalid order id"
    );

    private BitfinexProtocolConstants() {
    }
}
