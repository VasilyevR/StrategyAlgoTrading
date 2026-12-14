package rv.trading.strategy.portal.web.advice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.web.internal.InternalAlgotradingController;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = InternalAlgotradingController.class, properties = "services.internal-token=test-internal-token")
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfiguration.class, GlobalExceptionHandler.class})
class GlobalExceptionHandlerTest {

    private static final String TOKEN = "test-internal-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AlgotradingService algotradingService;

    @Test
    void mapsBusinessValidationExceptionToConflictProblemDetailForInternalRequests() throws Exception {
        given(algotradingService.runtimeConfig(42L))
                .willThrow(new BusinessValidationException(
                        PortalBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP,
                        PortalBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP.messageTemplate()));

        mockMvc.perform(get(InternalApiPaths.ALGOTRADINGS + "/42")
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(PortalBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP.messageTemplate()))
                .andExpect(jsonPath("$.errorCode").value(PortalBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP.code()));
    }
}
