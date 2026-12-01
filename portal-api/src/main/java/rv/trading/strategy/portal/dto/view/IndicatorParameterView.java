package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;

public record IndicatorParameterView(long id, long indicatorId, String paramKey,
                                     IndicatorParameterDataType dataType, String defaultValue,
                                     String description) {
}
