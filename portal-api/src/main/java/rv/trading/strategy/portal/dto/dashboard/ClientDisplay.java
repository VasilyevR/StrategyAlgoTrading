package rv.trading.strategy.portal.dto.dashboard;

public record ClientDisplay(
        String label,
        String brokerName
) {
    public String displayName() {
        if (brokerName == null || brokerName.isBlank()) {
            return label;
        }
        return brokerName + " · " + label;
    }
}
