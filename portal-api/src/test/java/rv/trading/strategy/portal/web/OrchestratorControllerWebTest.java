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
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.BotOrchestratorService;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.TimeframeService;
import rv.trading.strategy.portal.web.format.PortalFormatHelper;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
    private AlgotradingService algotradingService;

    @MockitoBean
    private TimeframeService timeframeService;

    @MockitoBean
    private IndicatorService indicatorService;

    @MockitoBean
    private IndicatorParameterService indicatorParameterService;

    @Test
    void rendersOrchestratorPageWithConditionBuilderAndRulesContainer() throws Exception {
        when(algotradingService.list(USER_ID, false)).thenReturn(List.of());
        when(timeframeService.list()).thenReturn(List.of(
                new TimeframeView(1L, TimeframeCode.M1, 60),
                new TimeframeView(2L, TimeframeCode.M15, 900)
        ));
        when(indicatorService.list()).thenReturn(List.of(
                new IndicatorView(10L, IndicatorCode.MACD, "MACD", "MACD")
        ));
        when(indicatorParameterService.listForIndicator(10L)).thenReturn(List.of());
        when(orchestratorService.listRules(USER_ID)).thenReturn(List.of());

        mockMvc.perform(get("/orchestrator").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("orchestrator"))
                .andExpect(content().string(containsString("id=\"newConditionRows\"")))
                .andExpect(content().string(containsString("conditions[0].conditionGroup")))
                .andExpect(content().string(containsString("id=\"orchestratorRules\"")));
    }

    @Test
    void submitsRuleAndRendersRuleCardsFragment() throws Exception {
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
                .andExpect(view().name("orchestrator :: ruleCards"));

        verify(orchestratorService).create(eq(USER_ID), any());
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
