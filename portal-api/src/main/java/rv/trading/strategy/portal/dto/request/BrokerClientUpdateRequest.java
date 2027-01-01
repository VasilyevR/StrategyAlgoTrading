package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.math.BigDecimal;

public record BrokerClientUpdateRequest(
        @NotNull BrokerCode brokerCode,
        @NotBlank @Size(max = 100) String label,
        @Size(max = 64) String externalAccountId,
        String apiKey,
        String apiSecret,
        Boolean paper,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal maxMarginUtilizationPct
) {
}
