package rv.trading.strategy.portal.web.internal;

import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.InternalApiParams;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.portal.service.BrokerClientService;

@Validated
@RestController
public class InternalBrokerClientController {
    private final BrokerClientService brokerClientService;

    public InternalBrokerClientController(BrokerClientService brokerClientService) {
        this.brokerClientService = brokerClientService;
    }

    @GetMapping(InternalApiPaths.BROKER_CLIENT_CREDENTIALS)
    public EncryptedBrokerCredentialsView credentials(@PathVariable(InternalApiParams.ID_PATH_PARAM) @Positive long id) {
        return brokerClientService.encryptedCredentials(id);
    }
}
