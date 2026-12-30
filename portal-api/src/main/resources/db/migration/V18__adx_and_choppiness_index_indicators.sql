INSERT INTO indicator (code, name, description) VALUES
    ('ADX', 'Average Directional Index', 'Trend strength from smoothed directional movement (non-directional)'),
    ('CHOP', 'Choppiness Index', 'Trending versus sideways market on a 0-100 scale');

INSERT INTO indicator_parameter (indicator_id, param_key, data_type, default_value, description)
SELECT id, 'period', 'INT', '14', 'ADX smoothing period' FROM indicator WHERE code = 'ADX'
UNION ALL
SELECT id, 'trendThreshold', 'DECIMAL', '25.0', 'ADX at or above this value marks a trend' FROM indicator WHERE code = 'ADX'
UNION ALL
SELECT id, 'period', 'INT', '14', 'CHOP lookback period (at least 2)' FROM indicator WHERE code = 'CHOP'
UNION ALL
SELECT id, 'trendThreshold', 'DECIMAL', '38.2', 'CHOP at or below this value marks a trend' FROM indicator WHERE code = 'CHOP';
