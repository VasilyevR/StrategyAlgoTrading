package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.BrokerCode;

import java.math.BigDecimal;

public record BrokerClientView(long id, BrokerCode brokerCode, String brokerName, String label, String externalAccountId,
                               String apiKeySuffix, String apiSecretSuffix, boolean paper, String status,
                               BigDecimal maxMarginUtilizationPct) {

    public BrokerClientView(
            long id,
            BrokerCode brokerCode,
            String brokerName,
            String label,
            String externalAccountId,
            String apiKeySuffix,
            String apiSecretSuffix,
            boolean paper,
            String status
    ) {
        this(id, brokerCode, brokerName, label, externalAccountId, apiKeySuffix, apiSecretSuffix, paper, status, null);
    }
}
