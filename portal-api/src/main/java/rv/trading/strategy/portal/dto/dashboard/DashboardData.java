package rv.trading.strategy.portal.dto.dashboard;

import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.util.List;
import java.util.Map;

public record DashboardData(
        List<PositionView> openPositions,
        List<PositionView> closedPositions,
        PageResponse<OrderView> orders,
        PageResponse<SignalView> signals,
        boolean engineOffline,
        AccountMode activeMode,
        boolean hasRealAccounts,
        boolean hasDemoAccounts,
        List<BrokerOption> availableBrokers,
        BrokerCode selectedBroker,
        List<Long> clientIds,
        Long selectedBotId,
        List<CurrencyPnlSummary> pnlSummaries,
        Map<Long, ClientDisplay> accountLabels,
        Map<Long, String> instrumentPairLabels
) {
}
