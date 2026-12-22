package rv.trading.strategy.portal.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.portal.dto.view.UserView;
import rv.trading.strategy.portal.exception.UserLoginAlreadyExistsException;
import rv.trading.strategy.portal.mapper.UserMapper;
import rv.trading.strategy.portal.persistence.entity.UserEntity;
import rv.trading.strategy.portal.persistence.repository.UserRepository;
import rv.trading.strategy.portal.validation.AdminCannotDisableSelfConstraint;
import rv.trading.strategy.portal.validator.UserManagementValidator;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class UserManagementService {
    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final UserManagementValidator validator;

    private final UserMapper userMapper;

    public UserManagementService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                 UserManagementValidator validator, UserMapper userMapper) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.userMapper = userMapper;
    }

    public UserView createUser(String login, String rawPassword, PortalRole role) {
        String normalizedLogin = validator.normalizeAndValidateLogin(login);
        PortalRole assignedRole = role == null ? PortalRole.ROLE_USER : role;
        Instant now = Instant.now();

        UserEntity user = userMapper.toEntity(normalizedLogin, passwordEncoder.encode(rawPassword), assignedRole, now);

        try {
            return userMapper.toView(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw new UserLoginAlreadyExistsException(exception);
        }
    }

    @Transactional(readOnly = true)
    public List<UserView> listUsers() {
        return userRepository.findAllByOrderByIdAsc().stream()
                .map(userMapper::toView)
                .toList();
    }

    public UserView setEnabled(long targetUserId, boolean enabled, long actingAdminId) {
        BusinessValidationChain.validate(targetUserId == actingAdminId && !enabled,
                new AdminCannotDisableSelfConstraint());

        UserEntity user = userRepository.getRequiredById(targetUserId);
        user.setEnabled(enabled);
        user.setUpdatedAt(Instant.now());
        return userMapper.toView(userRepository.save(user));
    }
}
