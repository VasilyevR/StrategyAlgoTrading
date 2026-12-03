package rv.trading.strategy.portal.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.portal.dto.view.UserView;
import rv.trading.strategy.portal.exception.UserLoginAlreadyExistsException;
import rv.trading.strategy.portal.persistence.entity.UserEntity;
import rv.trading.strategy.portal.persistence.repository.UserRepository;
import rv.trading.strategy.portal.validator.UserManagementValidator;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class UserManagementService {
    private static final String USER_NOT_FOUND = "User not found";

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final UserManagementValidator validator;

    public UserManagementService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                 UserManagementValidator validator) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    public UserView createUser(String login, String rawPassword, PortalRole role) {
        String normalizedLogin = validator.normalizeAndValidateLogin(login);
        PortalRole assignedRole = role == null ? PortalRole.ROLE_USER : role;
        Instant now = Instant.now();

        UserEntity user = new UserEntity();
        user.setLogin(normalizedLogin);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(assignedRole);
        user.setEnabled(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);

        try {
            return toView(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw new UserLoginAlreadyExistsException(exception);
        }
    }

    @Transactional(readOnly = true)
    public List<UserView> listUsers() {
        return userRepository.findAllByOrderByIdAsc().stream()
                .map(UserManagementService::toView)
                .toList();
    }

    public UserView setEnabled(long targetUserId, boolean enabled, long actingAdminId) {
        if (targetUserId == actingAdminId && !enabled) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Administrators cannot disable their own account");
        }

        UserEntity user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, USER_NOT_FOUND));
        user.setEnabled(enabled);
        user.setUpdatedAt(Instant.now());
        return toView(userRepository.save(user));
    }

    private static UserView toView(UserEntity user) {
        return new UserView(user.getId(), user.getLogin(), user.getRole(), user.isEnabled());
    }
}
