ALTER TABLE bot_orchestrator_rule_template
    ALTER COLUMN user_id DROP NOT NULL;

ALTER TABLE bot_orchestrator_rule_template
    ADD COLUMN description TEXT;

CREATE UNIQUE INDEX uq_public_bot_orchestrator_rule_template_name
    ON bot_orchestrator_rule_template (lower(name))
    WHERE user_id IS NULL;
