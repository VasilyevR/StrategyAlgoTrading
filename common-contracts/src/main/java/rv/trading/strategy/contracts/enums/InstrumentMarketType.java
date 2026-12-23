package rv.trading.strategy.contracts.enums;

public enum InstrumentMarketType {
    SPOT("spot"),
    LINEAR_PERPETUAL("linear"),
    STOCK("stock"),
    MARGIN("margin");

    private final String marketCategory;

    InstrumentMarketType(String marketCategory) {
        this.marketCategory = marketCategory;
    }

    public String marketCategory() {
        return marketCategory;
    }
}
