package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.BrokerClientStatus;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.persistence.entity.BaseEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BrokerClientMapperTest {
    private final BrokerClientMapper mapper = Mappers.getMapper(BrokerClientMapper.class);

    @Test
    void mapsBrokerReferencesAndOmitsAccountsWithoutDisplayNames() {
        BrokerEntity broker = Instancio.of(BrokerEntity.class)
                .set(Select.field(BaseEntity.class, "id"), 8L)
                .set(Select.field(BrokerEntity.class, "code"), BrokerCode.BYBIT)
                .set(Select.field(BrokerEntity.class, "name"), "Bybit")
                .create();
        BrokerEntity duplicate = Instancio.of(BrokerEntity.class)
                .set(Select.field(BaseEntity.class, "id"), 8L)
                .set(Select.field(BrokerEntity.class, "code"), BrokerCode.IBKR)
                .set(Select.field(BrokerEntity.class, "name"), "Interactive Brokers")
                .create();
        List<BrokerEntity> brokers = Arrays.asList(broker, null, duplicate);

        assertThat(mapper.toBrokerCodesById(brokers)).containsEntry(8L, BrokerCode.BYBIT);
        assertThat(mapper.toBrokerNamesById(brokers)).containsEntry(8L, "Bybit");
        assertThat(mapper.toBrokerCodesById(List.of())).isEmpty();
        assertThat(mapper.toBrokerNamesById(List.of())).isEmpty();

        BrokerClientView namedAccount = Instancio.of(BrokerClientView.class)
                .set(Select.field(BrokerClientView.class, "id"), 3L)
                .set(Select.field(BrokerClientView.class, "brokerName"), "Bybit")
                .set(Select.field(BrokerClientView.class, "label"), "Main")
                .create();
        BrokerClientView unnamedAccount = Instancio.of(BrokerClientView.class)
                .set(Select.field(BrokerClientView.class, "id"), 4L)
                .set(Select.field(BrokerClientView.class, "brokerCode"), null)
                .set(Select.field(BrokerClientView.class, "brokerName"), null)
                .set(Select.field(BrokerClientView.class, "label"), null)
                .create();

        Map<Long, String> labels = mapper.toAccountLabels(List.of(namedAccount, unnamedAccount));

        assertThat(labels).containsEntry(3L, "Bybit · Main").doesNotContainKey(4L);
        assertThat(mapper.toAccountLabels(List.of())).isEmpty();
    }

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
        assertThat(entity.getMaxMarginUtilizationPct()).isEqualByComparingTo(request.maxMarginUtilizationPct());
        assertThat(entity.getStatus()).isEqualTo(BrokerClientStatus.ACTIVE);
        assertThat(entity.getCreatedAt()).isEqualTo(now);
        assertThat(entity.getUpdatedAt()).isEqualTo(now);
    }
}
