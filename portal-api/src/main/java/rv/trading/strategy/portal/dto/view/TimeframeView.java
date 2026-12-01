package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.TimeframeCode;

public record TimeframeView(long id, TimeframeCode code, int durationSeconds) {
}
