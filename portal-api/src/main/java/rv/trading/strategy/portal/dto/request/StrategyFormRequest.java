package rv.trading.strategy.portal.dto.request;

import org.springframework.util.MultiValueMap;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;

import java.util.List;

public record StrategyFormRequest(
        String name,
        String description,
        ExitMode exitMode,
        List<Long> indicatorIds,
        List<String> aliases,
        List<IndicatorRole> roles,
        List<Integer> conditionGroups,
        MultiValueMap<String, String> form
) {
}
