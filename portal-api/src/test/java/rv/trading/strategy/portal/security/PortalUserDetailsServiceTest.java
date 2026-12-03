package rv.trading.strategy.portal.security;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.portal.persistence.entity.UserEntity;
import rv.trading.strategy.portal.persistence.repository.UserRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PortalUserDetailsServiceTest {
    @Mock
    private UserRepository userRepository;

    @Test
    void loadsUsersByTrimmedLogin() {
        String login = Instancio.create(String.class).trim();
        String passwordHash = Instancio.create(String.class);
        UserEntity user = Instancio.create(UserEntity.class);
        user.setId(Instancio.create(Long.class));
        user.setLogin(login);
        user.setPasswordHash(passwordHash);
        user.setRole(PortalRole.ROLE_USER);
        user.setEnabled(true);
        when(userRepository.findByNormalizedLogin(login)).thenReturn(Optional.of(user));
        PortalUserDetailsService service = new PortalUserDetailsService(userRepository);

        PortalUserPrincipal principal = (PortalUserPrincipal) service.loadUserByUsername("  " + login + "  ");

        assertThat(principal.getUsername()).isEqualTo(login);
        assertThat(principal.getPassword()).isEqualTo(passwordHash);
        assertThat(principal.getAuthorities()).extracting("authority")
                .containsExactly(PortalRole.ROLE_USER.name());
        verify(userRepository).findByNormalizedLogin(login);
    }
}
