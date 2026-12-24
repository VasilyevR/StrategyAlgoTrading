package rv.trading.strategy.portal.dto.dashboard;

import java.util.Locale;

public enum AccountMode {
    REAL,
    DEMO;

    public static AccountMode parse(String rawMode) {
        if (rawMode == null || rawMode.isBlank()) {
            return null;
        }
        String normalized = rawMode.trim().toUpperCase(Locale.ROOT);
        for (AccountMode mode : values()) {
            if (mode.name().equals(normalized)) {
                return mode;
            }
        }
        return null;
    }
}
