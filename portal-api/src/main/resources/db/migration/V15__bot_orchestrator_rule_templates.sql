CREATE TABLE bot_orchestrator_rule_template (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_bot_orchestrator_rule_template_user_name UNIQUE (user_id, name)
);

CREATE TABLE bot_orchestrator_template_condition (
    id BIGSERIAL PRIMARY KEY,
    template_id BIGINT NOT NULL REFERENCES bot_orchestrator_rule_template(id) ON DELETE CASCADE,
    condition_group INTEGER NOT NULL DEFAULT 1 CHECK (condition_group >= 1),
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
