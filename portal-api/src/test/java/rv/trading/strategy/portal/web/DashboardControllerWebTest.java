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
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.TradingEngineDashboardService;
import rv.trading.strategy.portal.web.format.PortalFormatHelper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = DashboardController.class)
@Import({SecurityConfiguration.class, PortalFormatHelper.class})
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class DashboardControllerWebTest {
    private static final long USER_ID = 11L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TradingEngineDashboardService dashboardService;

    @MockitoBean
    private AlgotradingService algotradingService;

    @Test
    void rendersDashboardWithPreservedHtmxTargetsAndFormattedTotalPnl() throws Exception {
        PositionView openPosition = new PositionView(
                2L, 2L, 3L, 4L,
                PositionSide.LONG, PositionStatus.OPEN,
                new BigDecimal("0.01000000"),
                new BigDecimal("50000.00000000"),
                null,
                new BigDecimal("0.00000000"),
                new BigDecimal("0.00000000"),
                "USDT",
                1L,
                Instant.parse("2026-12-15T10:00:00Z"),
                null);
        PositionView closedPosition = new PositionView(
                1L, 2L, 3L, 4L,
                PositionSide.LONG, PositionStatus.CLOSED,
                new BigDecimal("1.00000000"),
                new BigDecimal("50000.00000000"),
                null,
                new BigDecimal("23.13080000"),
                new BigDecimal("0.50000000"),
                "USDT",
                1L,
                Instant.parse("2026-12-15T10:00:00Z"),
                Instant.parse("2026-12-15T11:00:00Z"));

        TradingEngineDashboardService.DashboardData data = new TradingEngineDashboardService.DashboardData(
                List.of(openPosition),
                List.of(closedPosition),
                new PageResponse<>(List.of(), 0, 20, 0, 0),
                new PageResponse<>(List.of(), 0, 20, 0, 0),
                false);

        when(dashboardService.dashboard(USER_ID, null, 0, 20)).thenReturn(data);
        when(algotradingService.list(USER_ID, true)).thenReturn(List.of());

        mockMvc.perform(get("/dashboard").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(containsString("id=\"openPositions\"")))
                .andExpect(content().string(containsString("id=\"closedPositions\"")))
                .andExpect(content().string(containsString("id=\"ordersTable\"")))
                .andExpect(content().string(containsString("id=\"signalsTable\"")))
                .andExpect(content().string(not(containsString("0E-8"))))
                .andExpect(content().string(containsString("23.1308")))
                .andExpect(content().string(containsString("23.13")));
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
