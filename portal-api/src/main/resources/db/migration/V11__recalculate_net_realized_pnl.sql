WITH order_fees AS (
    SELECT
        position_id,
        COALESCE(SUM(commission), 0) AS sum_fee
    FROM orders
    WHERE position_id IS NOT NULL
      AND status = 'FILLED'
    GROUP BY position_id
)
UPDATE position p
SET
    total_commission = GREATEST(p.total_commission, COALESCE(f.sum_fee, 0)),
    realized_pnl     = p.realized_pnl - GREATEST(p.total_commission, COALESCE(f.sum_fee, 0))
FROM (SELECT id FROM position WHERE status = 'CLOSED') target
         LEFT JOIN order_fees f ON f.position_id = target.id
WHERE p.id = target.id
  AND GREATEST(p.total_commission, COALESCE(f.sum_fee, 0)) > 0;