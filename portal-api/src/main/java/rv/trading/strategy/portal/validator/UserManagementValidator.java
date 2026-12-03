package rv.trading.strategy.portal.validator;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.exception.UserLoginAlreadyExistsException;
import rv.trading.strategy.portal.persistence.repository.UserRepository;

@Component
public class UserManagementValidator {
    private final UserRepository userRepository;

    public UserManagementValidator(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public String normalizeAndValidateLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Login must not be blank");
        }

        String normalizedLogin = login.trim();
        if (normalizedLogin.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Login must not exceed 255 characters");
        }
        if (userRepository.existsByNormalizedLogin(normalizedLogin)) {
            throw new UserLoginAlreadyExistsException();
        }
        return normalizedLogin;
    }
}
