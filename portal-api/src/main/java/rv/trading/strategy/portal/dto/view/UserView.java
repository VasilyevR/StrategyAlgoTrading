package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.PortalRole;

public record UserView(long id, String login, PortalRole role, boolean enabled) {
}
