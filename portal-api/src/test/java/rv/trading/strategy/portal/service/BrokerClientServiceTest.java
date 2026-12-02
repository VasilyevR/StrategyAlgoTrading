package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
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
    private PortalViewMapper mapper;

    private BrokerClientService service;

    @BeforeEach
    void setUp() {
        service = new BrokerClientService(brokerClientRepository, brokerRepository, mapper,
                Base64.getEncoder().encodeToString(MASTER_KEY));
        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(BrokerCode.BYBIT);
        lenient().when(brokerRepository.findByCode(BrokerCode.BYBIT)).thenReturn(Optional.of(broker));
        lenient().when(brokerRepository.findById(BROKER_ID)).thenReturn(Optional.of(broker));
        lenient().when(brokerClientRepository.save(any(BrokerClientEntity.class))).thenAnswer(invocation -> {
            BrokerClientEntity entity = invocation.getArgument(0);
            entity.setId(CLIENT_ID);
            return entity;
        });
        lenient().when(mapper.toBrokerClientView(any(BrokerClientEntity.class), eq(BrokerCode.BYBIT), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    BrokerClientEntity entity = invocation.getArgument(0);
                    return new BrokerClientView(entity.getId(), BrokerCode.BYBIT, entity.getLabel(),
                            entity.getExternalAccountId(), invocation.getArgument(2), invocation.getArgument(3),
                            entity.isPaper(), entity.getStatus().name());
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
    void rejectsUpdateWhenTheClientIsNotOwned() {
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(USER_ID, CLIENT_ID, request()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404 NOT_FOUND");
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
        when(brokerClientRepository.findById(CLIENT_ID)).thenReturn(Optional.of(entity));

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
