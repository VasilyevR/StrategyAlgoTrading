ALTER TABLE broker DROP CONSTRAINT IF EXISTS chk_broker_code;
ALTER TABLE broker
    ADD CONSTRAINT chk_broker_code
        CHECK (code IN ('BYBIT', 'IBKR', 'BITFINEX'));

INSERT INTO broker (code, name)
VALUES ('BITFINEX', 'Bitfinex Exchange')
ON CONFLICT (code) DO NOTHING;

ALTER TABLE instrument_pair DROP CONSTRAINT chk_instrument_pair_market_type;
ALTER TABLE instrument_pair
    ADD CONSTRAINT chk_instrument_pair_market_type
        CHECK (market_type IN ('SPOT', 'LINEAR_PERPETUAL', 'STOCK', 'MARGIN'));
