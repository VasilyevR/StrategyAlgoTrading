package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.request.BrokerClientUpdateRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.event.AlgotradingControlRequestedEvent;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.mapper.BrokerClientMapper;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrokerClientServiceTest {
    private static final long USER_ID = 41L;

    private static final long CLIENT_ID = 73L;

    private static final long BROKER_ID = 12L;

    private static final byte[] MASTER_KEY = "01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8);

    @Mock
    private BrokerClientRepository brokerClientRepository;

    @Mock
    private BrokerRepository brokerRepository;

    @Mock
    private AlgotradingRepository algotradingRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private BrokerClientService service;

    @BeforeEach
    void setUp() {
        service = new BrokerClientService(brokerClientRepository, brokerRepository,
                algotradingRepository, eventPublisher, Mappers.getMapper(BrokerClientMapper.class),
                Base64.getEncoder().encodeToString(MASTER_KEY));
        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(BrokerCode.BYBIT);
        broker.setName("Bybit");
        lenient().when(brokerRepository.findByCode(BrokerCode.BYBIT)).thenReturn(Optional.of(broker));
        lenient().when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker);
        lenient().when(brokerClientRepository.save(any(BrokerClientEntity.class))).thenAnswer(invocation -> {
            BrokerClientEntity entity = invocation.getArgument(0);
            entity.setId(CLIENT_ID);
            return entity;
        });
    }

    @Test
    void createEncryptsCredentialsWithAes256GcmAndReturnsMaskedSuffixes() {
        BrokerClientRequest request = request();

        BrokerClientView view = service.create(USER_ID, request);

        ArgumentCaptor<BrokerClientEntity> captor = ArgumentCaptor.forClass(BrokerClientEntity.class);
        verify(brokerClientRepository).save(captor.capture());
        BrokerClientEntity stored = captor.getValue();
        assertThat(stored.getEncryptedApiKey()).isNotEqualTo(request.apiKey());
        assertThat(stored.getEncryptedApiSecret()).isNotEqualTo(request.apiSecret());
        assertThat(AesGcmCipher.decrypt(stored.getEncryptedApiKey(), MASTER_KEY)).isEqualTo(request.apiKey());
        assertThat(AesGcmCipher.decrypt(stored.getEncryptedApiSecret(), MASTER_KEY)).isEqualTo(request.apiSecret());
        assertThat(view.apiKeySuffix()).isEqualTo("****1234");
        assertThat(view.apiSecretSuffix()).isEqualTo("****5678");
    }

    @Test
    void listsClientsAfterLoadingBrokerCodesInOneBatch() {
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        client.setId(CLIENT_ID);
        client.setUserId(USER_ID);
        client.setBrokerId(BROKER_ID);
        client.setLabel("Primary");
        client.setEncryptedApiKey(AesGcmCipher.encrypt("exchange-key-1234", MASTER_KEY));
        client.setEncryptedApiSecret(AesGcmCipher.encrypt("exchange-secret-5678", MASTER_KEY));
        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(BrokerCode.BYBIT);
        broker.setName("Bybit");
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(client));
        when(brokerRepository.findAllById(Set.of(BROKER_ID))).thenReturn(List.of(broker));

        List<BrokerClientView> clients = service.list(USER_ID);

        assertThat(clients).hasSize(1);
        assertThat(clients.getFirst().brokerCode()).isEqualTo(BrokerCode.BYBIT);
        assertThat(clients.getFirst().brokerName()).isEqualTo("Bybit");
        assertThat(clients.getFirst().label()).isEqualTo("Primary");
        verify(brokerRepository).findAllById(Set.of(BROKER_ID));
    }

    @Test
    void returnsNoClientsWithoutLoadingBrokersWhenClientListIsEmpty() {
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of());

        assertThat(service.list(USER_ID)).isEmpty();

        verifyNoInteractions(brokerRepository);
    }

    @Test
    void updateReencryptsCredentialsOnlyForTheOwningUser() {
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setId(CLIENT_ID);
        entity.setBrokerId(BROKER_ID);
        entity.setUserId(USER_ID);
        entity.setEncryptedApiKey(AesGcmCipher.encrypt("old-key-1111", MASTER_KEY));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt("old-secret-2222", MASTER_KEY));
        entity.setStatus(rv.trading.strategy.contracts.enums.BrokerClientStatus.ACTIVE);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(entity));
        BrokerClientRequest request = request();

        service.update(USER_ID, CLIENT_ID, request);

        assertThat(AesGcmCipher.decrypt(entity.getEncryptedApiKey(), MASTER_KEY)).isEqualTo(request.apiKey());
        assertThat(AesGcmCipher.decrypt(entity.getEncryptedApiSecret(), MASTER_KEY)).isEqualTo(request.apiSecret());
    }

    @Test
    void updatePublishesReloadParamsForActiveBotsWhenMarginUtilizationChanges() {
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setId(CLIENT_ID);
        entity.setBrokerId(BROKER_ID);
        entity.setUserId(USER_ID);
        entity.setEncryptedApiKey(AesGcmCipher.encrypt("old-key-1111", MASTER_KEY));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt("old-secret-2222", MASTER_KEY));
        entity.setStatus(rv.trading.strategy.contracts.enums.BrokerClientStatus.ACTIVE);
        entity.setMaxMarginUtilizationPct(new BigDecimal("60.00"));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(entity));
        AlgotradingEntity activeBot = new AlgotradingEntity();
        activeBot.setId(99L);
        when(algotradingRepository.findByBrokerClientIdAndStatus(CLIENT_ID, AlgotradingStatus.ACTIVE))
                .thenReturn(List.of(activeBot));
        BrokerClientRequest request = Instancio.of(BrokerClientRequest.class)
                .set(Select.field(BrokerClientRequest.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(BrokerClientRequest.class, "apiKey"), "exchange-key-1234")
                .set(Select.field(BrokerClientRequest.class, "apiSecret"), "exchange-secret-5678")
                .set(Select.field(BrokerClientRequest.class, "maxMarginUtilizationPct"), new BigDecimal("80.00"))
                .create();

        service.update(USER_ID, CLIENT_ID, request);

        verify(eventPublisher).publishEvent(
                new AlgotradingControlRequestedEvent(99L, BotControlCommand.RELOAD_PARAMS));
    }

    @Test
    void updateSkipsReloadParamsWhenMarginUtilizationIsUnchanged() {
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setId(CLIENT_ID);
        entity.setBrokerId(BROKER_ID);
        entity.setUserId(USER_ID);
        entity.setEncryptedApiKey(AesGcmCipher.encrypt("old-key-1111", MASTER_KEY));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt("old-secret-2222", MASTER_KEY));
        entity.setStatus(rv.trading.strategy.contracts.enums.BrokerClientStatus.ACTIVE);
        entity.setMaxMarginUtilizationPct(new BigDecimal("60.00"));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(entity));
        BrokerClientRequest request = Instancio.of(BrokerClientRequest.class)
                .set(Select.field(BrokerClientRequest.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(BrokerClientRequest.class, "apiKey"), "exchange-key-1234")
                .set(Select.field(BrokerClientRequest.class, "apiSecret"), "exchange-secret-5678")
                .set(Select.field(BrokerClientRequest.class, "maxMarginUtilizationPct"), new BigDecimal("60.0"))
                .create();

        service.update(USER_ID, CLIENT_ID, request);

        verifyNoInteractions(algotradingRepository);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void updatePreservesExistingCredentialsWhenApiKeyAndSecretAreBlank() {
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setId(CLIENT_ID);
        entity.setBrokerId(BROKER_ID);
        entity.setUserId(USER_ID);
        String originalEncryptedKey = AesGcmCipher.encrypt("old-key-1111", MASTER_KEY);
        String originalEncryptedSecret = AesGcmCipher.encrypt("old-secret-2222", MASTER_KEY);
        entity.setEncryptedApiKey(originalEncryptedKey);
        entity.setEncryptedApiSecret(originalEncryptedSecret);
        entity.setStatus(rv.trading.strategy.contracts.enums.BrokerClientStatus.ACTIVE);
        entity.setMaxMarginUtilizationPct(new BigDecimal("60.00"));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(entity));
        BrokerClientUpdateRequest request = new BrokerClientUpdateRequest(
                BrokerCode.BYBIT, "Main", "ext-1", "", "   ", false, new BigDecimal("75.00"));

        service.update(USER_ID, CLIENT_ID, request);

        assertThat(entity.getEncryptedApiKey()).isEqualTo(originalEncryptedKey);
        assertThat(entity.getEncryptedApiSecret()).isEqualTo(originalEncryptedSecret);
        assertThat(entity.getMaxMarginUtilizationPct()).isEqualByComparingTo("75.00");
    }

    @Test
    void rejectsUpdateWhenTheClientIsNotOwned() {
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(USER_ID, CLIENT_ID, request()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Broker client not found");
    }

    @Test
    void returnsEncryptedCredentialPayloadForInternalConsumers() {
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setId(CLIENT_ID);
        entity.setBrokerId(BROKER_ID);
        entity.setEncryptedApiKey(AesGcmCipher.encrypt("private-key-1234", MASTER_KEY));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt("private-secret-5678", MASTER_KEY));
        entity.setPaper(true);
        entity.setExternalAccountId("account");
        when(brokerClientRepository.getRequiredById(CLIENT_ID)).thenReturn(entity);

        EncryptedBrokerCredentialsView credentials = service.encryptedCredentials(CLIENT_ID);

        assertThat(credentials.encryptedApiKey()).isEqualTo(entity.getEncryptedApiKey());
        assertThat(credentials.encryptedApiSecret()).isEqualTo(entity.getEncryptedApiSecret());
        assertThat(credentials.brokerCode()).isEqualTo(BrokerCode.BYBIT);
        assertThat(credentials.paper()).isTrue();
    }

    private static BrokerClientRequest request() {
        return Instancio.of(BrokerClientRequest.class)
                .set(Select.field(BrokerClientRequest.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(BrokerClientRequest.class, "apiKey"), "exchange-key-1234")
                .set(Select.field(BrokerClientRequest.class, "apiSecret"), "exchange-secret-5678")
                .create();
    }
}
