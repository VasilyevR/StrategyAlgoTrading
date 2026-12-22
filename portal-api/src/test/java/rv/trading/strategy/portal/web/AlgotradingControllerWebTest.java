package rv.trading.strategy.portal.web;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BotOrchestratorService;
import rv.trading.strategy.portal.service.BrokerClientService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.StrategyService;
import rv.trading.strategy.portal.service.TimeframeService;
import rv.trading.strategy.portal.web.format.PortalFormatHelper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = AlgotradingController.class)
@Import({SecurityConfiguration.class, PortalFormatHelper.class})
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class AlgotradingControllerWebTest {

    private static final long USER_ID = 15L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AlgotradingService algotradingService;

    @MockitoBean
    private BrokerClientService brokerClientService;

    @MockitoBean
    private StrategyService strategyService;

    @MockitoBean
    private InstrumentPairService instrumentPairService;

    @MockitoBean
    private TimeframeService timeframeService;

    @MockitoBean
    private BotOrchestratorService botOrchestratorService;

    @Test
    void rendersBotsPageWithEditControls() throws Exception {
        AlgotradingView bot = new AlgotradingView(
                42L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                new BigDecimal("0.05"), 3,
                AlgotradingStatus.ACTIVE, null, Instant.now(), Instant.now(), null
        );
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of(bot));
        when(botOrchestratorService.findEnabledBotIds(List.of(42L))).thenReturn(Set.of());
        when(brokerClientService.list(USER_ID)).thenReturn(List.of());
        when(strategyService.list(USER_ID)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of());

        mockMvc.perform(get("/bots").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("bots"))
                .andExpect(content().string(containsString("id=\"editBot-42\"")))
                .andExpect(content().string(containsString("/bots/42/parameters")))
                .andExpect(content().string(not(containsString("data-kelly-risk"))));
    }

    @Test
    void rendersCalculateKellyButtonOnlyForRiskPercentBotsWithClosedPositions() throws Exception {
        AlgotradingView riskWithHistory = new AlgotradingView(
                42L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.RISK_PERCENT,
                new BigDecimal("1.0"), 1,
                AlgotradingStatus.ACTIVE, null, Instant.now(), Instant.now(), null
        );
        AlgotradingView fixedWithHistory = new AlgotradingView(
                43L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                new BigDecimal("0.05"), 1,
                AlgotradingStatus.ACTIVE, null, Instant.now(), Instant.now(), null
        );
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of(riskWithHistory, fixedWithHistory));
        when(botOrchestratorService.findEnabledBotIds(List.of(42L, 43L))).thenReturn(Set.of());
        when(algotradingService.findBotIdsWithClosedPositions(List.of(42L))).thenReturn(Set.of(42L));
        when(brokerClientService.list(USER_ID)).thenReturn(List.of());
        when(strategyService.list(USER_ID)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of());

        mockMvc.perform(get("/bots").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-url=\"/bots/42/kelly-risk\"")))
                .andExpect(content().string(not(containsString("data-url=\"/bots/43/kelly-risk\""))));
        verify(algotradingService).findBotIdsWithClosedPositions(List.of(42L));
    }

    @Test
    void returnsKellyRiskJson() throws Exception {
        BotKellyRiskView view = new BotKellyRiskView(
                42L, 24, 13, new BigDecimal("54.17"), new BigDecimal("1.60"),
                new BigDecimal("10.00"), new BigDecimal("2.5"), true, true);
        when(algotradingService.calculateKellyRisk(USER_ID, 42L)).thenReturn(view);

        mockMvc.perform(get("/bots/42/kelly-risk").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algotradingId").value(42))
                .andExpect(jsonPath("$.recommendedRiskPercent").value(2.5))
                .andExpect(jsonPath("$.closedTrades").value(24));
    }

    @Test
    void updatesParametersAndPreservesShowArchived() throws Exception {
        when(algotradingService.list(USER_ID, true)).thenReturn(List.of());
        when(botOrchestratorService.findEnabledBotIds(List.of())).thenReturn(Set.of());
        when(brokerClientService.list(USER_ID)).thenReturn(List.of());
        when(strategyService.list(USER_ID)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of());

        mockMvc.perform(post("/bots/42/parameters")
                        .with(user(principal()))
                        .with(csrf())
                        .param("showArchived", "true")
                        .param("orderVolume", "0.25")
                        .param("leverage", "5"))
                .andExpect(status().isOk())
                .andExpect(view().name("bots :: botRows"))
                .andExpect(model().attribute("showArchived", true));

        verify(algotradingService).updateParameters(
                eq(USER_ID),
                eq(42L),
                eq(new AlgotradingParametersRequest(new BigDecimal("0.25"), 5))
        );
        verify(algotradingService).list(USER_ID, true);
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
