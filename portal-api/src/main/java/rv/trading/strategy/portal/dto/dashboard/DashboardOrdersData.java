package rv.trading.strategy.portal.dto.dashboard;

import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.Map;

public record DashboardOrdersData(
        PageResponse<OrderView> orders,
        AccountMode activeMode,
        BrokerCode selectedBroker,
        Map<Long, ClientDisplay> accountLabels,
        Map<Long, String> instrumentPairLabels
) {
}
