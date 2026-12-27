package rv.trading.strategy.collector.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.instancio.Instancio;
import org.instancio.Select;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import rv.trading.strategy.collector.feed.bybit.BybitConstants;
import rv.trading.strategy.collector.security.InternalTokenAuthFilter;
import rv.trading.strategy.collector.service.BacktestCandleHistoryService;
import rv.trading.strategy.collector.service.CandleHistoryRangeService;
import rv.trading.strategy.collector.service.CandleStorageService;
import rv.trading.strategy.contracts.InternalApiHeaders;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = InternalCandleController.class,
        properties = "services.internal-token=test-internal-token")
@AutoConfigureMockMvc(addFilters = true)
@Import({InternalTokenAuthFilter.class, InternalApiValidationExceptionHandler.class})
class InternalCandleControllerTest {

    private static final String TOKEN = "test-internal-token";
    private static final long INSTRUMENT_PAIR_ID = 101L;
    private static final TimeframeCode TIMEFRAME_CODE = TimeframeCode.M1;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CandleStorageService candleStorageService;

    @MockitoBean
    private BacktestCandleHistoryService backtestCandleHistoryService;

    @MockitoBean
    private CandleHistoryRangeService candleHistoryRangeService;

    @Test
    void returnsCandleEventsWhenInternalTokenIsValid() throws Exception {
        Instant openTime = Instant.parse("2025-01-01T10:00:00Z");
        CandleEvent candle = Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(CandleEvent.class, "symbol"), "BTCUSDT")
                .set(Select.field(CandleEvent.class, "timeframeCode"), TIMEFRAME_CODE)
                .set(Select.field(CandleEvent.class, "openTime"), openTime)
                .set(Select.field(CandleEvent.class, "closeTime"), openTime.plusSeconds(60))
                .set(Select.field(CandleEvent.class, "open"), new BigDecimal("100.25"))
                .set(Select.field(CandleEvent.class, "high"), new BigDecimal("101.50"))
                .set(Select.field(CandleEvent.class, "low"), new BigDecimal("99.75"))
                .set(Select.field(CandleEvent.class, "close"), new BigDecimal("100.75"))
                .set(Select.field(CandleEvent.class, "volume"), new BigDecimal("12.5"))
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
        given(candleStorageService.loadRecentCandles(INSTRUMENT_PAIR_ID, TIMEFRAME_CODE,
                Integer.parseInt(InternalCandleController.DEFAULT_LIMIT))).willReturn(List.of(candle));

        mockMvc.perform(get(InternalCandleController.CANDLES_PATH)
                        .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM,
                                Long.toString(INSTRUMENT_PAIR_ID))
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TIMEFRAME_CODE.name())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].instrumentPairId").value(INSTRUMENT_PAIR_ID))
                .andExpect(jsonPath("$[0].symbol").value(candle.symbol()))
                .andExpect(jsonPath("$[0].timeframeCode").value(TIMEFRAME_CODE.name()))
                .andExpect(jsonPath("$[0].openTime").value(openTime.toString()))
                .andExpect(jsonPath("$[0].closeTime").value(openTime.plusSeconds(60).toString()))
                .andExpect(jsonPath("$[0].open").value(100.25))
                .andExpect(jsonPath("$[0].closed").value(true));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rejectsMissingOrIncorrectInternalToken(boolean missingToken) throws Exception {
        var request = get(InternalCandleController.CANDLES_PATH)
                .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, Long.toString(INSTRUMENT_PAIR_ID))
                .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TIMEFRAME_CODE.name());
        if (!missingToken) {
            request.header(InternalApiHeaders.INTERNAL_TOKEN, "incorrect-token");
        }

        mockMvc.perform(request).andExpect(status().isUnauthorized());
        verifyNoInteractions(candleStorageService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1"})
    void rejectsNonPositiveInstrumentPairId(String instrumentPairId) throws Exception {
        mockMvc.perform(get(InternalCandleController.CANDLES_PATH)
                        .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, instrumentPairId)
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TIMEFRAME_CODE.name())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(candleStorageService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1001"})
    void rejectsLimitOutsideAllowedRange(String limit) throws Exception {
        mockMvc.perform(validRequest().param(InternalCandleController.LIMIT_PARAM, limit))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(candleStorageService);
    }

    @Test
    void delegatesHistoricalCandlesRequestToBacktestService() throws Exception {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-01-02T00:00:00Z");
        CandleEvent candle = Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), 0L)
                .set(Select.field(CandleEvent.class, "symbol"), "BTCUSDT")
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.M15)
                .set(Select.field(CandleEvent.class, "openTime"), from)
                .set(Select.field(CandleEvent.class, "closeTime"), from.plusSeconds(900))
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
        given(backtestCandleHistoryService.fetchHistoricalRange(
                BrokerCode.BYBIT,
                0L,
                "BTCUSDT",
                null,
                TimeframeCode.M15,
                from,
                to
        )).willReturn(List.of(candle));

        mockMvc.perform(get(InternalApiPaths.CANDLES_HISTORY)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.BYBIT.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "BTCUSDT")
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, from.toString())
                        .param(InternalApiParams.TO_PARAM, to.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].symbol").value("BTCUSDT"))
                .andExpect(jsonPath("$[0].timeframeCode").value(TimeframeCode.M15.name()));
    }

    @Test
    void rejectsHistoryRequestWhenFromIsNotBeforeTo() throws Exception {
        Instant timestamp = Instant.parse("2025-01-02T00:00:00Z");
        mockMvc.perform(get(InternalApiPaths.CANDLES_HISTORY)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.BYBIT.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "BTCUSDT")
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, timestamp.toString())
                        .param(InternalApiParams.TO_PARAM, timestamp.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(backtestCandleHistoryService);
    }

    @Test
    void rejectsHistoryRequestExceedingMaximumRange() throws Exception {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = from.plus(java.time.Duration.ofDays(InternalCandleController.MAX_HISTORY_RANGE_DAYS + 1L));
        mockMvc.perform(get(InternalApiPaths.CANDLES_HISTORY)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.BYBIT.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "BTCUSDT")
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, from.toString())
                        .param(InternalApiParams.TO_PARAM, to.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(backtestCandleHistoryService);
    }

    @Test
    void returnsBadRequestWhenBacktestServiceThrowsIllegalArgument() throws Exception {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-01-02T00:00:00Z");
        given(backtestCandleHistoryService.fetchHistoricalRange(
                BrokerCode.IBKR,
                0L,
                "AAPL",
                null,
                TimeframeCode.M15,
                from,
                to
        )).willThrow(new IllegalArgumentException("Unsupported broker code: IBKR"));

        mockMvc.perform(get(InternalApiPaths.CANDLES_HISTORY)
                        .param(InternalApiParams.BROKER_CODE_PARAM, BrokerCode.IBKR.name())
                        .param(InternalApiParams.SYMBOL_PARAM, "AAPL")
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, from.toString())
                        .param(InternalApiParams.TO_PARAM, to.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unsupported broker code: IBKR"));
    }

    @Test
    void delegatesCandlesRangeRequestToRangeService() throws Exception {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-01-02T00:00:00Z");
        CandleEvent candle = Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), INSTRUMENT_PAIR_ID)
                .set(Select.field(CandleEvent.class, "symbol"), "BTCUSDT")
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.M15)
                .set(Select.field(CandleEvent.class, "openTime"), from)
                .set(Select.field(CandleEvent.class, "closeTime"), from.plusSeconds(900))
                .set(Select.field(CandleEvent.class, "closed"), true)
                .create();
        given(candleHistoryRangeService.loadRange(INSTRUMENT_PAIR_ID, TimeframeCode.M15, from, to))
                .willReturn(List.of(candle));

        mockMvc.perform(get(InternalApiPaths.INTERNAL_CANDLES_RANGE)
                        .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, Long.toString(INSTRUMENT_PAIR_ID))
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, from.toString())
                        .param(InternalApiParams.TO_PARAM, to.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].instrumentPairId").value(INSTRUMENT_PAIR_ID))
                .andExpect(jsonPath("$[0].symbol").value("BTCUSDT"))
                .andExpect(jsonPath("$[0].timeframeCode").value(TimeframeCode.M15.name()));
    }

    @Test
    void rejectsCandlesRangeRequestWhenFromIsNotBeforeTo() throws Exception {
        Instant timestamp = Instant.parse("2025-01-02T00:00:00Z");
        mockMvc.perform(get(InternalApiPaths.INTERNAL_CANDLES_RANGE)
                        .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, Long.toString(INSTRUMENT_PAIR_ID))
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, timestamp.toString())
                        .param(InternalApiParams.TO_PARAM, timestamp.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(candleHistoryRangeService);
    }

    @Test
    void rejectsCandlesRangeRequestWithNonPositiveInstrumentPairId() throws Exception {
        Instant from = Instant.parse("2025-01-01T00:00:00Z");
        Instant to = Instant.parse("2025-01-02T00:00:00Z");
        mockMvc.perform(get(InternalApiPaths.INTERNAL_CANDLES_RANGE)
                        .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, "0")
                        .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TimeframeCode.M15.name())
                        .param(InternalApiParams.FROM_PARAM, from.toString())
                        .param(InternalApiParams.TO_PARAM, to.toString())
                        .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(candleHistoryRangeService);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder validRequest() {
        return get(InternalCandleController.CANDLES_PATH)
                .param(InternalApiParams.INSTRUMENT_PAIR_ID_PARAM, Long.toString(INSTRUMENT_PAIR_ID))
                .param(InternalApiParams.TIMEFRAME_CODE_PARAM, TIMEFRAME_CODE.name())
                .header(InternalApiHeaders.INTERNAL_TOKEN, TOKEN);
    }
}
