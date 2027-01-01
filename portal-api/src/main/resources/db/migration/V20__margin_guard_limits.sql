ALTER TABLE broker_client
    ADD COLUMN max_margin_utilization_pct NUMERIC(5, 2) NULL;

ALTER TABLE broker_client
    ADD CONSTRAINT chk_broker_client_max_margin_utilization_pct
        CHECK (max_margin_utilization_pct IS NULL OR (max_margin_utilization_pct > 0 AND max_margin_utilization_pct <= 100));

ALTER TABLE algotrading
    ADD COLUMN max_margin_share_pct NUMERIC(5, 2) NOT NULL DEFAULT 100.00;

ALTER TABLE algotrading
    ADD CONSTRAINT chk_algotrading_max_margin_share_pct
        CHECK (max_margin_share_pct > 0 AND max_margin_share_pct <= 100);
