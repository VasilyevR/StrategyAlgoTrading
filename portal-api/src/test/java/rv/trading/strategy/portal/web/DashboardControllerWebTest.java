package rv.trading.strategy.portal.web;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.OrderStatus;
import rv.trading.strategy.contracts.enums.OrderType;
import rv.trading.strategy.portal.dto.dashboard.AccountMode;
import rv.trading.strategy.portal.dto.dashboard.BrokerOption;
import rv.trading.strategy.portal.dto.dashboard.ClientDisplay;
import rv.trading.strategy.portal.dto.dashboard.CurrencyPnlSummary;
import rv.trading.strategy.portal.dto.dashboard.DashboardData;
import rv.trading.strategy.portal.dto.dashboard.DashboardOrdersData;
import rv.trading.strategy.portal.dto.dashboard.DashboardPositionsData;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.service.TradingEngineDashboardService;
import rv.trading.strategy.portal.web.format.PortalFormatHelper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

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

        DashboardData data = new DashboardData(
                List.of(openPosition),
                List.of(closedPosition),
                new PageResponse<>(List.of(), 0, 20, 0, 0),
                new PageResponse<>(List.of(), 0, 20, 0, 0),
                false,
                AccountMode.REAL,
                true,
                true,
                List.of(new BrokerOption(BrokerCode.BYBIT, "Bybit")),
                BrokerCode.BYBIT,
                List.of(2L),
                null,
                List.of(
                        new CurrencyPnlSummary("USD", 1L, new BigDecimal("10.50000000"), new BigDecimal("0.25000000")),
                        new CurrencyPnlSummary("USDT", 1L, new BigDecimal("23.13080000"), new BigDecimal("0.50000000"))
                ),
                Map.of(2L, new ClientDisplay("Main", "Bybit")),
                Map.of(3L, "BTCUSDT"));

        when(dashboardService.dashboard(USER_ID, null, 0, 20, null, null)).thenReturn(data);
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
                .andExpect(content().string(containsString("10.5")))
                .andExpect(content().string(containsString("mode=REAL")))
                .andExpect(content().string(containsString("mode=DEMO")))
                .andExpect(content().string(not(containsString("mode=ALL"))))
                .andExpect(content().string(containsString("All brokers")))
                .andExpect(content().string(containsString("Bybit")))
                .andExpect(content().string(not(containsString("Interactive Brokers"))))
                .andExpect(content().string(containsString("Bybit · Main")))
                .andExpect(content().string(containsString("<td class=\"text-nowrap\">BTCUSDT</td>")));
    }

    @Test
    void preservesModeAndBrokerInHtmxOrdersPagination() throws Exception {
        PageResponse<OrderView> orders = new PageResponse<>(List.of(), 1, 20, 45, 3);
        DashboardOrdersData ordersData = new DashboardOrdersData(
                orders,
                AccountMode.DEMO,
                BrokerCode.BITFINEX,
                Map.of(5L, new ClientDisplay("Paper", "Bitfinex")),
                Map.of());

        when(dashboardService.orders(USER_ID, 1, 20, AccountMode.DEMO, BrokerCode.BITFINEX))
                .thenReturn(ordersData);

        mockMvc.perform(get("/dashboard/orders")
                        .param("page", "1")
                        .param("mode", "demo")
                        .param("broker", "bitfinex")
                        .with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard :: ordersTable"))
                .andExpect(content().string(containsString("/dashboard/orders?page=0&amp;mode=DEMO&amp;broker=BITFINEX")))
                .andExpect(content().string(containsString("/dashboard/orders?page=2&amp;mode=DEMO&amp;broker=BITFINEX")));
    }

    @Test
    void rendersReadablePairNameInHtmxOrderHistoryFragment() throws Exception {
        OrderView order = Instancio.of(OrderView.class)
                .set(Select.field(OrderView.class, "id"), 7L)
                .set(Select.field(OrderView.class, "brokerClientId"), 5L)
                .set(Select.field(OrderView.class, "instrumentPairId"), 3L)
                .set(Select.field(OrderView.class, "side"), OrderSide.BUY)
                .set(Select.field(OrderView.class, "orderType"), OrderType.MARKET)
                .set(Select.field(OrderView.class, "status"), OrderStatus.FILLED)
                .set(Select.field(OrderView.class, "quantity"), BigDecimal.ONE)
                .set(Select.field(OrderView.class, "createdAt"), Instant.parse("2026-12-15T10:00:00Z"))
                .create();
        DashboardOrdersData ordersData = new DashboardOrdersData(
                new PageResponse<>(List.of(order), 0, 20, 1, 1),
                AccountMode.REAL,
                BrokerCode.BYBIT,
                Map.of(5L, new ClientDisplay("Main", "Bybit")),
                Map.of(3L, "BTCUSDT"));
        when(dashboardService.orders(USER_ID, 0, 20, null, null)).thenReturn(ordersData);

        mockMvc.perform(get("/dashboard/orders").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard :: ordersTable"))
                .andExpect(content().string(containsString("<td class=\"text-nowrap\">BTCUSDT</td>")))
                .andExpect(content().string(not(containsString("<td class=\"num-col\">3</td>"))));
    }

    @Test
    void rendersResolvedPairAndFallbackInHtmxClosedPositionsFragment() throws Exception {
        PositionView resolved = position(3L, 11L);
        PositionView missing = position(999L, 12L);
        DashboardPositionsData positionsData = new DashboardPositionsData(
                List.of(resolved, missing),
                AccountMode.REAL,
                BrokerCode.BYBIT,
                Map.of(11L, new ClientDisplay("Primary", "Bybit"), 12L, new ClientDisplay("Missing", "Bybit")),
                Map.of(3L, "ETHUSDT"));
        when(dashboardService.positions(USER_ID, PositionStatus.CLOSED, null, null)).thenReturn(positionsData);

        mockMvc.perform(get("/dashboard/positions").param("status", "CLOSED").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard :: positionsTable"))
                .andExpect(content().string(containsString("<td class=\"text-nowrap\">ETHUSDT</td>")))
                .andExpect(content().string(containsString("<td class=\"text-nowrap\">#999</td>")))
                .andExpect(content().string(not(containsString("<td class=\"num-col\">999</td>"))));
    }

    @Test
    void rendersInfoAlertWhenActiveModeHasNoConnectedAccounts() throws Exception {
        DashboardData data = new DashboardData(
                List.of(),
                List.of(),
                new PageResponse<>(List.of(), 0, 20, 0, 0),
                new PageResponse<>(List.of(), 0, 20, 0, 0),
                false,
                AccountMode.REAL,
                false,
                true,
                List.of(),
                null,
                List.of(),
                null,
                List.of(),
                Map.of(),
                Map.of());

        when(dashboardService.dashboard(USER_ID, null, 0, 20, AccountMode.REAL, null)).thenReturn(data);
        when(algotradingService.list(USER_ID, true)).thenReturn(List.of());

        mockMvc.perform(get("/dashboard").param("mode", "REAL").with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No real broker accounts connected yet.")));
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }

    private static PositionView position(long pairId, long clientId) {
        return new PositionView(
                pairId, clientId, pairId, null,
                PositionSide.LONG, PositionStatus.CLOSED,
                BigDecimal.ONE, BigDecimal.valueOf(100), null,
                BigDecimal.ZERO, BigDecimal.ZERO, "USDT", 1L,
                Instant.parse("2026-12-15T10:00:00Z"), Instant.parse("2026-12-15T11:00:00Z"));
    }
}
