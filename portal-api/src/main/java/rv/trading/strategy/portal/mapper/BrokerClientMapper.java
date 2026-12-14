package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BrokerClientMapper {

    @Mapping(target = "brokerCode", source = "brokerCode")
    @Mapping(target = "apiKeySuffix", source = "keySuffix")
    @Mapping(target = "apiSecretSuffix", source = "secretSuffix")
    BrokerClientView toView(BrokerClientEntity entity, BrokerCode brokerCode, String keySuffix, String secretSuffix);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "brokerId", ignore = true)
    @Mapping(target = "encryptedApiKey", ignore = true)
    @Mapping(target = "encryptedApiSecret", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    BrokerClientEntity toEntity(BrokerClientRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "brokerId", ignore = true)
    @Mapping(target = "encryptedApiKey", ignore = true)
    @Mapping(target = "encryptedApiSecret", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(BrokerClientRequest request, @MappingTarget BrokerClientEntity entity);
}
