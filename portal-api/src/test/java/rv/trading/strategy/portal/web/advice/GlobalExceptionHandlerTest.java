package rv.trading.strategy.portal.web.advice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.security.SecurityConfiguration;
import rv.trading.strategy.portal.service.AlgotradingService;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.web.internal.InternalAlgotradingController;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Test
    void mapsResourceNotFoundExceptionToNotFoundProblemDetailForInternalRequests() throws Exception {
        given(algotradingService.runtimeConfig(99L))
                .willThrow(new ResourceNotFoundException("Algotrading not found"));

        mockMvc.perform(get(InternalApiPaths.ALGOTRADINGS + "/99")
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Algotrading not found"));
    }

    @Test
    void mapsResourceNotFoundExceptionToHtmxGlobalErrorForUiRequests() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/algotradings/99");
        request.addHeader("HX-Request", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        Object result = handler.handleException(
                new ResourceNotFoundException("Algotrading not found"), request, response, redirectAttributes);

        assertThat(response.getHeader("HX-Retarget")).isEqualTo("#global-error");
        assertThat(result).isInstanceOf(ModelAndView.class);
        ModelAndView mav = (ModelAndView) result;
        assertThat(mav.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(mav.getViewName()).isEqualTo("fragments/layout :: errorAlert");
        assertThat(mav.getModel()).containsEntry("errorMessage", "Algotrading not found");
    }
}
