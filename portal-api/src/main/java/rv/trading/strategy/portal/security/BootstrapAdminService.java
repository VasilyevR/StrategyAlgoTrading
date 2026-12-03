package rv.trading.strategy.portal.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.portal.persistence.entity.UserEntity;
import rv.trading.strategy.portal.persistence.repository.UserRepository;
import rv.trading.strategy.contracts.enums.PortalRole;

import java.time.Instant;

@Service
public class BootstrapAdminService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public BootstrapAdminService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void createIfConfigured(String login, String password) {
        String normalizedLogin = login.trim();
        if (normalizedLogin.isBlank() || password.isBlank()
                || userRepository.findByNormalizedLogin(normalizedLogin).isPresent()) {
            return;
        }
        UserEntity admin = new UserEntity();
        admin.setLogin(normalizedLogin);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(PortalRole.ROLE_ADMIN);
        admin.setEnabled(true);
        admin.setCreatedAt(Instant.now());
        admin.setUpdatedAt(admin.getCreatedAt());
        userRepository.save(admin);
    }
}
