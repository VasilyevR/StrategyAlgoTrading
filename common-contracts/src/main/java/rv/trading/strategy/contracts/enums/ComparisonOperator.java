package rv.trading.strategy.contracts.enums;

public enum ComparisonOperator {
    LT("<"),
    LTE("<="),
    GT(">"),
    GTE(">="),
    EQ("=");

    private final String symbol;

    ComparisonOperator(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return symbol;
    }
}
