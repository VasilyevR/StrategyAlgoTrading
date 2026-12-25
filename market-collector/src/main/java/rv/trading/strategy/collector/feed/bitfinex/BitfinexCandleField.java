package rv.trading.strategy.collector.feed.bitfinex;

public enum BitfinexCandleField {

    TIMESTAMP(0),
    OPEN(1),
    CLOSE(2),
    HIGH(3),
    LOW(4),
    VOLUME(5);

    public static final int MIN_ARRAY_LENGTH = values().length;

    private final int index;

    BitfinexCandleField(int index) {
        this.index = index;
    }

    public int index() {
        return index;
    }
}
