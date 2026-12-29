package rv.trading.strategy.portal.dto.dashboard;

import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.List;
import java.util.Map;

public record DashboardPositionsData(
        List<PositionView> positions,
        AccountMode activeMode,
        BrokerCode selectedBroker,
        Map<Long, ClientDisplay> accountLabels,
        Map<Long, String> instrumentPairLabels
) {
}
