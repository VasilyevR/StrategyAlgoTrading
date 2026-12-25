package rv.trading.strategy.collector.feed.bitfinex;

public enum BitfinexSortOrder {

    ASCENDING(1),
    DESCENDING(-1);

    private final int value;

    BitfinexSortOrder(int value) {
        this.value = value;
    }

    public int value() {
        return value;
    }
}
