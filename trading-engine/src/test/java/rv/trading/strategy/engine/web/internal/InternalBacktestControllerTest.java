package rv.trading.strategy.engine.web.internal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.engine.security.InternalTokenAuthFilter;
import rv.trading.strategy.engine.service.BacktestService;
import rv.trading.strategy.engine.service.exception.ResourceNotFoundException;
import rv.trading.strategy.engine.web.GlobalExceptionHandler;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = InternalBacktestController.class, properties = "services.internal-token=test-internal-token")
@AutoConfigureMockMvc(addFilters = true)
@Import({InternalTokenAuthFilter.class, GlobalExceptionHandler.class})
class InternalBacktestControllerTest {

    private static final String TOKEN = "test-internal-token";

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().findAndAddModules().build();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BacktestService backtestService;

    @Test
    void executesBacktestAndReturnsReport() throws Exception {
        BacktestRequest request = new BacktestRequest(
                42L,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-10T00:00:00Z"),
                new BigDecimal("10000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.OHLC_4_TICKS
        );
        BacktestReport report = new BacktestReport(
                42L,
                BrokerCode.BYBIT,
                "BTCUSDT",
                request.from(),
                request.to(),
                new BigDecimal("10000.00000000"),
                new BigDecimal("10250.00000000"),
                new BigDecimal("250.00000000"),
                new BigDecimal("2.5000"),
                new BigDecimal("10.00000000"),
                new BigDecimal("3.8462"),
                2,
                2,
                0,
                new BigDecimal("100.0000"),
                null,
                new BigDecimal("0.0000"),
                0,
                List.of(),
                List.of(),
                List.of(),
                false
        );
        given(backtestService.runBacktest(request)).willReturn(report);

        mockMvc.perform(post(InternalApiPaths.BACKTEST)
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_MAPPER.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algotradingId").value(42))
                .andExpect(jsonPath("$.brokerCode").value("BYBIT"))
                .andExpect(jsonPath("$.symbol").value("BTCUSDT"))
                .andExpect(jsonPath("$.totalTrades").value(2))
                .andExpect(jsonPath("$.feeShareOfGrossPercent").value(3.8462))
                .andExpect(jsonPath("$.profitFactor").doesNotExist())
                .andExpect(jsonPath("$.cached").value(false));
    }

    @Test
    void mapsMissingConfigToProblemDetailNotFound() throws Exception {
        BacktestRequest request = new BacktestRequest(
                99L,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-10T00:00:00Z"),
                new BigDecimal("10000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.OHLC_4_TICKS
        );
        given(backtestService.runBacktest(request))
                .willThrow(new ResourceNotFoundException("Algotrading config", 99L));

        mockMvc.perform(post(InternalApiPaths.BACKTEST)
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_MAPPER.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void mapsIllegalArgumentToProblemDetailBadRequest() throws Exception {
        BacktestRequest request = new BacktestRequest(
                42L,
                Instant.parse("2026-01-10T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"),
                new BigDecimal("10000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.OHLC_4_TICKS
        );
        given(backtestService.runBacktest(request))
                .willThrow(new IllegalArgumentException("'from' must be before 'to'"));

        mockMvc.perform(post(InternalApiPaths.BACKTEST)
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_MAPPER.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void submitsBacktestJobAndReturnsRunningJobView() throws Exception {
        BacktestRequest request = new BacktestRequest(
                42L,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-10T00:00:00Z"),
                new BigDecimal("10000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.M1_STREAM
        );
        BacktestJobView job = new BacktestJobView(
                "job-123",
                42L,
                BacktestJobStatus.RUNNING,
                null,
                null,
                Instant.parse("2026-01-10T00:00:00Z"),
                null,
                0,
                "Starting"
        );
        given(backtestService.submitBacktest(request)).willReturn(job);

        mockMvc.perform(post(InternalApiPaths.BACKTEST_JOBS)
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JSON_MAPPER.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("job-123"))
                .andExpect(jsonPath("$.algotradingId").value(42))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.progressPercent").value(0))
                .andExpect(jsonPath("$.progressStage").value("Starting"));
    }

    @Test
    void getsBacktestJobAndReturnsNotFoundForUnknownJobId() throws Exception {
        BacktestJobView job = new BacktestJobView(
                "job-456",
                42L,
                BacktestJobStatus.COMPLETED,
                null,
                null,
                Instant.parse("2026-01-10T00:00:00Z"),
                Instant.parse("2026-01-10T00:01:00Z"),
                100,
                "Completed"
        );
        given(backtestService.getBacktestJob("job-456")).willReturn(job);
        given(backtestService.getBacktestJob("missing"))
                .willThrow(new ResourceNotFoundException("Backtest job", "missing"));

        mockMvc.perform(get(InternalApiPaths.BACKTEST_JOB_BY_ID, "job-456")
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("job-456"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get(InternalApiPaths.BACKTEST_JOB_BY_ID, "missing")
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.status").value(404));
    }
}
