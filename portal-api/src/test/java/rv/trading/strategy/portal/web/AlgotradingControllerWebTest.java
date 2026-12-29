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
import org.instancio.Select;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.mapper.BrokerClientMapper;
import rv.trading.strategy.portal.mapper.InstrumentPairMapper;
import rv.trading.strategy.portal.mapper.StrategyMapper;
import rv.trading.strategy.portal.mapper.TimeframeMapper;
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
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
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

    @MockitoBean
    private BrokerClientMapper brokerClientMapper;

    @MockitoBean
    private StrategyMapper strategyMapper;

    @MockitoBean
    private InstrumentPairMapper instrumentPairMapper;

    @MockitoBean
    private TimeframeMapper timeframeMapper;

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
                .andExpect(content().string(containsString("id=\"backtestPanelContainer\"")))
                .andExpect(content().string(containsString("hx-get=\"/bots/42/backtest\"")))
                .andExpect(content().string(containsString(">#1</div>")))
                .andExpect(content().string(containsString(">#2</div>")))
                .andExpect(content().string(containsString("<td class=\"text-nowrap\">#3</td>")))
                .andExpect(content().string(containsString("<span>#4</span>")))
                .andExpect(content().string(not(containsString("data-kelly-risk"))));
    }

    @Test
    void rendersHumanReadableAccountPairAndTimeframeLabelsInBotRows() throws Exception {
        AlgotradingView bot = Instancio.of(AlgotradingView.class)
                .set(Select.field(AlgotradingView.class, "id"), 42L)
                .set(Select.field(AlgotradingView.class, "brokerClientId"), 1L)
                .set(Select.field(AlgotradingView.class, "strategyId"), 2L)
                .set(Select.field(AlgotradingView.class, "instrumentPairId"), 3L)
                .set(Select.field(AlgotradingView.class, "timeframeId"), 4L)
                .set(Select.field(AlgotradingView.class, "status"), AlgotradingStatus.STOPPED)
                .create();
        BrokerClientView account = Instancio.of(BrokerClientView.class)
                .set(Select.field(BrokerClientView.class, "id"), 1L)
                .set(Select.field(BrokerClientView.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(BrokerClientView.class, "brokerName"), "Bybit")
                .set(Select.field(BrokerClientView.class, "label"), "Main account")
                .create();
        StrategyView strategy = Instancio.of(StrategyView.class)
                .set(Select.field(StrategyView.class, "id"), 2L)
                .set(Select.field(StrategyView.class, "name"), "Dual SMA Crossover")
                .create();
        InstrumentPairView pair = Instancio.of(InstrumentPairView.class)
                .set(Select.field(InstrumentPairView.class, "id"), 3L)
                .set(Select.field(InstrumentPairView.class, "symbol"), "BTCUSDT")
                .set(Select.field(InstrumentPairView.class, "active"), false)
                .create();
        TimeframeView timeframe = Instancio.of(TimeframeView.class)
                .set(Select.field(TimeframeView.class, "id"), 4L)
                .set(Select.field(TimeframeView.class, "code"), TimeframeCode.H1)
                .create();
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of(bot));
        when(botOrchestratorService.findEnabledBotIds(List.of(42L))).thenReturn(Set.of());
        when(brokerClientService.list(USER_ID)).thenReturn(List.of(account));
        when(strategyService.list(USER_ID)).thenReturn(List.of(strategy));
        when(instrumentPairService.list()).thenReturn(List.of(pair));
        when(timeframeService.list()).thenReturn(List.of(timeframe));
        when(brokerClientMapper.toAccountLabels(List.of(account))).thenReturn(Map.of(1L, "Bybit · Main account"));
        when(strategyMapper.toLabelsById(List.of(strategy))).thenReturn(Map.of(2L, "Dual SMA Crossover"));
        when(instrumentPairMapper.toLabelsById(List.of(pair))).thenReturn(Map.of(3L, "BTCUSDT"));
        when(timeframeMapper.toLabelsById(List.of(timeframe))).thenReturn(Map.of(4L, "H1"));

        mockMvc.perform(get("/bots").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bybit · Main account")))
                .andExpect(content().string(containsString("Dual SMA Crossover")))
                .andExpect(content().string(containsString("<td class=\"text-nowrap\">BTCUSDT</td>")))
                .andExpect(content().string(containsString("<span>H1</span>")))
                .andExpect(content().string(not(containsString(">#1</div>"))))
                .andExpect(content().string(not(containsString(">#2</div>"))))
                .andExpect(content().string(not(containsString("<td class=\"text-nowrap\">#3</td>"))))
                .andExpect(content().string(not(containsString("<span>#4</span>"))))
                .andExpect(content().string(not(containsString("<option value=\"3\">BTCUSDT</option>"))));
    }

    @Test
    void omitsBacktestButtonForArchivedBots() throws Exception {
        AlgotradingView activeBot = new AlgotradingView(
                42L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                new BigDecimal("0.05"), 1,
                AlgotradingStatus.ACTIVE, null, Instant.now(), Instant.now(), null
        );
        AlgotradingView archivedBot = new AlgotradingView(
                99L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                new BigDecimal("0.05"), 1,
                AlgotradingStatus.ARCHIVED, null, Instant.now(), Instant.now(), Instant.now()
        );
        when(algotradingService.list(USER_ID, true)).thenReturn(List.of(activeBot, archivedBot));
        when(botOrchestratorService.findEnabledBotIds(List.of(42L, 99L))).thenReturn(Set.of());
        when(brokerClientService.list(USER_ID)).thenReturn(List.of());
        when(strategyService.list(USER_ID)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of());

        mockMvc.perform(get("/bots").param("showArchived", "true").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("hx-get=\"/bots/42/backtest\"")))
                .andExpect(content().string(not(containsString("hx-get=\"/bots/99/backtest\""))));
    }

    @Test
    void rendersCalculateKellyButtonForBotsWithClosedPositionsAndHidesItForFixedVolume() throws Exception {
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
        AlgotradingView riskWithoutHistory = new AlgotradingView(
                44L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.RISK_PERCENT,
                new BigDecimal("1.0"), 1,
                AlgotradingStatus.ACTIVE, null, Instant.now(), Instant.now(), null
        );
        when(algotradingService.list(USER_ID, false))
                .thenReturn(List.of(riskWithHistory, fixedWithHistory, riskWithoutHistory));
        when(botOrchestratorService.findEnabledBotIds(List.of(42L, 43L, 44L))).thenReturn(Set.of());
        when(algotradingService.findBotIdsWithClosedPositions(List.of(42L, 43L, 44L)))
                .thenReturn(Set.of(42L, 43L));
        when(brokerClientService.list(USER_ID)).thenReturn(List.of());
        when(strategyService.list(USER_ID)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of());

        String html = mockMvc.perform(get("/bots").with(user(principal())))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        int bot42Start = html.indexOf("id=\"editBot-42\"");
        int bot43Start = html.indexOf("id=\"editBot-43\"");
        int bot44Start = html.indexOf("id=\"editBot-44\"");

        String bot42Section = html.substring(bot42Start, bot43Start);
        String bot43Section = html.substring(bot43Start, bot44Start);
        String bot44Section = html.substring(bot44Start);

        assertThat(bot42Section)
                .contains("data-url=\"/bots/42/kelly-risk\"")
                .containsPattern("class=\"[^\"]*gap-2\"\\s+data-kelly-container");
        assertThat(bot43Section)
                .contains("data-url=\"/bots/43/kelly-risk\"")
                .containsPattern("class=\"[^\"]*d-none\"\\s+data-kelly-container");
        assertThat(bot44Section)
                .doesNotContain("data-kelly-risk");

        verify(algotradingService).findBotIdsWithClosedPositions(List.of(42L, 43L, 44L));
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
                        .param("sizingMode", "RISK_PERCENT")
                        .param("leverage", "5")
                        .param("timeframeId", "9"))
                .andExpect(status().isOk())
                .andExpect(view().name("bots :: botRows"))
                .andExpect(model().attribute("showArchived", true));

        verify(algotradingService).updateParameters(
                eq(USER_ID),
                eq(42L),
                eq(new AlgotradingParametersRequest(new BigDecimal("0.25"), 5, SizingMode.RISK_PERCENT, 9L))
        );
        verify(algotradingService).list(USER_ID, true);
    }

    @Test
    void rendersTimeframeSelectEnabledForStoppedAndDisabledForActiveBots() throws Exception {
        AlgotradingView stoppedBot = new AlgotradingView(
                42L, 1L, 2L, 3L, 4L,
                DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                new BigDecimal("0.05"), 1,
                AlgotradingStatus.STOPPED, null, Instant.now(), Instant.now(), null
        );
        AlgotradingView activeBot = new AlgotradingView(
                43L, 1L, 2L, 3L, 9L,
                DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                new BigDecimal("0.05"), 1,
                AlgotradingStatus.ACTIVE, null, Instant.now(), Instant.now(), null
        );
        TimeframeView m5 = new TimeframeView(4L, TimeframeCode.M5, 300);
        TimeframeView h1 = new TimeframeView(9L, TimeframeCode.H1, 3600);
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of(stoppedBot, activeBot));
        when(botOrchestratorService.findEnabledBotIds(List.of(42L, 43L))).thenReturn(Set.of());
        when(brokerClientService.list(USER_ID)).thenReturn(List.of());
        when(strategyService.list(USER_ID)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of(m5, h1));

        String html = mockMvc.perform(get("/bots").with(user(principal())))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        int bot42Start = html.indexOf("id=\"editBot-42\"");
        int bot43Start = html.indexOf("id=\"editBot-43\"");
        String bot42Section = html.substring(bot42Start, bot43Start);
        String bot43Section = html.substring(bot43Start);

        assertThat(bot42Section)
                .contains("name=\"timeframeId\"")
                .doesNotContain("disabled=\"disabled\"")
                .doesNotContain("Stop bot to change timeframe")
                .contains("<option value=\"4\" selected=\"selected\">M5</option>");
        assertThat(bot43Section)
                .contains("name=\"timeframeId\"")
                .contains("disabled=\"disabled\"")
                .contains("title=\"Stop bot to change timeframe\"")
                .contains("<option value=\"9\" selected=\"selected\">H1</option>");
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
