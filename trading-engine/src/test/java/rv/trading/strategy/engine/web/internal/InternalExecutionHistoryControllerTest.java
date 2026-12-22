package rv.trading.strategy.engine.web.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.engine.security.InternalTokenAuthFilter;
import rv.trading.strategy.engine.service.ExecutionHistoryCleanupService;
import rv.trading.strategy.engine.service.KellyRiskService;
import rv.trading.strategy.engine.web.GlobalExceptionHandler;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = InternalExecutionHistoryController.class,
        properties = "services.internal-token=test-internal-token"
)
@AutoConfigureMockMvc
@Import({InternalTokenAuthFilter.class, GlobalExceptionHandler.class})
class InternalExecutionHistoryControllerTest {

    private static final long ALGOTRADING_ID = 581L;

    private static final String TOKEN = "test-internal-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ExecutionHistoryCleanupService cleanupService;

    @MockitoBean
    private KellyRiskService kellyRiskService;

    @Test
    void returnsBotExecutionSummary() throws Exception {
        String path = InternalApiPaths.ALGOTRADING_EXECUTION_SUMMARY
                .replace("{id}", Long.toString(ALGOTRADING_ID));
        given(cleanupService.executionSummary(ALGOTRADING_ID))
                .willReturn(new BotExecutionSummaryView(ALGOTRADING_ID, true, true, false));

        mockMvc.perform(get(path).header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.algotradingId").value(ALGOTRADING_ID))
                .andExpect(jsonPath("$.hasHistory").value(true))
                .andExpect(jsonPath("$.hasOpenPosition").value(true))
                .andExpect(jsonPath("$.hasActiveOrders").value(false));
    }

    @Test
    void deletesExecutionHistoryAndReturnsNoContent() throws Exception {
        String path = InternalApiPaths.ALGOTRADING_EXECUTION_HISTORY
                .replace("{id}", Long.toString(ALGOTRADING_ID));

        mockMvc.perform(delete(path).header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isNoContent());

        verify(cleanupService).deleteByAlgotradingId(ALGOTRADING_ID);
    }

    @Test
    void rejectsRequestsWithoutInternalToken() throws Exception {
        String path = InternalApiPaths.ALGOTRADING_EXECUTION_HISTORY
                .replace("{id}", Long.toString(ALGOTRADING_ID));

        mockMvc.perform(delete(path)).andExpect(status().isUnauthorized());

        verifyNoInteractions(cleanupService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void rejectsNonPositiveAlgotradingId(String id) throws Exception {
        String path = InternalApiPaths.ALGOTRADING_EXECUTION_HISTORY.replace("{id}", id);

        mockMvc.perform(delete(path).header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(cleanupService);
    }
}
