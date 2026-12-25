package rv.trading.strategy.portal.mapper;

import org.mapstruct.*;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;

import java.time.Instant;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BrokerClientMapper {

    @Mapping(target = "brokerCode", source = "brokerCode")
    @Mapping(target = "apiKeySuffix", source = "keySuffix")
    @Mapping(target = "apiSecretSuffix", source = "secretSuffix")
    BrokerClientView toView(BrokerClientEntity entity, BrokerCode brokerCode, String keySuffix, String secretSuffix);

    @Mapping(target = "brokerClientId", source = "entity.id")
    @Mapping(target = "brokerCode", source = "brokerCode")
    EncryptedBrokerCredentialsView toEncryptedCredentials(BrokerClientEntity entity, BrokerCode brokerCode);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", source = "userId")
    @Mapping(target = "brokerId", source = "brokerId")
    @Mapping(target = "encryptedApiKey", source = "encryptedApiKey")
    @Mapping(target = "encryptedApiSecret", source = "encryptedApiSecret")
    @Mapping(target = "status", constant = "ACTIVE")
    @Mapping(target = "createdAt", source = "now")
    @Mapping(target = "updatedAt", source = "now")
    @Mapping(target = "paper", source = "request.paper", qualifiedByName = "toBrokerClientPaper")
    BrokerClientEntity toEntity(long userId,
                                long brokerId,
                                BrokerClientRequest request,
                                String encryptedApiKey,
                                String encryptedApiSecret,
                                Instant now);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "brokerId", ignore = true)
    @Mapping(target = "encryptedApiKey", ignore = true)
    @Mapping(target = "encryptedApiSecret", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "paper", source = "request.paper", qualifiedByName = "toBrokerClientPaper")
    void updateEntity(BrokerClientRequest request, @MappingTarget BrokerClientEntity entity);

    @Named("toBrokerClientPaper")
    default boolean toBrokerClientPaper(Boolean paper) {
        return Boolean.TRUE.equals(paper);
    }
}
