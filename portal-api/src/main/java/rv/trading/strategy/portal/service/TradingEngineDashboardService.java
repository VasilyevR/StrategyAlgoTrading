package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TradingEngineDashboardService {
    private final TradingEngineClient tradingEngineClient;

    private final BrokerClientRepository brokerClientRepository;

    private final AlgotradingRepository algotradingRepository;

    public TradingEngineDashboardService(TradingEngineClient tradingEngineClient,
                                         BrokerClientRepository brokerClientRepository,
                                         AlgotradingRepository algotradingRepository) {
        this.tradingEngineClient = tradingEngineClient;
        this.brokerClientRepository = brokerClientRepository;
        this.algotradingRepository = algotradingRepository;
    }

    public List<PositionView> positions(long userId, PositionStatus status) {
        List<Long> clientIds = clientIds(userId);
        return clientIds.isEmpty() ? List.of() : tradingEngineClient.positions(clientIds, status);
    }

    public PageResponse<OrderView> orders(long userId, int page, int size) {
        List<Long> clientIds = clientIds(userId);
        return clientIds.isEmpty() ? new PageResponse<>(List.of(), page, size, 0, 0)
                : tradingEngineClient.orders(clientIds, page, size);
    }

    public PageResponse<SignalView> signals(long userId, long algotradingId, int page, int size) {
        List<Long> clientIds = clientIds(userId);
        boolean owned = algotradingRepository.findById(algotradingId)
                .filter(bot -> clientIds.contains(bot.getBrokerClientId())).isPresent();
        if (!owned) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Algotrading not found");
        }
        return tradingEngineClient.signals(algotradingId, page, size);
    }

    private List<Long> clientIds(long userId) {
        return brokerClientRepository.findByUserId(userId).stream().map(client -> client.getId()).toList();
    }
}
