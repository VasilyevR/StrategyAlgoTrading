package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.BrokerCode;

public record BrokerClientRequest(
        @NotNull BrokerCode brokerCode,
        @NotBlank @Size(max = 100) String label,
        @Size(max = 64) String externalAccountId,
        @NotBlank String apiKey,
        @NotBlank String apiSecret,
        boolean paper
) {
}
