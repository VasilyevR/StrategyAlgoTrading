package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.portal.dto.view.UserView;
import rv.trading.strategy.portal.persistence.entity.UserEntity;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UserMapperTest {
    private final UserMapper mapper = Mappers.getMapper(UserMapper.class);

    @Test
    void toViewMapsEntityFields() {
        UserEntity entity = Instancio.create(UserEntity.class);

        UserView view = mapper.toView(entity);

        assertThat(view.id()).isEqualTo(entity.getId());
        assertThat(view.login()).isEqualTo(entity.getLogin());
        assertThat(view.role()).isEqualTo(entity.getRole());
        assertThat(view.enabled()).isEqualTo(entity.isEnabled());
    }

    @Test
    void toEntitySetsEnabledTrueAndTimestampsWhileIgnoringId() {
        String login = Instancio.create(String.class);
        String passwordHash = Instancio.create(String.class);
        PortalRole role = Instancio.create(PortalRole.class);
        Instant now = Instant.now();

        UserEntity entity = mapper.toEntity(login, passwordHash, role, now);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getLogin()).isEqualTo(login);
        assertThat(entity.getPasswordHash()).isEqualTo(passwordHash);
        assertThat(entity.getRole()).isEqualTo(role);
        assertThat(entity.isEnabled()).isTrue();
        assertThat(entity.getCreatedAt()).isEqualTo(now);
        assertThat(entity.getUpdatedAt()).isEqualTo(now);
    }
}
