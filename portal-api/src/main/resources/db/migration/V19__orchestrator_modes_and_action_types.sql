ALTER TABLE bot_orchestrator_rule
    ADD COLUMN mode VARCHAR(32) NOT NULL DEFAULT 'PRIORITY_STICKY',
    ADD COLUMN observer_timeframe_id BIGINT REFERENCES timeframe(id),
    ADD CONSTRAINT chk_bot_orchestrator_rule_mode
        CHECK (mode IN ('PRIORITY_STICKY', 'PRIORITY_FALLBACK', 'STEP_LADDER')),
    ADD CONSTRAINT chk_bot_orchestrator_rule_step_ladder_observer
        CHECK (mode <> 'STEP_LADDER' OR observer_timeframe_id IS NOT NULL);

ALTER TABLE bot_orchestrator_rule_template
    ADD COLUMN mode VARCHAR(32) NOT NULL DEFAULT 'PRIORITY_STICKY',
    ADD COLUMN observer_timeframe_id BIGINT REFERENCES timeframe(id),
    ADD CONSTRAINT chk_bot_orchestrator_rule_template_mode
        CHECK (mode IN ('PRIORITY_STICKY', 'PRIORITY_FALLBACK', 'STEP_LADDER')),
    ADD CONSTRAINT chk_bot_orchestrator_rule_template_step_ladder_observer
        CHECK (mode <> 'STEP_LADDER' OR observer_timeframe_id IS NOT NULL);

ALTER TABLE bot_orchestrator_condition
    ADD COLUMN action_type VARCHAR(16) NOT NULL DEFAULT 'ACTIVATE',
    ADD CONSTRAINT chk_bot_orchestrator_condition_action_type
        CHECK (action_type IN ('ACTIVATE', 'STEP_UP', 'STEP_DOWN', 'PAUSE'));

ALTER TABLE bot_orchestrator_template_condition
    ADD COLUMN action_type VARCHAR(16) NOT NULL DEFAULT 'ACTIVATE',
    ADD CONSTRAINT chk_bot_orchestrator_template_condition_action_type
        CHECK (action_type IN ('ACTIVATE', 'STEP_UP', 'STEP_DOWN', 'PAUSE'));
