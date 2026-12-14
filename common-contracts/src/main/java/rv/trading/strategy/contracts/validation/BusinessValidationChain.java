package rv.trading.strategy.contracts.validation;

import java.util.List;
import java.util.Optional;

public final class BusinessValidationChain {

    private BusinessValidationChain() {
    }

    public static <T> void validate(T context, List<? extends BusinessConstraint<T>> constraints) {
        for (BusinessConstraint<T> constraint : constraints) {
            Optional<BusinessViolation> violation = constraint.validate(context);
            if (violation.isPresent()) {
                throw new BusinessValidationException(violation.get());
            }
        }
    }

    @SafeVarargs
    public static <T> void validate(T context, BusinessConstraint<T>... constraints) {
        validate(context, List.of(constraints));
    }

    public static Optional<BusinessViolation> violation(BusinessErrorCode error) {
        return Optional.of(new BusinessViolation(error, error.messageTemplate()));
    }

    public static Optional<BusinessViolation> violation(BusinessErrorCode error, Object... args) {
        return Optional.of(new BusinessViolation(error, error.messageTemplate().formatted(args)));
    }
}
