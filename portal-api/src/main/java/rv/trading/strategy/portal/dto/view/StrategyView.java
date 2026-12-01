package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record StrategyView(long id, Long ownerId, String name, String description, ExitMode exitMode,
                           Instant createdAt, Instant updatedAt, boolean editable, boolean copyAllowed,
                           List<IndicatorView> indicators) {
    public record IndicatorView(long indicatorId, String indicatorCode, String alias, IndicatorRole role,
                                int conditionGroup, Map<String, Object> params) {
    }
}
