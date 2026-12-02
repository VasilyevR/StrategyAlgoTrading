package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;

import java.util.List;

public record IndicatorParameterView(long id, long indicatorId, String paramKey,
                                     IndicatorParameterDataType dataType, String defaultValue,
                                     List<String> allowedValues, String description) {
}
