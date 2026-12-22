package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.portal.dto.view.UserView;
import rv.trading.strategy.portal.persistence.entity.UserEntity;

import java.time.Instant;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserMapper {

    UserView toView(UserEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "login", source = "login")
    @Mapping(target = "passwordHash", source = "passwordHash")
    @Mapping(target = "role", source = "role")
    @Mapping(target = "enabled", constant = "true")
    @Mapping(target = "createdAt", source = "now")
    @Mapping(target = "updatedAt", source = "now")
    UserEntity toEntity(String login, String passwordHash, PortalRole role, Instant now);
}
