package rv.trading.strategy.portal.event;

import rv.trading.strategy.contracts.enums.BotControlCommand;

public record AlgotradingControlRequestedEvent(long algotradingId, BotControlCommand command) {
}
