package rv.trading.strategy.portal.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.web.internal.InternalSubscriptionController;
import rv.trading.strategy.portal.web.config.WebMvcConfiguration;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = InternalSubscriptionController.class)
@Import({SecurityConfiguration.class, WebMvcConfiguration.class})
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class PortalSecurityWebTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AlgotradingService algotradingService;

    @Test
    void rejectsMissingAndInvalidInternalTokens() throws Exception {
        mockMvc.perform(get(InternalApiPaths.SUBSCRIPTIONS))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(InternalApiPaths.SUBSCRIPTIONS)
                        .header(InternalApiHeaders.INTERNAL_TOKEN, "invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsValidInternalToken() throws Exception {
        org.mockito.Mockito.when(algotradingService.activeSubscriptions()).thenReturn(List.of());

        mockMvc.perform(get(InternalApiPaths.SUBSCRIPTIONS)
                        .header(InternalApiHeaders.INTERNAL_TOKEN, "test-internal-token"))
                .andExpect(status().isOk());

        verify(algotradingService).activeSubscriptions();
    }

    @Test
    void restrictsAdminRoutesToAdministrators() throws Exception {
        mockMvc.perform(get("/admin").with(user("user").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void redirectsUnauthenticatedDashboardRequestsToLogin() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "/login"));
    }

    @Test
    void rendersLoginView() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/webjars/bootstrap/css/bootstrap.min.css")));
    }

    @Test
    void permitsUnauthenticatedAccessToBootstrapWebjars() throws Exception {
        mockMvc.perform(get("/webjars/bootstrap/css/bootstrap.min.css"))
                .andExpect(status().isOk());
    }
}
