package rv.trading.strategy.portal.web.admin;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.BrokerService;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.InstrumentService;
import rv.trading.strategy.portal.service.TimeframeService;
import rv.trading.strategy.portal.service.UserManagementService;
import rv.trading.strategy.portal.web.AdminController;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = {AdminController.class, AdminUserController.class})
@Import(SecurityConfiguration.class)
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class AdminUserControllerWebTest {
    private static final long ADMIN_ID = 17L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserManagementService userManagementService;

    @MockitoBean
    private BrokerService brokerService;

    @MockitoBean
    private InstrumentService instrumentService;

    @MockitoBean
    private InstrumentPairService instrumentPairService;

    @MockitoBean
    private TimeframeService timeframeService;

    @MockitoBean
    private IndicatorService indicatorService;

    @MockitoBean
    private IndicatorParameterService indicatorParameterService;

    @Test
    void administratorsCanCreateUsers() throws Exception {
        String login = Instancio.create(String.class);
        String password = Instancio.create(String.class);

        mockMvc.perform(post("/admin/users")
                        .with(user(adminPrincipal()))
                        .with(csrf())
                        .param("login", login)
                        .param("password", password)
                        .param("role", PortalRole.ROLE_ADMIN.name()))
                .andExpect(status().is3xxRedirection())
                .andExpect(view().name("redirect:/admin"));

        verify(userManagementService).createUser(login, password, PortalRole.ROLE_ADMIN);
    }

    @Test
    void administratorsCanToggleAUsersEnabledStatus() throws Exception {
        long userId = Instancio.create(Long.class);

        mockMvc.perform(post("/admin/users/{id}/toggle-enabled", userId)
                        .with(user(adminPrincipal()))
                        .with(csrf())
                        .param("enabled", "false"))
                .andExpect(status().is3xxRedirection());

        verify(userManagementService).setEnabled(userId, false, ADMIN_ID);
    }

    @Test
    void nonAdministratorsCannotManageUsers() throws Exception {
        mockMvc.perform(post("/admin/users")
                        .with(user("regular-user").roles("USER"))
                        .with(csrf())
                        .param("login", Instancio.create(String.class))
                        .param("password", Instancio.create(String.class)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPageProvidesUserListAndAvailableRoles() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/admin")
                        .with(user("administrator").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin"))
                .andExpect(model().attributeExists("users", "userRoles"));
    }

    private static PortalUserPrincipal adminPrincipal() {
        return new PortalUserPrincipal(ADMIN_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_ADMIN.name())), true);
    }
}
