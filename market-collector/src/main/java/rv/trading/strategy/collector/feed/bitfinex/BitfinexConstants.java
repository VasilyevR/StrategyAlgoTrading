package rv.trading.strategy.collector.feed.bitfinex;

import java.math.BigDecimal;

public final class BitfinexConstants {

    public static final String REST_PAIR_INFO_PATH = "/v2/conf/pub:info:pair";

    public static final String REST_CANDLES_PATH_PREFIX = "/v2/candles/trade:";

    public static final String REST_CANDLES_PATH_SUFFIX = "/hist";

    public static final String LIMIT_KEY = "limit";

    public static final String START_KEY = "start";

    public static final String END_KEY = "end";

    public static final String SORT_KEY = "sort";

    public static final String DEFAULT_MARKET_CATEGORY = "default";

    public static final int MAX_RANGE_LIMIT = 10000;

    public static final int MAX_RANGE_PAGES = 60;

    public static final String EVENT_KEY = "event";

    public static final String CHANNEL_KEY = "channel";

    public static final String CHAN_ID_KEY = "chanId";

    public static final String SYMBOL_KEY = "symbol";

    public static final String KEY_FIELD = "key";

    public static final String CID_KEY = "cid";

    public static final String EVENT_SUBSCRIBE = "subscribe";

    public static final String EVENT_UNSUBSCRIBE = "unsubscribe";

    public static final String EVENT_SUBSCRIBED = "subscribed";

    public static final String EVENT_UNSUBSCRIBED = "unsubscribed";

    public static final String EVENT_PING = "ping";

    public static final String EVENT_PONG = "pong";

    public static final String EVENT_INFO = "info";

    public static final String CHANNEL_TRADES = "trades";

    public static final String CHANNEL_CANDLES = "candles";

    public static final String MESSAGE_HEARTBEAT = "hb";

    public static final String MESSAGE_TRADE_EXECUTED = "te";

    public static final String CANDLE_KEY_PREFIX = "trade:";

    public static final String KEY_DELIMITER = ":";

    public static final String TRADING_SYMBOL_PREFIX = "t";

    public static final String INTERVAL_1_MINUTE = "1m";

    public static final String INTERVAL_5_MINUTES = "5m";

    public static final String INTERVAL_15_MINUTES = "15m";

    public static final String INTERVAL_1_HOUR = "1h";

    public static final String INTERVAL_4_HOURS = "4h";

    public static final String INTERVAL_1_DAY = "1D";

    public static final String INTERVAL_1_WEEK = "1W";

    public static final String WEBSOCKET_SHUTDOWN_REASON = "shutdown";

    public static final BigDecimal DEFAULT_TICK_SIZE = new BigDecimal("0.0001");

    public static final BigDecimal DEFAULT_STEP_SIZE = new BigDecimal("0.00000001");

    private BitfinexConstants() {
    }
}
