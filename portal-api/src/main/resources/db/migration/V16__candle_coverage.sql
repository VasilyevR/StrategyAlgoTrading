CREATE TABLE candle_coverage (
    id                 BIGSERIAL   PRIMARY KEY,
    instrument_pair_id BIGINT      NOT NULL REFERENCES instrument_pair(id) ON DELETE CASCADE,
    timeframe_id       BIGINT      NOT NULL REFERENCES timeframe(id),
    covered_from       TIMESTAMPTZ NOT NULL,
    covered_to         TIMESTAMPTZ NOT NULL,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (covered_from < covered_to)
);

CREATE INDEX idx_candle_coverage_pair_tf_range
    ON candle_coverage (instrument_pair_id, timeframe_id, covered_from, covered_to);
