ALTER TABLE signal ADD COLUMN timeframe_code VARCHAR(16);

UPDATE signal s
SET timeframe_code = t.code
FROM algotrading a
JOIN timeframe t ON t.id = a.timeframe_id
WHERE s.algotrading_id = a.id
  AND s.timeframe_code IS NULL;

UPDATE signal SET timeframe_code = 'M1' WHERE timeframe_code IS NULL;

ALTER TABLE signal ALTER COLUMN timeframe_code SET NOT NULL;
ALTER TABLE signal ADD CONSTRAINT chk_signal_timeframe_code
    CHECK (timeframe_code IN ('M1', 'M5', 'M15', 'H1', 'H4', 'D1', 'W1'));

ALTER TABLE signal DROP CONSTRAINT uq_signal_algo_candle_type;
ALTER TABLE signal ADD CONSTRAINT uq_signal_algo_tf_candle_type
    UNIQUE (algotrading_id, timeframe_code, candle_open_time, signal_type);

CREATE TABLE bot_orchestrator_rule (
    id BIGSERIAL PRIMARY KEY,
    algotrading_id BIGINT NOT NULL UNIQUE REFERENCES algotrading(id) ON DELETE CASCADE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE bot_orchestrator_timeframe (
    id BIGSERIAL PRIMARY KEY,
    rule_id BIGINT NOT NULL REFERENCES bot_orchestrator_rule(id) ON DELETE CASCADE,
    timeframe_id BIGINT NOT NULL REFERENCES timeframe(id),
    CONSTRAINT uq_bot_orchestrator_timeframe UNIQUE (rule_id, timeframe_id)
);

CREATE TABLE bot_orchestrator_condition (
    id BIGSERIAL PRIMARY KEY,
    rule_id BIGINT NOT NULL REFERENCES bot_orchestrator_rule(id) ON DELETE CASCADE,
    left_indicator_id BIGINT NOT NULL REFERENCES indicator(id),
    left_params JSONB NOT NULL DEFAULT '{}'::jsonb,
    left_metric_key VARCHAR(64) NOT NULL,
    operator VARCHAR(16) NOT NULL CHECK (operator IN ('LT', 'LTE', 'GT', 'GTE', 'EQ')),
    right_operand_type VARCHAR(24) NOT NULL CHECK (right_operand_type IN ('THRESHOLD', 'INDICATOR_METRIC')),
    right_threshold NUMERIC(20, 8),
    right_indicator_id BIGINT REFERENCES indicator(id),
    right_params JSONB NOT NULL DEFAULT '{}'::jsonb,
    right_metric_key VARCHAR(64),
    sort_order INTEGER NOT NULL DEFAULT 0
);
