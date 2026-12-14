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
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.request.StrategyFormRequest;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.StrategyService;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = StrategyController.class)
@Import(SecurityConfiguration.class)
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class StrategyControllerTest {
    private static final long USER_ID = 11L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StrategyService strategyService;

    @MockitoBean
    private IndicatorService indicatorService;

    @MockitoBean
    private IndicatorParameterService parameterService;

    @Test
    void createDelegatesFormRequestToStrategyService() throws Exception {
        mockMvc.perform(post("/strategies")
                        .with(user(principal()))
                        .with(csrf())
                        .param("name", "Trend")
                        .param("description", "EMA cross")
                        .param("exitMode", ExitMode.SIGNAL_MARKET.name())
                        .param("indicatorId", "5")
                        .param("alias", "fast")
                        .param("role", IndicatorRole.TRIGGER.name())
                        .param("conditionGroup", "1")
                        .param("params.0.period", "14"))
                .andExpect(status().is3xxRedirection())
                .andExpect(view().name("redirect:/strategies"));

        ArgumentCaptor<StrategyFormRequest> captor = ArgumentCaptor.forClass(StrategyFormRequest.class);
        verify(strategyService).createFromForm(eq(USER_ID), captor.capture());
        assertThat(captor.getValue().name()).isEqualTo("Trend");
        assertThat(captor.getValue().indicatorIds()).containsExactly(5L);
        assertThat(captor.getValue().form().getFirst("params.0.period")).isEqualTo("14");
    }

    @Test
    void updateReturnsConflictWhenFormValidationFails() throws Exception {
        when(strategyService.updateFromForm(eq(USER_ID), eq(7L), any(StrategyFormRequest.class)))
                .thenThrow(new BusinessValidationException(new BusinessViolation(
                        PortalBusinessError.STRATEGY_FORM_ROW_MISMATCH,
                        PortalBusinessError.STRATEGY_FORM_ROW_MISMATCH.messageTemplate())));

        mockMvc.perform(post("/strategies/{id}", 7L)
                        .with(user(principal()))
                        .with(csrf())
                        .header("HX-Request", "true")
                        .param("name", "Trend")
                        .param("exitMode", ExitMode.SIGNAL_MARKET.name())
                        .param("indicatorId", "5"))
                .andExpect(status().isConflict());
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
