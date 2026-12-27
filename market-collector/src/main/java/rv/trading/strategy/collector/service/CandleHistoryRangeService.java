package rv.trading.strategy.collector.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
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
import rv.trading.strategy.contracts.enums.TimeframeDurations;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class CandleHistoryRangeService {

    private static final Logger log = LoggerFactory.getLogger(CandleHistoryRangeService.class);

    private final CandleRepository candleRepository;

    private final CandleCoverageRepository candleCoverageRepository;

    private final CandleBatchRepository candleBatchRepository;

    private final CandleMapper candleMapper;

    private final Map<BrokerCode, HistoricalCandleProvider> providersByBroker;

    private final TransactionTemplate transactionTemplate;

    private final Clock clock;

    private final ConcurrentHashMap<CandleSeriesKey, ReentrantLock> locksBySeries = new ConcurrentHashMap<>();

    @Autowired
    public CandleHistoryRangeService(
            CandleRepository candleRepository,
            CandleCoverageRepository candleCoverageRepository,
            CandleBatchRepository candleBatchRepository,
            CandleMapper candleMapper,
            List<HistoricalCandleProvider> historicalCandleProviders,
            TransactionTemplate transactionTemplate
    ) {
        this(
                candleRepository,
                candleCoverageRepository,
                candleBatchRepository,
                candleMapper,
                historicalCandleProviders,
                transactionTemplate,
                Clock.systemUTC()
        );
    }

    public CandleHistoryRangeService(
            CandleRepository candleRepository,
            CandleCoverageRepository candleCoverageRepository,
            CandleBatchRepository candleBatchRepository,
            CandleMapper candleMapper,
            List<HistoricalCandleProvider> historicalCandleProviders,
            TransactionTemplate transactionTemplate,
            Clock clock
    ) {
        this.candleRepository = candleRepository;
        this.candleCoverageRepository = candleCoverageRepository;
        this.candleBatchRepository = candleBatchRepository;
        this.candleMapper = candleMapper;
        this.providersByBroker = indexProviders(historicalCandleProviders);
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    public List<CandleEvent> loadRange(
            long instrumentPairId,
            TimeframeCode timeframeCode,
            Instant from,
            Instant to
    ) {
        if (timeframeCode == null || from == null || to == null || !from.isBefore(to)) {
            return List.of();
        }
        Long timeframeId = candleRepository.findTimeframeIdByCode(timeframeCode.name())
                .orElseThrow(() -> new IllegalArgumentException("Unknown timeframe code: " + timeframeCode));
        InstrumentPairDescriptor descriptor = candleBatchRepository.findInstrumentPairDescriptor(instrumentPairId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown instrument pair id: " + instrumentPairId));

        Instant latestClosedBoundary = floorToTimeframe(clock.instant(), timeframeCode);
        Instant effectiveTo = to.isAfter(latestClosedBoundary) ? latestClosedBoundary : to;

        CandleSeriesKey lockKey = new CandleSeriesKey(instrumentPairId, timeframeCode);
        ReentrantLock lock = locksBySeries.computeIfAbsent(lockKey, key -> new ReentrantLock());
        lock.lock();
        try {
            if (from.isBefore(effectiveTo)) {
                fillMissingIntervals(instrumentPairId, timeframeId, timeframeCode, descriptor, from, effectiveTo);
            }
            return loadStoredCandles(instrumentPairId, timeframeId, timeframeCode, descriptor.symbol(), from, to);
        } finally {
            lock.unlock();
        }
    }

    private void fillMissingIntervals(
            long instrumentPairId,
            long timeframeId,
            TimeframeCode timeframeCode,
            InstrumentPairDescriptor descriptor,
            Instant from,
            Instant effectiveTo
    ) {
        List<CandleCoverageEntity> existingCoverage = candleCoverageRepository
                .findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(instrumentPairId, timeframeId);
        List<TimeInterval> missingIntervals = computeMissingIntervals(existingCoverage, from, effectiveTo);
        if (missingIntervals.isEmpty()) {
            return;
        }

        HistoricalCandleProvider provider = resolveProvider(descriptor.brokerCode());
        String resolvedCategory = provider.normalizeMarketCategory(descriptor.marketCategory());

        for (TimeInterval missing : missingIntervals) {
            List<CandleEvent> fetched = provider.fetchHistoricalRange(
                    instrumentPairId,
                    descriptor.symbol(),
                    resolvedCategory,
                    timeframeCode,
                    missing.from(),
                    missing.to()
            );
            List<CandleEvent> closedCandles = filterClosedCandles(fetched);
            transactionTemplate.executeWithoutResult(status -> {
                int upserted = candleBatchRepository.upsertClosedCandles(timeframeId, closedCandles);
                mergeCoverage(instrumentPairId, timeframeId, missing);
                log.debug(
                        "Backfilled candle gap for pairId={}, timeframe={}, from={}, to={}, upserted={}",
                        instrumentPairId,
                        timeframeCode,
                        missing.from(),
                        missing.to(),
                        upserted
                );
            });
        }
    }

    private void mergeCoverage(long instrumentPairId, long timeframeId, TimeInterval coveredInterval) {
        List<CandleCoverageEntity> currentCoverage = candleCoverageRepository
                .findByInstrumentPairIdAndTimeframeIdOrderByCoveredFromAsc(instrumentPairId, timeframeId);
        Instant mergedFrom = coveredInterval.from();
        Instant mergedTo = coveredInterval.to();
        List<CandleCoverageEntity> toDelete = new ArrayList<>();

        for (CandleCoverageEntity row : currentCoverage) {
            if (isOverlappingOrAdjacent(row.getCoveredFrom(), row.getCoveredTo(), mergedFrom, mergedTo)) {
                if (row.getCoveredFrom().isBefore(mergedFrom)) {
                    mergedFrom = row.getCoveredFrom();
                }
                if (row.getCoveredTo().isAfter(mergedTo)) {
                    mergedTo = row.getCoveredTo();
                }
                toDelete.add(row);
            }
        }

        if (!toDelete.isEmpty()) {
            candleCoverageRepository.deleteAll(toDelete);
        }

        CandleCoverageEntity merged = new CandleCoverageEntity();
        merged.setInstrumentPairId(instrumentPairId);
        merged.setTimeframeId(timeframeId);
        merged.setCoveredFrom(mergedFrom);
        merged.setCoveredTo(mergedTo);
        merged.setUpdatedAt(clock.instant());
        candleCoverageRepository.save(merged);
    }

    private List<CandleEvent> loadStoredCandles(
            long instrumentPairId,
            long timeframeId,
            TimeframeCode timeframeCode,
            String symbol,
            Instant from,
            Instant to
    ) {
        Duration duration = TimeframeDurations.duration(timeframeCode);
        List<CandleEntity> entities = candleRepository.findInRangeByInstrumentPairIdAndTimeframeId(
                instrumentPairId,
                timeframeId,
                from,
                to
        );
        List<CandleEvent> events = new ArrayList<>(entities.size());
        for (CandleEntity entity : entities) {
            entity.setSymbol(symbol);
            entity.setTimeframeCode(timeframeCode);
            entity.setCloseTime(entity.getOpenTime() == null ? null : entity.getOpenTime().plus(duration));
            events.add(candleMapper.toEvent(entity));
        }
        return events;
    }

    public static List<TimeInterval> computeMissingIntervals(
            List<CandleCoverageEntity> existingCoverage,
            Instant from,
            Instant to
    ) {
        List<TimeInterval> missing = new ArrayList<>();
        Instant cursor = from;
        for (CandleCoverageEntity row : existingCoverage) {
            if (!row.getCoveredTo().isAfter(cursor)) {
                continue;
            }
            if (!row.getCoveredFrom().isBefore(to)) {
                break;
            }
            if (row.getCoveredFrom().isAfter(cursor)) {
                missing.add(new TimeInterval(cursor, row.getCoveredFrom()));
            }
            if (row.getCoveredTo().isAfter(cursor)) {
                cursor = row.getCoveredTo();
            }
            if (!cursor.isBefore(to)) {
                break;
            }
        }
        if (cursor.isBefore(to)) {
            missing.add(new TimeInterval(cursor, to));
        }
        return missing;
    }

    public static Instant floorToTimeframe(Instant instant, TimeframeCode timeframeCode) {
        if (timeframeCode == TimeframeCode.W1) {
            return instant.atZone(ZoneOffset.UTC)
                    .toLocalDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant();
        }
        long durationSeconds = TimeframeDurations.duration(timeframeCode).getSeconds();
        long alignedEpochSecond = Math.floorDiv(instant.getEpochSecond(), durationSeconds) * durationSeconds;
        return Instant.ofEpochSecond(alignedEpochSecond);
    }

    private static boolean isOverlappingOrAdjacent(
            Instant existingFrom,
            Instant existingTo,
            Instant targetFrom,
            Instant targetTo
    ) {
        return !existingTo.isBefore(targetFrom) && !existingFrom.isAfter(targetTo);
    }

    private static List<CandleEvent> filterClosedCandles(List<CandleEvent> candles) {
        if (candles == null || candles.isEmpty()) {
            return List.of();
        }
        List<CandleEvent> closed = new ArrayList<>(candles.size());
        for (CandleEvent candle : candles) {
            if (candle != null && candle.closed()) {
                closed.add(candle);
            }
        }
        return closed;
    }

    private HistoricalCandleProvider resolveProvider(BrokerCode brokerCode) {
        HistoricalCandleProvider provider = brokerCode == null ? null : providersByBroker.get(brokerCode);
        if (provider == null) {
            throw new IllegalArgumentException("Unsupported broker code: " + brokerCode);
        }
        return provider;
    }

    private static Map<BrokerCode, HistoricalCandleProvider> indexProviders(List<HistoricalCandleProvider> providers) {
        Map<BrokerCode, HistoricalCandleProvider> indexed = new EnumMap<>(BrokerCode.class);
        if (providers != null) {
            for (HistoricalCandleProvider provider : providers) {
                indexed.put(provider.brokerCode(), provider);
            }
        }
        return indexed;
    }
}
