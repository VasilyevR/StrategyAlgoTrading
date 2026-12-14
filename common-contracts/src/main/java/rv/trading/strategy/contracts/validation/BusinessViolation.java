package rv.trading.strategy.contracts.validation;

public record BusinessViolation(BusinessErrorCode error, String message) {
}
