package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.IndicatorCode;

public record IndicatorView(long id, IndicatorCode code, String name, String description) {
}
