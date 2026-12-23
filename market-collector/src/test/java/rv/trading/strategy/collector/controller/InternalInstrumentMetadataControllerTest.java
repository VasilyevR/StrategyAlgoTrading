package rv.trading.strategy.collector.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.collector.feed.bitfinex.BitfinexInstrumentInfoClient;
import rv.trading.strategy.collector.feed.bybit.BybitInstrumentInfoClient;
import rv.trading.strategy.collector.security.InternalTokenAuthFilter;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = InternalInstrumentMetadataController.class,
        properties = "services.internal-token=test-internal-token")
@AutoConfigureMockMvc(addFilters = true)
@Import({InternalTokenAuthFilter.class, InternalApiValidationExceptionHandler.class})
class InternalInstrumentMetadataControllerTest {

    private static final String TOKEN = "test-internal-token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BybitInstrumentInfoClient bybitInstrumentInfoClient;

    @MockitoBean
    private BitfinexInstrumentInfoClient bitfinexInstrumentInfoClient;

    @Test
    void routesBitfinexRequestsToBitfinexInstrumentInfoClient() throws Exception {
        InstrumentSpecView spec = new InstrumentSpecView(
                BrokerCode.BITFINEX,
                "tTESTBTC:TESTUSD",
                InstrumentMarketType.MARGIN,
                new BigDecimal("0.0001"),
                new BigDecimal("0.00000001"),
                new BigDecimal("0.00004"),
                new BigDecimal("2000"),
                null,
                3
        );
        given(bitfinexInstrumentInfoClient.fetchInstrumentSpec("tTESTBTC:TESTUSD", InstrumentMarketType.MARGIN))
                .willReturn(Optional.of(spec));

        mockMvc.perform(get(InternalApiPaths.INSTRUMENT_METADATA)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.BITFINEX.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "tTESTBTC:TESTUSD")
                        .param(InternalApiParams.MARKET_TYPE_PARAM, InstrumentMarketType.MARGIN.name())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brokerCode").value("BITFINEX"))
                .andExpect(jsonPath("$.symbol").value("tTESTBTC:TESTUSD"))
                .andExpect(jsonPath("$.maxLeverage").value(3));
    }

    @Test
    void routesBybitRequestsToBybitInstrumentInfoClient() throws Exception {
        InstrumentSpecView spec = new InstrumentSpecView(
                BrokerCode.BYBIT,
                "BTCUSDT",
                InstrumentMarketType.LINEAR_PERPETUAL,
                new BigDecimal("0.1"),
                new BigDecimal("0.001"),
                new BigDecimal("0.001"),
                new BigDecimal("100"),
                new BigDecimal("5"),
                100
        );
        given(bybitInstrumentInfoClient.fetchInstrumentSpec("BTCUSDT", InstrumentMarketType.LINEAR_PERPETUAL))
                .willReturn(Optional.of(spec));

        mockMvc.perform(get(InternalApiPaths.INSTRUMENT_METADATA)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.BYBIT.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "BTCUSDT")
                        .param(InternalApiParams.MARKET_TYPE_PARAM, InstrumentMarketType.LINEAR_PERPETUAL.name())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brokerCode").value("BYBIT"))
                .andExpect(jsonPath("$.symbol").value("BTCUSDT"));
    }

    @Test
    void returnsNotFoundForUnsupportedBroker() throws Exception {
        mockMvc.perform(get(InternalApiPaths.INSTRUMENT_METADATA)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.IBKR.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "BTCUSD")
                        .param(InternalApiParams.MARKET_TYPE_PARAM, InstrumentMarketType.SPOT.name())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isNotFound());
    }
}
