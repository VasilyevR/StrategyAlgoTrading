ALTER TABLE instrument_pair
    ADD COLUMN min_order_qty NUMERIC(20, 8),
    ADD COLUMN max_order_qty NUMERIC(20, 8),
    ADD COLUMN min_notional_value NUMERIC(20, 8),
    ADD CONSTRAINT chk_instrument_pair_min_order_qty_positive
        CHECK (min_order_qty IS NULL OR min_order_qty > 0),
    ADD CONSTRAINT chk_instrument_pair_max_order_qty_positive
        CHECK (max_order_qty IS NULL OR max_order_qty > 0),
    ADD CONSTRAINT chk_instrument_pair_min_notional_value_positive
        CHECK (min_notional_value IS NULL OR min_notional_value > 0),
    ADD CONSTRAINT chk_instrument_pair_order_qty_range
        CHECK (min_order_qty IS NULL OR max_order_qty IS NULL OR max_order_qty >= min_order_qty);
