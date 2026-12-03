package rv.trading.strategy.portal.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class UserLoginAlreadyExistsException extends ResponseStatusException {
    private static final String MESSAGE = "A user with this login already exists";

    public UserLoginAlreadyExistsException() {
        this(null);
    }

    public UserLoginAlreadyExistsException(Throwable cause) {
        super(HttpStatus.CONFLICT, MESSAGE, cause);
    }
}
