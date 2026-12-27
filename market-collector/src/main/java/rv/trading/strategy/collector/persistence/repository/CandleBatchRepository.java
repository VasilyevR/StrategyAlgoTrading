package rv.trading.strategy.collector.persistence.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import rv.trading.strategy.collector.service.InstrumentPairDescriptor;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.event.CandleEvent;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class CandleBatchRepository {

    public static final int BATCH_CHUNK_SIZE = 1000;

    private static final String UPSERT_CLOSED_CANDLE_SQL = """
            INSERT INTO candle (instrument_pair_id, timeframe_id, open_time, open, high, low, close, volume, closed)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, true)
            ON CONFLICT (instrument_pair_id, timeframe_id, open_time)
            DO UPDATE SET open = EXCLUDED.open,
                          high = EXCLUDED.high,
                          low = EXCLUDED.low,
                          close = EXCLUDED.close,
                          volume = EXCLUDED.volume,
                          closed = true
            WHERE candle.closed = false
            """;

    private static final String FIND_INSTRUMENT_PAIR_DESCRIPTOR_SQL = """
            SELECT b.code, ip.symbol, ip.market_type
            FROM instrument_pair ip
            JOIN broker b ON b.id = ip.broker_id
            WHERE ip.id = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public CandleBatchRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public int upsertClosedCandles(long timeframeId, List<CandleEvent> candles) {
        if (candles == null || candles.isEmpty()) {
            return 0;
        }
        List<CandleEvent> closedCandles = candles.stream()
                .filter(candle -> candle != null && candle.closed())
                .toList();
        if (closedCandles.isEmpty()) {
            return 0;
        }
        for (int start = 0; start < closedCandles.size(); start += BATCH_CHUNK_SIZE) {
            int end = Math.min(start + BATCH_CHUNK_SIZE, closedCandles.size());
            List<CandleEvent> chunk = closedCandles.subList(start, end);
            jdbcTemplate.batchUpdate(
                    UPSERT_CLOSED_CANDLE_SQL,
                    chunk,
                    chunk.size(),
                    (PreparedStatement statement, CandleEvent candle) -> {
                        statement.setLong(1, candle.instrumentPairId());
                        statement.setLong(2, timeframeId);
                        statement.setTimestamp(3, Timestamp.from(candle.openTime()));
                        statement.setBigDecimal(4, candle.open());
                        statement.setBigDecimal(5, candle.high());
                        statement.setBigDecimal(6, candle.low());
                        statement.setBigDecimal(7, candle.close());
                        statement.setBigDecimal(8, candle.volume());
                    }
            );
        }
        return closedCandles.size();
    }

    public Optional<InstrumentPairDescriptor> findInstrumentPairDescriptor(long instrumentPairId) {
        List<InstrumentPairDescriptor> results = jdbcTemplate.query(
                FIND_INSTRUMENT_PAIR_DESCRIPTOR_SQL,
                (resultSet, rowNum) -> {
                    BrokerCode brokerCode = BrokerCode.valueOf(resultSet.getString("code"));
                    String symbol = resultSet.getString("symbol");
                    String marketType = resultSet.getString("market_type");
                    String marketCategory = InstrumentMarketType.valueOf(marketType).marketCategory();
                    return new InstrumentPairDescriptor(brokerCode, symbol, marketCategory);
                },
                instrumentPairId
        );
        return results.stream().findFirst();
    }
}
