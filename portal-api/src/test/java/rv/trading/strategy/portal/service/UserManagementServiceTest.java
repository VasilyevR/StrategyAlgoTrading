package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.dto.view.UserView;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.exception.UserLoginAlreadyExistsException;
import rv.trading.strategy.portal.mapper.UserMapper;
import rv.trading.strategy.portal.persistence.entity.UserEntity;
import rv.trading.strategy.portal.persistence.repository.UserRepository;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.validator.UserManagementValidator;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserManagementServiceTest {
    private static final long ADMIN_ID = 17L;

    private static final long USER_ID = 29L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserManagementService service;

    @BeforeEach
    void setUp() {
        UserManagementValidator validator = new UserManagementValidator(userRepository);
        service = new UserManagementService(userRepository, passwordEncoder, validator,
                Mappers.getMapper(UserMapper.class));
    }

    @Test
    void createsUserWithNormalizedLoginAndEncodedPassword() {
        String login = Instancio.create(String.class).trim() + " " + Instancio.create(String.class).trim();
        String rawPassword = Instancio.create(String.class);
        String encodedPassword = Instancio.create(String.class);
        String normalizedLogin = login.trim();
        when(userRepository.existsByNormalizedLogin(normalizedLogin)).thenReturn(false);
        when(passwordEncoder.encode(rawPassword)).thenReturn(encodedPassword);
        when(userRepository.saveAndFlush(any(UserEntity.class))).thenAnswer(invocation -> {
            UserEntity user = invocation.getArgument(0);
            user.setId(USER_ID);
            return user;
        });

        UserView result = service.createUser(login, rawPassword, null);

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).saveAndFlush(captor.capture());
        UserEntity saved = captor.getValue();
        assertThat(saved.getLogin()).isEqualTo(normalizedLogin);
        assertThat(saved.getPasswordHash()).isEqualTo(encodedPassword);
        assertThat(saved.getRole()).isEqualTo(PortalRole.ROLE_USER);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(result).isEqualTo(new UserView(USER_ID, normalizedLogin, PortalRole.ROLE_USER, true));
        verify(passwordEncoder).encode(rawPassword);
    }

    @Test
    void rejectsDuplicateLoginWithoutEncodingPassword() {
        String inputLogin = Instancio.create(String.class).trim().toUpperCase();
        String normalizedLogin = inputLogin.trim();
        when(userRepository.existsByNormalizedLogin(normalizedLogin)).thenReturn(true);

        assertThatThrownBy(() -> service.createUser("  " + inputLogin + "  ", Instancio.create(String.class),
                PortalRole.ROLE_ADMIN))
                .isInstanceOf(UserLoginAlreadyExistsException.class)
                .hasMessageContaining("login already exists");

        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).saveAndFlush(any(UserEntity.class));
    }

    @Test
    void listsUsersInRepositoryOrderWithoutPasswordHashes() {
        UserEntity first = user(ADMIN_ID, PortalRole.ROLE_ADMIN, false);
        UserEntity second = user(USER_ID, PortalRole.ROLE_USER, true);
        when(userRepository.findAllByOrderByIdAsc()).thenReturn(List.of(first, second));

        List<UserView> result = service.listUsers();

        assertThat(result).containsExactly(
                new UserView(ADMIN_ID, first.getLogin(), first.getRole(), first.isEnabled()),
                new UserView(USER_ID, second.getLogin(), second.getRole(), second.isEnabled()));
        verify(userRepository).findAllByOrderByIdAsc();
    }

    @Test
    void changesEnabledStatusForAnotherUser() {
        UserEntity target = user(USER_ID, PortalRole.ROLE_USER, true);
        when(userRepository.getRequiredById(USER_ID)).thenReturn(target);
        when(userRepository.save(target)).thenReturn(target);

        UserView result = service.setEnabled(USER_ID, false, ADMIN_ID);

        assertThat(target.isEnabled()).isFalse();
        assertThat(result.enabled()).isFalse();
        verify(userRepository).save(target);
    }

    @Test
    void preventsAdministratorFromDisablingTheirOwnAccount() {
        assertThatThrownBy(() -> service.setEnabled(ADMIN_ID, false, ADMIN_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.ADMIN_SELF_DISABLE_FORBIDDEN.code());

        verify(userRepository, never()).getRequiredById(ADMIN_ID);
        verify(userRepository, never()).save(any(UserEntity.class));
    }

    @Test
    void reportsMissingTargetWhenChangingEnabledStatus() {
        long missingId = Instancio.create(Long.class);
        when(userRepository.getRequiredById(missingId))
                .thenThrow(new ResourceNotFoundException("User not found"));

        assertThatThrownBy(() -> service.setEnabled(missingId, true, ADMIN_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");
    }

    private static UserEntity user(long id, PortalRole role, boolean enabled) {
        UserEntity user = Instancio.create(UserEntity.class);
        user.setId(id);
        user.setLogin(Instancio.create(String.class));
        user.setRole(role);
        user.setEnabled(enabled);
        return user;
    }
}
