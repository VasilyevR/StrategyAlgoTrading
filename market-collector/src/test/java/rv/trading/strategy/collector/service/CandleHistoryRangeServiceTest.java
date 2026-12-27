package rv.trading.strategy.collector.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import rv.trading.strategy.collector.feed.HistoricalCandleProvider;
import rv.trading.strategy.collector.mapper.CandleMapper;
import rv.trading.strategy.collector.persistence.entity.CandleCoverageEntity;
import rv.trading.strategy.collector.persistence.entity.CandleEntity;
import rv.trading.strategy.collector.persistence.repository.CandleBatchRepository;
import rv.trading.strategy.collector.persistence.repository.CandleCoverageRepository;
import rv.trading.strategy.collector.persistence.repository.CandleRepository;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CandleHistoryRangeServiceTest {

    private static final long PAIR_ID = 42L;
    private static final long TIMEFRAME_ID = 3L;
    private static final String SYMBOL = "BTCUSDT";
    private static final String MARKET_CATEGORY = "linear";
    private static final Instant FIXED_NOW = Instant.parse("2026-01-10T12:07:35Z");
    private static final Instant LATEST_CLOSED_H1 = Instant.parse("2026-01-10T12:00:00Z");

    @Mock
    private CandleRepository candleRepository;

    @Mock
    private CandleCoverageRepository candleCoverageRepository;

    @Mock
    private CandleBatchRepository candleBatchRepository;

    @Mock
    private CandleMapper candleMapper;

    @Mock
    private HistoricalCandleProvider bybitProvider;

    @Mock
    private TransactionTemplate transactionTemplate;

    private CandleHistoryRangeService service;

    @BeforeEach
    void setUp() {
        given(bybitProvider.brokerCode()).willReturn(BrokerCode.BYBIT);
        service = new CandleHistoryRangeService(
                candleRepository,
                candleCoverageRepository,
                candleBatchRepository,
                candleMapper,
                List.of(bybitProvider),
                transactionTemplate,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void computesMissingSubIntervalsForEmptyPartialAndFullCoverage() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-05T00:00:00Z");

        assertThat(CandleHistoryRangeService.computeMissingIntervals(List.of(), from, to))
                .containsExactly(new TimeInterval(from, to));

        CandleCoverageEntity first = coverage(
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-02T00:00:00Z")
        );
        CandleCoverageEntity middle = coverage(
                Instant.parse("2026-01-03T00:00:00Z"),
                Instant.parse("2026-01-04T00:00:00Z")
        );
        assertThat(CandleHistoryRangeService.computeMissingIntervals(List.of(first, middle), from, to))
                .containsExactly(
                        new TimeInterval(Instant.parse("2026-01-02T00:00:00Z"), Instant.parse("2026-01-03T00:00:00Z")),
                        new TimeInterval(Instant.parse("2026-01-04T00:00:00Z"), to)
                );

        CandleCoverageEntity full = coverage(
                Instant.parse("2025-12-31T00:00:00Z"),
                Instant.parse("2026-01-06T00:00:00Z")
        );
        assertThat(CandleHistoryRangeService.computeMissingIntervals(List.of(full), from, to)).isEmpty();
    }

    @Test
    void fullCoverageHitSkipsBrokerAndReturnsStoredCandles() {
        Instant from = Instant.parse("2026-01-05T00:00:00Z");
        Instant to = Instant.parse("2026-01-06T00:00:00Z");
        stubLookup();

        CandleCoverageEntity existing = coverage(
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-08T00:00:00Z")
        );
        given(candleCoverageRepository.findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(PAIR_ID, TIMEFRAME_ID))
                .willReturn(List.of(existing));

        CandleEntity storedEntity = candleEntity(from);
        CandleEvent expectedEvent = candleEvent(from, true);
        given(candleRepository.findInRangeByInstrumentPairIdAndTimeframeId(PAIR_ID, TIMEFRAME_ID, from, to))
                .willReturn(List.of(storedEntity));
        given(candleMapper.toEvent(storedEntity)).willReturn(expectedEvent);

        List<CandleEvent> result = service.loadRange(PAIR_ID, TimeframeCode.H1, from, to);

        assertThat(result).containsExactly(expectedEvent);
        verify(bybitProvider, never()).fetchHistoricalRange(anyLong(), any(), any(), any(), any(), any());
        verify(candleBatchRepository, never()).upsertClosedCandles(anyLong(), anyList());
    }

    @Test
    void emptyCoverageFetchesClampedClosedRangeUpsertsClosedOnlyAndSavesCoverage() {
        Instant from = Instant.parse("2026-01-10T08:00:00Z");
        Instant requestedTo = Instant.parse("2026-01-10T15:00:00Z");
        stubLookup();
        stubImmediateTransaction();

        given(bybitProvider.normalizeMarketCategory(MARKET_CATEGORY)).willReturn(MARKET_CATEGORY);
        given(candleCoverageRepository.findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(PAIR_ID, TIMEFRAME_ID))
                .willReturn(List.of());

        CandleEvent closedCandle = candleEvent(from, true);
        CandleEvent openCandle = candleEvent(LATEST_CLOSED_H1, false);
        given(bybitProvider.fetchHistoricalRange(
                PAIR_ID, SYMBOL, MARKET_CATEGORY, TimeframeCode.H1, from, LATEST_CLOSED_H1))
                .willReturn(List.of(closedCandle, openCandle));

        CandleEntity storedEntity = candleEntity(from);
        given(candleRepository.findInRangeByInstrumentPairIdAndTimeframeId(PAIR_ID, TIMEFRAME_ID, from, requestedTo))
                .willReturn(List.of(storedEntity));
        given(candleMapper.toEvent(storedEntity)).willReturn(closedCandle);

        List<CandleEvent> result = service.loadRange(PAIR_ID, TimeframeCode.H1, from, requestedTo);

        assertThat(result).containsExactly(closedCandle);
        verify(candleBatchRepository).upsertClosedCandles(TIMEFRAME_ID, List.of(closedCandle));

        ArgumentCaptor<CandleCoverageEntity> coverageCaptor = ArgumentCaptor.forClass(CandleCoverageEntity.class);
        verify(candleCoverageRepository).save(coverageCaptor.capture());
        CandleCoverageEntity saved = coverageCaptor.getValue();
        assertThat(saved.getInstrumentPairId()).isEqualTo(PAIR_ID);
        assertThat(saved.getTimeframeId()).isEqualTo(TIMEFRAME_ID);
        assertThat(saved.getCoveredFrom()).isEqualTo(from);
        assertThat(saved.getCoveredTo()).isEqualTo(LATEST_CLOSED_H1);
    }

    @Test
    void partialOverlapFetchesOnlyGapAndCoalescesAdjacentCoverageRows() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-01-04T00:00:00Z");
        Instant gapFrom = Instant.parse("2026-01-02T00:00:00Z");
        Instant gapTo = Instant.parse("2026-01-03T00:00:00Z");
        stubLookup();
        stubImmediateTransaction();

        CandleCoverageEntity left = coverage(from, gapFrom);
        CandleCoverageEntity right = coverage(gapTo, to);
        given(bybitProvider.normalizeMarketCategory(MARKET_CATEGORY)).willReturn(MARKET_CATEGORY);
        given(candleCoverageRepository.findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(PAIR_ID, TIMEFRAME_ID))
                .willReturn(List.of(left, right));

        CandleEvent gapCandle = candleEvent(gapFrom, true);
        given(bybitProvider.fetchHistoricalRange(
                PAIR_ID, SYMBOL, MARKET_CATEGORY, TimeframeCode.H1, gapFrom, gapTo))
                .willReturn(List.of(gapCandle));
        given(candleRepository.findInRangeByInstrumentPairIdAndTimeframeId(PAIR_ID, TIMEFRAME_ID, from, to))
                .willReturn(List.of());

        service.loadRange(PAIR_ID, TimeframeCode.H1, from, to);

        verify(candleBatchRepository).upsertClosedCandles(TIMEFRAME_ID, List.of(gapCandle));
        verify(candleCoverageRepository).deleteAll(List.of(left, right));

        ArgumentCaptor<CandleCoverageEntity> coverageCaptor = ArgumentCaptor.forClass(CandleCoverageEntity.class);
        verify(candleCoverageRepository).save(coverageCaptor.capture());
        CandleCoverageEntity merged = coverageCaptor.getValue();
        assertThat(merged.getCoveredFrom()).isEqualTo(from);
        assertThat(merged.getCoveredTo()).isEqualTo(to);
    }

    @Test
    void brokerFailureDoesNotMarkIntervalAsCoveredOrUpsertCandles() {
        Instant from = Instant.parse("2026-01-05T00:00:00Z");
        Instant to = Instant.parse("2026-01-06T00:00:00Z");
        stubLookup();

        given(bybitProvider.normalizeMarketCategory(MARKET_CATEGORY)).willReturn(MARKET_CATEGORY);
        given(candleCoverageRepository.findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(PAIR_ID, TIMEFRAME_ID))
                .willReturn(List.of());
        given(bybitProvider.fetchHistoricalRange(
                PAIR_ID, SYMBOL, MARKET_CATEGORY, TimeframeCode.H1, from, to))
                .willThrow(new RuntimeException("rate limit exceeded"));

        assertThatThrownBy(() -> service.loadRange(PAIR_ID, TimeframeCode.H1, from, to))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("rate limit");

        verify(candleBatchRepository, never()).upsertClosedCandles(anyLong(), anyList());
        verify(candleCoverageRepository, never()).save(any(CandleCoverageEntity.class));
    }

    private void stubLookup() {
        given(candleRepository.findTimeframeIdByCode(TimeframeCode.H1.name()))
                .willReturn(Optional.of(TIMEFRAME_ID));
        given(candleBatchRepository.findInstrumentPairDescriptor(PAIR_ID))
                .willReturn(Optional.of(new InstrumentPairDescriptor(BrokerCode.BYBIT, SYMBOL, MARKET_CATEGORY)));
    }

    @SuppressWarnings("unchecked")
    private void stubImmediateTransaction() {
        doAnswer(invocation -> {
            Consumer<TransactionStatus> callback = invocation.getArgument(0);
            callback.accept(mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    private static CandleCoverageEntity coverage(Instant from, Instant to) {
        CandleCoverageEntity entity = new CandleCoverageEntity();
        entity.setInstrumentPairId(PAIR_ID);
        entity.setTimeframeId(TIMEFRAME_ID);
        entity.setCoveredFrom(from);
        entity.setCoveredTo(to);
        return entity;
    }

    private static CandleEntity candleEntity(Instant openTime) {
        return Instancio.of(CandleEntity.class)
                .set(Select.field(CandleEntity.class, "instrumentPairId"), PAIR_ID)
                .set(Select.field(CandleEntity.class, "timeframeId"), TIMEFRAME_ID)
                .set(Select.field(CandleEntity.class, "openTime"), openTime)
                .set(Select.field(CandleEntity.class, "open"), new BigDecimal("100.00"))
                .set(Select.field(CandleEntity.class, "high"), new BigDecimal("102.00"))
                .set(Select.field(CandleEntity.class, "low"), new BigDecimal("99.00"))
                .set(Select.field(CandleEntity.class, "close"), new BigDecimal("101.00"))
                .set(Select.field(CandleEntity.class, "volume"), new BigDecimal("10.0"))
                .set(Select.field(CandleEntity.class, "closed"), true)
                .create();
    }

    private static CandleEvent candleEvent(Instant openTime, boolean closed) {
        return Instancio.of(CandleEvent.class)
                .set(Select.field(CandleEvent.class, "instrumentPairId"), PAIR_ID)
                .set(Select.field(CandleEvent.class, "symbol"), SYMBOL)
                .set(Select.field(CandleEvent.class, "timeframeCode"), TimeframeCode.H1)
                .set(Select.field(CandleEvent.class, "openTime"), openTime)
                .set(Select.field(CandleEvent.class, "closeTime"), openTime.plusSeconds(3600))
                .set(Select.field(CandleEvent.class, "closed"), closed)
                .create();
    }
}
