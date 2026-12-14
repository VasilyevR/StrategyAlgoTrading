ALTER TABLE algotrading DROP CONSTRAINT chk_algotrading_status;

ALTER TABLE algotrading
    ADD CONSTRAINT chk_algotrading_status CHECK (status IN ('ACTIVE', 'STOPPED', 'ERROR', 'ARCHIVED'));

ALTER TABLE algotrading
    ADD COLUMN archived_at TIMESTAMPTZ;

ALTER TABLE position
    ADD COLUMN algotrading_id BIGINT REFERENCES algotrading(id);

CREATE INDEX idx_position_algotrading_id ON position (algotrading_id);

UPDATE position p
SET algotrading_id = sub.algotrading_id
FROM (
    SELECT DISTINCT ON (position_id) position_id, algotrading_id
    FROM orders
    WHERE position_id IS NOT NULL AND algotrading_id IS NOT NULL
    ORDER BY position_id, created_at ASC, id ASC
) sub
WHERE p.id = sub.position_id
  AND p.algotrading_id IS NULL;
