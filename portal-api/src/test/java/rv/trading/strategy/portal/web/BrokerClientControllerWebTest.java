package rv.trading.strategy.portal.web;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.portal.mapper.BrokerClientMapperImpl;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.BrokerClientService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = BrokerClientController.class)
@Import({SecurityConfiguration.class, BrokerClientService.class, BrokerClientMapperImpl.class})
@TestPropertySource(properties = {
        "services.internal-token=test-internal-token",
        "security.crypto.master-key=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
class BrokerClientControllerWebTest {

    private static final long USER_ID = 23L;

    private static final long BROKER_ID = 7L;

    private static final long CLIENT_ID = 55L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BrokerClientRepository brokerClientRepository;

    @MockitoBean
    private BrokerRepository brokerRepository;

    @MockitoBean
    private AlgotradingRepository algotradingRepository;

    @Test
    void createDefaultsPaperToFalseWhenOmitted() throws Exception {
        BrokerCode brokerCode = Instancio.create(BrokerCode.class);
        String label = Instancio.create(String.class);
        String externalAccountId = Instancio.create(String.class);
        String apiKey = Instancio.create(String.class);
        String apiSecret = Instancio.create(String.class);

        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(brokerCode);

        when(brokerRepository.findByCode(brokerCode)).thenReturn(Optional.of(broker));
        when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker);
        when(brokerClientRepository.save(any(BrokerClientEntity.class))).thenAnswer(invocation -> {
            BrokerClientEntity entity = invocation.getArgument(0);
            entity.setId(CLIENT_ID);
            return entity;
        });
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of());

        mockMvc.perform(post("/accounts")
                        .with(user(principal()))
                        .with(csrf())
                        .param("brokerCode", brokerCode.name())
                        .param("label", label)
                        .param("externalAccountId", externalAccountId)
                        .param("apiKey", apiKey)
                        .param("apiSecret", apiSecret))
                .andExpect(status().isOk())
                .andExpect(view().name("accounts :: accountRows"))
                .andExpect(model().attributeExists("accounts", "brokerCodes"));

        ArgumentCaptor<BrokerClientEntity> captor = ArgumentCaptor.forClass(BrokerClientEntity.class);
        verify(brokerClientRepository).save(captor.capture());

        BrokerClientEntity saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getBrokerId()).isEqualTo(BROKER_ID);
        assertThat(saved.getLabel()).isEqualTo(label);
        assertThat(saved.getExternalAccountId()).isEqualTo(externalAccountId);
        assertThat(saved.isPaper()).isFalse();
    }

    @Test
    void updateBindsPaperTrueAndFalseWithSpringCheckboxMarker() throws Exception {
        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(BrokerCode.BYBIT);
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setId(CLIENT_ID);
        entity.setUserId(USER_ID);
        entity.setBrokerId(BROKER_ID);
        byte[] masterKey = AesGcmCipher.decodeBase64Key("MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=");
        entity.setEncryptedApiKey(AesGcmCipher.encrypt("key-1234", masterKey));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt("secret-5678", masterKey));
        entity.setPaper(false);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(entity));
        when(brokerRepository.findByCode(BrokerCode.BYBIT)).thenReturn(Optional.of(broker));
        when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker);
        when(brokerClientRepository.save(any(BrokerClientEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of());

        mockMvc.perform(post("/accounts/{id}", CLIENT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("brokerCode", BrokerCode.BYBIT.name())
                        .param("label", "Demo")
                        .param("paper", "true")
                        .param("_paper", "on"))
                .andExpect(status().isOk());
        assertThat(entity.isPaper()).isTrue();

        mockMvc.perform(post("/accounts/{id}", CLIENT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("brokerCode", BrokerCode.BYBIT.name())
                        .param("label", "Live")
                        .param("_paper", "on"))
                .andExpect(status().isOk());
        assertThat(entity.isPaper()).isFalse();
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
