package rv.trading.strategy.portal.validation;

import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;

public record AlgotradingLeverageContext(int leverage, InstrumentPairEntity pair, StrategyEntity strategy) {
}
