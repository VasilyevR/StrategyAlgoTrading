package rv.trading.strategy.portal.dto.dashboard;

public record ClientDisplay(
        String label,
        String brokerName
) {
    public String displayName() {
        boolean hasBrokerName = brokerName != null && !brokerName.isBlank();
        boolean hasLabel = label != null && !label.isBlank();
        if (hasBrokerName && hasLabel) {
            return brokerName.trim() + " · " + label.trim();
        }
        if (hasBrokerName) {
            return brokerName.trim();
        }
        return hasLabel ? label.trim() : "";
    }
}
