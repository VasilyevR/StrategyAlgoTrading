package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.BrokerClientStatus;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class BrokerClientMapperTest {
    private final BrokerClientMapper mapper = Mappers.getMapper(BrokerClientMapper.class);

    @Test
    void toEncryptedCredentialsMapsEntityAndBrokerCode() {
        BrokerClientEntity entity = Instancio.create(BrokerClientEntity.class);
        BrokerCode brokerCode = Instancio.create(BrokerCode.class);

        EncryptedBrokerCredentialsView view = mapper.toEncryptedCredentials(entity, brokerCode);

        assertThat(view.brokerClientId()).isEqualTo(entity.getId());
        assertThat(view.brokerCode()).isEqualTo(brokerCode);
        assertThat(view.encryptedApiKey()).isEqualTo(entity.getEncryptedApiKey());
        assertThat(view.encryptedApiSecret()).isEqualTo(entity.getEncryptedApiSecret());
        assertThat(view.paper()).isEqualTo(entity.isPaper());
        assertThat(view.externalAccountId()).isEqualTo(entity.getExternalAccountId());
    }

    @Test
    void toEntitySetsActiveStatusTimestampsAndEncryptedFields() {
        long userId = Instancio.create(Long.class);
        long brokerId = Instancio.create(Long.class);
        BrokerClientRequest request = Instancio.create(BrokerClientRequest.class);
        String encryptedApiKey = Instancio.create(String.class);
        String encryptedApiSecret = Instancio.create(String.class);
        Instant now = Instant.now();

        BrokerClientEntity entity = mapper.toEntity(
                userId, brokerId, request, encryptedApiKey, encryptedApiSecret, now);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getUserId()).isEqualTo(userId);
        assertThat(entity.getBrokerId()).isEqualTo(brokerId);
        assertThat(entity.getLabel()).isEqualTo(request.label());
        assertThat(entity.getExternalAccountId()).isEqualTo(request.externalAccountId());
        assertThat(entity.getEncryptedApiKey()).isEqualTo(encryptedApiKey);
        assertThat(entity.getEncryptedApiSecret()).isEqualTo(encryptedApiSecret);
        assertThat(entity.isPaper()).isEqualTo(request.paper());
        assertThat(entity.getStatus()).isEqualTo(BrokerClientStatus.ACTIVE);
        assertThat(entity.getCreatedAt()).isEqualTo(now);
        assertThat(entity.getUpdatedAt()).isEqualTo(now);
    }
}
