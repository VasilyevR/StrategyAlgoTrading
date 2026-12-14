package rv.trading.strategy.contracts.validation;

public class BusinessValidationException extends IllegalStateException {

    private final String errorCode;

    public BusinessValidationException(BusinessViolation violation) {
        super(violation.message());
        this.errorCode = violation.error().code();
    }

    public BusinessValidationException(BusinessErrorCode error, String message) {
        super(message);
        this.errorCode = error.code();
    }

    public String getErrorCode() {
        return errorCode;
    }
}
