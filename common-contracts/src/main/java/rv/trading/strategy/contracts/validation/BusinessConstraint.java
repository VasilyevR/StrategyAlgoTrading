package rv.trading.strategy.contracts.validation;

import java.util.Optional;

@FunctionalInterface
public interface BusinessConstraint<T> {
    Optional<BusinessViolation> validate(T context);
}
