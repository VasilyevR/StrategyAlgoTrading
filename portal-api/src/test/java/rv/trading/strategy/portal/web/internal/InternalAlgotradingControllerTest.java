package rv.trading.strategy.portal.web.internal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.WorkerStatusUpdateRequest;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = InternalAlgotradingController.class,
        properties = "services.internal-token=test-internal-token"
)
@Import(SecurityConfiguration.class)
class InternalAlgotradingControllerTest {

    private static final long ALGOTRADING_ID = 581L;
    private static final String INTERNAL_TOKEN = "test-internal-token";
    private static final String ERROR_MESSAGE = "worker failed";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AlgotradingService algotradingService;

    @Test
    void acceptsWorkerStatusUpdateAndDelegatesToService() throws Exception {
        WorkerStatusUpdateRequest request = new WorkerStatusUpdateRequest(
                AlgotradingStatus.ERROR, ERROR_MESSAGE);

        mockMvc.perform(post(statusPath())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNoContent());

        verify(algotradingService).updateWorkerStatus(ALGOTRADING_ID, AlgotradingStatus.ERROR, ERROR_MESSAGE);
    }

    @Test
    void rejectsWorkerStatusUpdateWithoutInternalToken() throws Exception {
        WorkerStatusUpdateRequest request = new WorkerStatusUpdateRequest(
                AlgotradingStatus.ERROR, ERROR_MESSAGE);

        mockMvc.perform(post(statusPath())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(algotradingService);
    }

    private static String statusPath() {
        return InternalApiPaths.ALGOTRADING_STATUS.replace(
                "{" + InternalApiParams.ID_PATH_PARAM + "}", Long.toString(ALGOTRADING_ID));
    }
}
