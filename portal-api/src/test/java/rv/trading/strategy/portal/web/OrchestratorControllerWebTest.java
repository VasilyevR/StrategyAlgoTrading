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
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.view.BotOrchestratorConditionView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorRuleView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorTemplateView;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.mapper.BotOrchestratorMapper;
import rv.trading.strategy.portal.mapper.InstrumentPairMapper;
import rv.trading.strategy.portal.mapper.TimeframeMapper;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BotOrchestratorService;
import rv.trading.strategy.portal.service.BotOrchestratorTemplateService;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.TimeframeService;
import rv.trading.strategy.portal.web.format.PortalFormatHelper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = OrchestratorController.class)
@Import({SecurityConfiguration.class, PortalFormatHelper.class})
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class OrchestratorControllerWebTest {

    private static final long USER_ID = 11L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BotOrchestratorService orchestratorService;

    @MockitoBean
    private BotOrchestratorTemplateService templateService;

    @MockitoBean
    private AlgotradingService algotradingService;

    @MockitoBean
    private TimeframeService timeframeService;

    @MockitoBean
    private InstrumentPairService instrumentPairService;

    @MockitoBean
    private IndicatorService indicatorService;

    @MockitoBean
    private IndicatorParameterService indicatorParameterService;

    @MockitoBean
    private BotOrchestratorMapper botOrchestratorMapper;

    @MockitoBean
    private InstrumentPairMapper instrumentPairMapper;

    @MockitoBean
    private TimeframeMapper timeframeMapper;

    @Test
    void rendersOrchestratorPageWithConditionBuilderAndRulesContainer() throws Exception {
        AlgotradingView bot = new AlgotradingView(
                42L, 1L, 2L, 900L, 2L, DirectionMode.BOTH, SizingMode.FIXED_VOLUME,
                BigDecimal.ONE, 1, AlgotradingStatus.STOPPED, null, Instant.now(), Instant.now(), null);
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of(bot));
        when(instrumentPairService.list()).thenReturn(List.of(pair(900L, "BTCUSDT")));
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(instrumentPairMapper.toLabelsById(List.of(pair(900L, "BTCUSDT"))))
                .thenReturn(Map.of(900L, "BTCUSDT"));
        when(timeframeMapper.toLabelsById(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900))))
                .thenReturn(Map.of(1L, "M1", 2L, "M15"));
        when(botOrchestratorMapper.toBotLabels(any(), any(), any()))
                .thenReturn(Map.of(42L, "Bot #42 (BTCUSDT, M15)"));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of(
                new IndicatorParameterView(1L, 10L, "fastPeriod", IndicatorParameterDataType.INT, "12", null, null),
                new IndicatorParameterView(2L, 10L, "mode", IndicatorParameterDataType.STRING, "TREND",
                        List.of("TREND", "CONTRARIAN_EXTREME"), null)
        ));
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of(sampleRuleView()));
        when(templateService.listTemplates(USER_ID, false)).thenReturn(List.of(sampleTemplateView()));

        String html = mockMvc.perform(get("/orchestrator").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator"))
                .andExpect(model().attributeExists("timeframes", "indicators", "metricsByIndicatorId", "paramsByIndicatorId"))
                .andExpect(content().string(containsString("id=\"newConditionRows\"")))
                .andExpect(content().string(containsString("conditions[0].conditionGroup")))
                .andExpect(content().string(containsString("id=\"orchestratorRules\"")))
                .andExpect(content().string(containsString("id=\"editRule-500\"")))
                .andExpect(content().string(containsString("id=\"orchestratorTemplates\"")))
                .andExpect(content().string(containsString("id=\"attachTemplateSelect\"")))
                .andExpect(content().string(containsString("value=\"42\"")))
                .andExpect(content().string(containsString("data-timeframe-id=\"2\">Bot #42 (BTCUSDT, M15)</option>")))
                .andExpect(content().string(containsString("id=\"editTemplate-700\"")))
                .andExpect(content().string(not(containsString("name=\"publicTemplate\""))))
                .andExpect(content().string(containsString("conditions[0].leftParams[fastPeriod]")))
                .andExpect(content().string(not(containsString("0E-8"))))
                .andExpect(content().string(not(containsString("hx-swap-oob"))))
                .andExpect(content().string(containsString("col-md-2 cond-right-indicator-group")))
                .andExpect(content().string(containsString("data-remove-condition")))
                .andExpect(content().string(containsString("name=\"conditions[0].leftParams[mode]\"")))
                .andExpect(content().string(containsString("<option value=\"CONTRARIAN_EXTREME\" selected=\"selected\">CONTRARIAN_EXTREME</option>")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        int firstIndex = html.indexOf("id=\"orchestratorTemplateForm\"");
        assertThat(firstIndex).isNotNegative();
        assertThat(html.indexOf("id=\"orchestratorTemplateForm\"", firstIndex + 1)).isEqualTo(-1);
    }

    @Test
    void rendersObserverTimeframeModeAndActionTypeBadgesOnRuleAndTemplateCards() throws Exception {
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        BotOrchestratorConditionView stepUp = new BotOrchestratorConditionView(
                1L, 10L, IndicatorCode.MACD, Map.of(), "macd",
                ComparisonOperator.GT, OrchestratorRightOperandType.THRESHOLD, BigDecimal.ONE,
                null, null, Map.of(), null, 0, 1, OrchestratorActionType.STEP_UP
        );
        BotOrchestratorConditionView pause = new BotOrchestratorConditionView(
                2L, 10L, IndicatorCode.MACD, Map.of(), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD, BigDecimal.ZERO,
                null, null, Map.of(), null, 1, 1, OrchestratorActionType.PAUSE
        );
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of(new BotOrchestratorRuleView(
                500L, 42L, "BTCUSDT", TimeframeCode.M1, true,
                OrchestratorMode.STEP_LADDER, 2L, TimeframeCode.M15,
                List.of(TimeframeCode.M1, TimeframeCode.M15), List.of(1L, 2L),
                List.of(stepUp, pause), Instant.now(), Instant.now()
        )));
        when(templateService.listTemplates(USER_ID, false)).thenReturn(List.of(new BotOrchestratorTemplateView(
                701L, USER_ID, "Ladder template", null, OrchestratorMode.STEP_LADDER, 2L, TimeframeCode.M15,
                false, true, List.of(stepUp)
        )));

        mockMvc.perform(get("/orchestrator").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"orchestratorRuleForm\"")))
                .andExpect(content().string(containsString("name=\"observerTimeframeId\"")))
                .andExpect(content().string(containsString("name=\"conditions[0].actionType\"")))
                .andExpect(content().string(containsString("Observer: M15")))
                .andExpect(content().string(containsString(">STEP_LADDER</span>")))
                .andExpect(content().string(containsString(">STEP_UP</span>")))
                .andExpect(content().string(containsString(">PAUSE</span>")));
    }

    @Test
    void rendersTemplateVisibilitySelectorForAdmin() throws Exception {
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of());
        when(instrumentPairService.list()).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of());
        when(indicatorService.list()).thenReturn(List.of());
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of());
        when(templateService.listTemplates(USER_ID, true)).thenReturn(List.of(sampleTemplateView()));

        mockMvc.perform(get("/orchestrator").with(user(adminPrincipal())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"publicTemplate\"")))
                .andExpect(content().string(containsString("<option value=\"false\" selected=\"selected\">Private</option>")))
                .andExpect(content().string(containsString("<option value=\"true\">Public</option>")));
    }

    @Test
    void attachesTemplateToBotAndRendersRuleCardsFragment() throws Exception {
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of());
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of(sampleRuleView()));

        mockMvc.perform(post("/orchestrator/from-template")
                        .with(user(principal()))
                        .with(csrf())
                        .param("templateId", "700")
                        .param("algotradingId", "1")
                        .param("enabled", "true")
                        .param("timeframeIds", "1", "2"))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: ruleCards"))
                .andExpect(content().string(containsString("id=\"editRule-500\"")));

        verify(orchestratorService).createFromTemplate(eq(USER_ID), any());
    }

    @Test
    void attachesTemplateWithEnabledOmittedWithoutBindingFailure() throws Exception {
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of());
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of(sampleRuleView()));

        mockMvc.perform(post("/orchestrator/from-template")
                        .with(user(principal()))
                        .with(csrf())
                        .param("templateId", "700")
                        .param("algotradingId", "1")
                        .param("timeframeIds", "1", "2"))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: ruleCards"));

        verify(orchestratorService).createFromTemplate(eq(USER_ID), any());
    }

    @Test
    void createsUpdatesAndDeletesTemplateWithOobSelectRefresh() throws Exception {
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of());
        when(templateService.listTemplates(USER_ID, false)).thenReturn(List.of(sampleTemplateView()));

        mockMvc.perform(post("/orchestrator/templates")
                        .with(user(principal()))
                        .with(csrf())
                        .param("name", "MACD Filter")
                        .param("conditions[0].conditionGroup", "1")
                        .param("conditions[0].leftIndicatorId", "10")
                        .param("conditions[0].leftMetricKey", "macd")
                        .param("conditions[0].operator", "LT")
                        .param("conditions[0].rightOperandType", "THRESHOLD")
                        .param("conditions[0].rightThreshold", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: templateSectionWithOob"))
                .andExpect(content().string(containsString("hx-swap-oob=\"outerHTML\"")))
                .andExpect(content().string(containsString("id=\"global-error\" class=\"d-none\" hx-swap-oob=\"outerHTML\"")))
                .andExpect(content().string(containsString("MACD Filter")));
        verify(templateService).create(eq(USER_ID), eq(false), any());

        mockMvc.perform(post("/orchestrator/templates/700")
                        .with(user(principal()))
                        .with(csrf())
                        .param("name", "MACD Filter Updated")
                        .param("conditions[0].conditionGroup", "1")
                        .param("conditions[0].leftIndicatorId", "10")
                        .param("conditions[0].leftMetricKey", "macd")
                        .param("conditions[0].operator", "GT")
                        .param("conditions[0].rightOperandType", "THRESHOLD")
                        .param("conditions[0].rightThreshold", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: templateSectionWithOob"));
        verify(templateService).update(eq(USER_ID), eq(false), eq(700L), any());

        mockMvc.perform(post("/orchestrator/templates/700/delete")
                        .with(user(principal()))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: templateSectionWithOob"));
        verify(templateService).delete(USER_ID, false, 700L);
    }

    @Test
    void submitsRuleAndRendersRuleCardsFragment() throws Exception {
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of());
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of());

        mockMvc.perform(post("/orchestrator")
                        .with(user(principal()))
                        .with(csrf())
                        .param("algotradingId", "1")
                        .param("enabled", "true")
                        .param("timeframeIds", "1", "2")
                        .param("conditions[0].conditionGroup", "2")
                        .param("conditions[0].leftIndicatorId", "10")
                        .param("conditions[0].leftMetricKey", "macd")
                        .param("conditions[0].operator", "LT")
                        .param("conditions[0].rightOperandType", "THRESHOLD")
                        .param("conditions[0].rightThreshold", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: ruleCards"))
                .andExpect(model().attributeExists("timeframes", "indicators", "metricsByIndicatorId", "paramsByIndicatorId"));

        verify(orchestratorService).create(eq(USER_ID), any());
    }

    @Test
    void updatesRuleAndRendersPrePopulatedRuleCardsFragment() throws Exception {
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of(
                new IndicatorParameterView(1L, 10L, "fastPeriod", IndicatorParameterDataType.INT, "12", null, null),
                new IndicatorParameterView(2L, 10L, "mode", IndicatorParameterDataType.STRING, "TREND",
                        List.of("TREND", "CONTRARIAN_EXTREME"), null)
        ));
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of(sampleRuleView()));

        mockMvc.perform(post("/orchestrator/500")
                        .with(user(principal()))
                        .with(csrf())
                        .param("algotradingId", "1")
                        .param("enabled", "true")
                        .param("timeframeIds", "1", "2")
                        .param("conditions[0].conditionGroup", "1")
                        .param("conditions[0].leftIndicatorId", "10")
                        .param("conditions[0].leftMetricKey", "macd")
                        .param("conditions[0].operator", "LT")
                        .param("conditions[0].rightOperandType", "THRESHOLD")
                        .param("conditions[0].rightThreshold", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator :: ruleCards"))
                .andExpect(model().attributeExists("timeframes", "indicators", "metricsByIndicatorId", "paramsByIndicatorId"))
                .andExpect(content().string(containsString("id=\"editRule-500\"")))
                .andExpect(content().string(containsString("value=\"14\"")))
                .andExpect(content().string(not(containsString("0E-8"))))
                .andExpect(content().string(containsString("col-md-2 cond-right-indicator-group")));

        verify(orchestratorService).update(eq(USER_ID), eq(500L), any());
    }

    private static BotOrchestratorRuleView sampleRuleView() {
        BotOrchestratorConditionView cond = new BotOrchestratorConditionView(
                1L, 10L, IndicatorCode.MACD, Map.of("fastPeriod", 14, "mode", "CONTRARIAN_EXTREME"), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD, new BigDecimal("0.00000000"),
                null, null, Map.of(), null, 0, 1, OrchestratorActionType.ACTIVATE
        );
        return new BotOrchestratorRuleView(
                500L, 1L, "BTCUSDT", TimeframeCode.M1, true,
                OrchestratorMode.PRIORITY_STICKY, null, null,
                List.of(TimeframeCode.M15, TimeframeCode.M1),
                List.of(2L, 1L),
                List.of(cond),
                Instant.now(), Instant.now()
        );
    }

    private static InstrumentPairView pair(long id, String symbol) {
        return new InstrumentPairView(id, 1L, 1L, 2L, symbol, null, null, null,
                BigDecimal.ONE, BigDecimal.ONE, null, null, null, null, true);
    }

    private static BotOrchestratorTemplateView sampleTemplateView() {
        BotOrchestratorConditionView cond = new BotOrchestratorConditionView(
                1L, 10L, IndicatorCode.MACD, Map.of("fastPeriod", 14), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD, BigDecimal.ZERO,
                null, null, Map.of(), null, 0, 1, OrchestratorActionType.ACTIVATE
        );
        return new BotOrchestratorTemplateView(700L, USER_ID, "MACD Filter", null,
                OrchestratorMode.PRIORITY_STICKY, null, null, false, true, List.of(cond));
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }

    private static PortalUserPrincipal adminPrincipal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_ADMIN.name())), true);
    }
}
