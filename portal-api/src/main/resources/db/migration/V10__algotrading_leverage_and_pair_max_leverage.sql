ALTER TABLE algotrading
    ADD COLUMN leverage INTEGER NOT NULL DEFAULT 1,
    ADD CONSTRAINT chk_algotrading_leverage CHECK (leverage >= 1);

ALTER TABLE instrument_pair
    ADD COLUMN max_leverage INTEGER,
    ADD CONSTRAINT chk_instrument_pair_max_leverage CHECK (max_leverage IS NULL OR max_leverage >= 1);
