package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.BrokerCode;

import java.math.BigDecimal;

public record BrokerClientRequest(
        @NotNull BrokerCode brokerCode,
        @NotBlank @Size(max = 100) String label,
        @Size(max = 64) String externalAccountId,
        @NotBlank String apiKey,
        @NotBlank String apiSecret,
        Boolean paper,
        @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") BigDecimal maxMarginUtilizationPct
) {

    public BrokerClientRequest(
            BrokerCode brokerCode,
            String label,
            String externalAccountId,
            String apiKey,
            String apiSecret,
            Boolean paper
    ) {
        this(brokerCode, label, externalAccountId, apiKey, apiSecret, paper, null);
    }
}
