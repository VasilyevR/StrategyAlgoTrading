package rv.trading.strategy.portal.web.internal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.portal.service.AlgotradingService;

import java.util.List;

@RestController
public class InternalSubscriptionController {
    private final AlgotradingService algotradingService;

    public InternalSubscriptionController(AlgotradingService algotradingService) {
        this.algotradingService = algotradingService;
    }

    @GetMapping(InternalApiPaths.SUBSCRIPTIONS)
    public List<MarketSubscription> subscriptions() {
        return algotradingService.activeSubscriptions();
    }
}
