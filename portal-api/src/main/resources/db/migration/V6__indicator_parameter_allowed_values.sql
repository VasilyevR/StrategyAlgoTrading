ALTER TABLE indicator_parameter
    ADD COLUMN allowed_values JSONB;

UPDATE indicator_parameter
SET allowed_values = '["TREND", "CONTRARIAN_EXTREME"]'::jsonb
WHERE indicator_id = (SELECT id FROM indicator WHERE code = 'SAR')
  AND param_key = 'mode';

UPDATE indicator_parameter
SET allowed_values = '["CROSS", "THRESHOLD"]'::jsonb
WHERE indicator_id = (SELECT id FROM indicator WHERE code = 'CCI')
  AND param_key = 'conditionType';

INSERT INTO indicator_parameter (indicator_id, param_key, data_type, default_value, allowed_values, description)
SELECT id, 'conditionType', 'STRING', 'CROSS', '["CROSS", "THRESHOLD"]'::jsonb, 'Signal mode (CROSS or THRESHOLD)' FROM indicator WHERE code = 'MACD'
UNION ALL
SELECT id, 'line', 'STRING', 'SIGNAL', '["SIGNAL", "MACD", "HISTOGRAM"]'::jsonb, 'Evaluated MACD line (SIGNAL, MACD, or HISTOGRAM)' FROM indicator WHERE code = 'MACD'
UNION ALL
SELECT id, 'lowThreshold', 'DECIMAL', '0.0', NULL, 'Lower threshold in THRESHOLD mode' FROM indicator WHERE code = 'MACD'
UNION ALL
SELECT id, 'highThreshold', 'DECIMAL', '0.0', NULL, 'Upper threshold in THRESHOLD mode' FROM indicator WHERE code = 'MACD'
UNION ALL
SELECT id, 'conditionType', 'STRING', 'THRESHOLD', '["CROSS", "THRESHOLD"]'::jsonb, 'Signal mode (CROSS or THRESHOLD)' FROM indicator WHERE code = 'CMF'
UNION ALL
SELECT id, 'conditionType', 'STRING', 'CROSS', '["CROSS", "THRESHOLD"]'::jsonb, 'Signal mode (CROSS or THRESHOLD)' FROM indicator WHERE code = 'AO'
UNION ALL
SELECT id, 'lowThreshold', 'DECIMAL', '0.0', NULL, 'Lower threshold in THRESHOLD mode' FROM indicator WHERE code = 'AO'
UNION ALL
SELECT id, 'highThreshold', 'DECIMAL', '0.0', NULL, 'Upper threshold in THRESHOLD mode' FROM indicator WHERE code = 'AO'
UNION ALL
SELECT id, 'conditionType', 'STRING', 'THRESHOLD', '["CROSS", "THRESHOLD"]'::jsonb, 'Signal mode (CROSS or THRESHOLD)' FROM indicator WHERE code = 'ULTOSC'
UNION ALL
SELECT id, 'conditionType', 'STRING', 'RANGE', '["CROSS", "RANGE"]'::jsonb, 'Signal mode (CROSS or RANGE)' FROM indicator WHERE code = 'ROC'
ON CONFLICT (indicator_id, param_key) DO NOTHING;
