ALTER TABLE bot_orchestrator_condition
    ADD COLUMN condition_group INTEGER NOT NULL DEFAULT 1;

ALTER TABLE bot_orchestrator_condition
    ADD CONSTRAINT chk_bot_orchestrator_condition_group CHECK (condition_group >= 1);
