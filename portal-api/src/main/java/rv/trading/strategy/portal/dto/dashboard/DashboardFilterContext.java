package rv.trading.strategy.portal.dto.dashboard;

import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.List;
import java.util.Map;

public record DashboardFilterContext(
        AccountMode activeMode,
        boolean hasRealAccounts,
        boolean hasDemoAccounts,
        List<BrokerOption> availableBrokers,
        BrokerCode selectedBroker,
        List<Long> clientIds,
        Map<Long, ClientDisplay> accountLabels
) {
}
