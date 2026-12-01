package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.BrokerCode;

public record BrokerRequest(@NotNull BrokerCode code, @NotNull @Size(max = 100) String name) {
}
