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
import rv.trading.strategy.contracts.dto.internal.BacktestOrchestratorSwitchView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestTimeframeSummary;
import rv.trading.strategy.contracts.dto.internal.BacktestTradeView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.backtest.BotBacktestContext;
import rv.trading.strategy.portal.dto.backtest.BotBacktestForm;
import rv.trading.strategy.portal.dto.backtest.BotBacktestResult;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.BotBacktestService;
import rv.trading.strategy.portal.web.format.PortalFormatHelper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(controllers = BotBacktestController.class)
@Import({SecurityConfiguration.class, PortalFormatHelper.class})
@TestPropertySource(properties = "services.internal-token=test-internal-token")
class BotBacktestControllerWebTest {

    private static final long USER_ID = 15L;

    private static final long BOT_ID = 42L;

    private static final LocalDate DEFAULT_FROM_DATE = LocalDate.of(2026, 5, 16);

    private static final LocalDate DEFAULT_TO_DATE = LocalDate.of(2026, 6, 15);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BotBacktestService botBacktestService;

    @Test
    void rendersBacktestPanelWithDefaults() throws Exception {
        BotBacktestForm defaults = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        BotBacktestContext context = new BotBacktestContext(
                BOT_ID,
                "BTCUSDT",
                "Dual SMA",
                "Bybit",
                TimeframeCode.M15,
                true,
                defaults
        );
        when(botBacktestService.loadContext(USER_ID, BOT_ID)).thenReturn(context);

        mockMvc.perform(get("/bots/{id}/backtest", BOT_ID).with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestPanel"))
                .andExpect(content().string(containsString("Bot #42")))
                .andExpect(content().string(containsString("BTCUSDT")))
                .andExpect(content().string(containsString("Dual SMA")))
                .andExpect(content().string(containsString("Orchestrated")))
                .andExpect(content().string(containsString("id=\"backtestDateRange\"")))
                .andExpect(content().string(containsString("data-max-date=\"2026-06-15\"")))
                .andExpect(content().string(containsString("name=\"fromDate\" value=\"2026-05-16\"")))
                .andExpect(content().string(containsString("name=\"toDate\" value=\"2026-06-15\"")))
                .andExpect(content().string(containsString("value=\"1000\"")))
                .andExpect(content().string(containsString("value=\"0.055\"")))
                .andExpect(content().string(containsString("value=\"0.02\"")))
                .andExpect(content().string(not(containsString("name=\"periodDays\""))))
                .andExpect(content().string(not(containsString("name=\"tickMode\""))))
                .andExpect(content().string(not(containsString("OHLC_4_TICKS"))));
    }

    @Test
    void rendersBacktestResultsWithCachedBadgeInfinityProfitFactorAndTables() throws Exception {
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        BacktestTimeframeSummary summary = new BacktestTimeframeSummary(
                TimeframeCode.M15,
                2,
                2,
                new BigDecimal("100.00"),
                new BigDecimal("125.50"),
                new BigDecimal("2.10")
        );
        BacktestOrchestratorSwitchView sw = new BacktestOrchestratorSwitchView(
                TimeframeCode.M15,
                TimeframeCode.H1,
                Instant.parse("2026-06-10T10:00:00Z")
        );
        BacktestTradeView trade = new BacktestTradeView(
                PositionSide.LONG,
                TimeframeCode.M15,
                new BigDecimal("0.5"),
                new BigDecimal("60000"),
                new BigDecimal("60255"),
                new BigDecimal("127.50"),
                new BigDecimal("2.10"),
                new BigDecimal("125.40"),
                new BigDecimal("12.54"),
                "SIGNAL_CLOSE",
                Instant.parse("2026-06-05T08:00:00Z"),
                Instant.parse("2026-06-05T12:00:00Z")
        );
        BacktestReport report = new BacktestReport(
                BOT_ID,
                BrokerCode.BYBIT,
                "BTCUSDT",
                Instant.parse("2026-05-16T14:00:00Z"),
                Instant.parse("2026-06-15T14:00:00Z"),
                new BigDecimal("1000"),
                new BigDecimal("1125.50"),
                new BigDecimal("125.50"),
                new BigDecimal("12.55"),
                new BigDecimal("2.10"),
                new BigDecimal("1.65"),
                2,
                2,
                0,
                new BigDecimal("100.00"),
                null,
                new BigDecimal("0.50"),
                1,
                List.of(summary),
                List.of(sw),
                List.of(trade),
                true
        );
        when(botBacktestService.runBacktest(USER_ID, BOT_ID, form))
                .thenReturn(new BotBacktestResult(report, null, null, 100, "Completed"));

        mockMvc.perform(post("/bots/{id}/backtest", BOT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("fromDate", "2026-05-16")
                        .param("toDate", "2026-06-15")
                        .param("initialBalance", "1000")
                        .param("feeRatePercent", "0.055")
                        .param("slippagePercent", "0.02"))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(containsString("CACHED")))
                .andExpect(content().string(containsString("∞")))
                .andExpect(content().string(containsString("12.55%")))
                .andExpect(content().string(containsString("Performance by timeframe")))
                .andExpect(content().string(containsString("Orchestrator switches (1)")))
                .andExpect(content().string(containsString("Simulated trades")))
                .andExpect(content().string(containsString("SIGNAL_CLOSE")))
                .andExpect(content().string(not(containsString("No trades executed during this period."))));
    }

    @Test
    void rendersWarningAlertWhenResultHasError() throws Exception {
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        when(botBacktestService.runBacktest(USER_ID, BOT_ID, form))
                .thenReturn(new BotBacktestResult(null, "Trading engine is currently unavailable.", null, 0, null));

        mockMvc.perform(post("/bots/{id}/backtest", BOT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("fromDate", "2026-05-16")
                        .param("toDate", "2026-06-15")
                        .param("initialBalance", "1000")
                        .param("feeRatePercent", "0.055")
                        .param("slippagePercent", "0.02"))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(containsString("alert-warning")))
                .andExpect(content().string(containsString("Trading engine is currently unavailable.")));
    }

    @Test
    void rendersValidationErrorAlertForInvalidForm() throws Exception {
        mockMvc.perform(post("/bots/{id}/backtest", BOT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("fromDate", "")
                        .param("toDate", "")
                        .param("initialBalance", "1000")
                        .param("feeRatePercent", "0.055")
                        .param("slippagePercent", "0.02"))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(containsString("alert-warning")))
                .andExpect(content().string(containsString("Invalid parameters")));
    }

    @Test
    void rendersValidationErrorAlertWhenFromDateIsAfterToDate() throws Exception {
        BotBacktestForm form = new BotBacktestForm(
                LocalDate.of(2026, 6, 15),
                LocalDate.of(2026, 5, 16),
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        when(botBacktestService.runBacktest(USER_ID, BOT_ID, form))
                .thenReturn(new BotBacktestResult(null, "Invalid parameters: fromDate must not be after toDate", null,
                        0, null));

        mockMvc.perform(post("/bots/{id}/backtest", BOT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("fromDate", "2026-06-15")
                        .param("toDate", "2026-05-16")
                        .param("initialBalance", "1000")
                        .param("feeRatePercent", "0.055")
                        .param("slippagePercent", "0.02"))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(containsString("alert-warning")))
                .andExpect(content().string(containsString("fromDate must not be after toDate")));
    }

    @Test
    void rendersPollingBlockWhenSubmitReturnsRunningResult() throws Exception {
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        when(botBacktestService.runBacktest(USER_ID, BOT_ID, form))
                .thenReturn(new BotBacktestResult(null, null, "job-poll-1", 0, "Starting"));

        mockMvc.perform(post("/bots/{id}/backtest", BOT_ID)
                        .with(user(principal()))
                        .with(csrf())
                        .param("fromDate", "2026-05-16")
                        .param("toDate", "2026-06-15")
                        .param("initialBalance", "1000")
                        .param("feeRatePercent", "0.055")
                        .param("slippagePercent", "0.02"))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(containsString("hx-trigger=\"load delay:1s\"")))
                .andExpect(content().string(containsString("/bots/42/backtest/jobs/job-poll-1")))
                .andExpect(content().string(containsString("alert-info")))
                .andExpect(content().string(containsString("progress-bar-striped progress-bar-animated")))
                .andExpect(content().string(containsString("aria-valuenow=\"0\"")))
                .andExpect(content().string(containsString("Starting — 0%")));
    }

    @Test
    void pollEndpointRendersPollingBlockWhileRunningAndReportWhenCompleted() throws Exception {
        when(botBacktestService.pollBacktestJob(USER_ID, BOT_ID, "job-poll-2"))
                .thenReturn(new BotBacktestResult(null, null, "job-poll-2", 73, "Simulating trades"));

        mockMvc.perform(get("/bots/{id}/backtest/jobs/{jobId}", BOT_ID, "job-poll-2")
                        .with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(containsString("hx-trigger=\"load delay:1s\"")))
                .andExpect(content().string(containsString("/bots/42/backtest/jobs/job-poll-2")))
                .andExpect(content().string(containsString("Simulating trades — 73%")))
                .andExpect(content().string(containsString("aria-valuenow=\"73\"")))
                .andExpect(content().string(containsString("width: 73%")));

        BacktestReport report = new BacktestReport(
                BOT_ID,
                BrokerCode.BYBIT,
                "BTCUSDT",
                Instant.parse("2026-05-16T14:00:00Z"),
                Instant.parse("2026-06-15T14:00:00Z"),
                new BigDecimal("1000"),
                new BigDecimal("1100"),
                new BigDecimal("100"),
                new BigDecimal("10.00"),
                new BigDecimal("2.00"),
                new BigDecimal("1.96"),
                1,
                1,
                0,
                new BigDecimal("100.00"),
                null,
                new BigDecimal("0.00"),
                0,
                List.of(),
                List.of(),
                List.of(),
                false
        );
        when(botBacktestService.pollBacktestJob(USER_ID, BOT_ID, "job-poll-3"))
                .thenReturn(new BotBacktestResult(report, null, null, 100, "Completed"));

        mockMvc.perform(get("/bots/{id}/backtest/jobs/{jobId}", BOT_ID, "job-poll-3")
                        .with(user(principal())))
                .andExpect(status().isOk())
                .andExpect(view().name("fragments/backtest :: backtestResult"))
                .andExpect(content().string(not(containsString("hx-trigger=\"load delay:1s\""))))
                .andExpect(content().string(containsString("10%")))
                .andExpect(content().string(containsString("Simulated trades")));
    }

    private static PortalUserPrincipal principal() {
        return new PortalUserPrincipal(USER_ID, Instancio.create(String.class), Instancio.create(String.class),
                List.of(new SimpleGrantedAuthority(PortalRole.ROLE_USER.name())), true);
    }
}
