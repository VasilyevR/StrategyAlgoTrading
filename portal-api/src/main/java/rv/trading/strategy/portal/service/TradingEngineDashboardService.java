package rv.trading.strategy.portal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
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
    private static final Logger logger = LoggerFactory.getLogger(TradingEngineDashboardService.class);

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
        return fetchPositions(clientIds, status).value();
    }

    public PageResponse<OrderView> orders(long userId, int page, int size) {
        List<Long> clientIds = clientIds(userId);
        return fetchOrders(clientIds, page, size).value();
    }

    public PageResponse<SignalView> signals(long userId, long algotradingId, int page, int size) {
        List<Long> clientIds = clientIds(userId);
        ensureOwned(clientIds, algotradingId);
        return fetchSignals(algotradingId, page, size).value();
    }

    public DashboardData dashboard(long userId, Long algotradingId, int page, int size) {
        List<Long> clientIds = clientIds(userId);
        Result<List<PositionView>> openPositions = fetchPositions(clientIds, PositionStatus.OPEN);
        Result<List<PositionView>> closedPositions = fetchPositions(clientIds, PositionStatus.CLOSED);
        Result<PageResponse<OrderView>> orders = fetchOrders(clientIds, page, size);
        Result<PageResponse<SignalView>> signals = emptyResult(emptyPage(page, size));

        if (algotradingId != null) {
            ensureOwned(clientIds, algotradingId);
            signals = fetchSignals(algotradingId, page, size);
        }

        boolean engineOffline = openPositions.offline() || closedPositions.offline()
                || orders.offline() || signals.offline();
        return new DashboardData(openPositions.value(), closedPositions.value(), orders.value(),
                signals.value(), engineOffline);
    }

    private Result<List<PositionView>> fetchPositions(List<Long> clientIds, PositionStatus status) {
        if (clientIds.isEmpty()) {
            return emptyResult(List.of());
        }
        try {
            return new Result<>(tradingEngineClient.positions(clientIds, status), false);
        } catch (RestClientException exception) {
            logger.warn("Trading engine is unavailable while fetching positions", exception);
            return new Result<>(List.of(), true);
        }
    }

    private Result<PageResponse<OrderView>> fetchOrders(List<Long> clientIds, int page, int size) {
        if (clientIds.isEmpty()) {
            return emptyResult(emptyPage(page, size));
        }
        try {
            return new Result<>(tradingEngineClient.orders(clientIds, page, size), false);
        } catch (RestClientException exception) {
            logger.warn("Trading engine is unavailable while fetching orders", exception);
            return new Result<>(emptyPage(page, size), true);
        }
    }

    private Result<PageResponse<SignalView>> fetchSignals(long algotradingId, int page, int size) {
        try {
            return new Result<>(tradingEngineClient.signals(algotradingId, page, size), false);
        } catch (RestClientException exception) {
            logger.warn("Trading engine is unavailable while fetching signals", exception);
            return new Result<>(emptyPage(page, size), true);
        }
    }

    private void ensureOwned(List<Long> clientIds, long algotradingId) {
        boolean owned = algotradingRepository.findById(algotradingId)
                .filter(bot -> clientIds.contains(bot.getBrokerClientId())).isPresent();
        if (!owned) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Algotrading not found");
        }
    }

    private static <T> Result<T> emptyResult(T value) {
        return new Result<>(value, false);
    }

    private static <T> PageResponse<T> emptyPage(int page, int size) {
        return new PageResponse<>(List.of(), page, size, 0, 0);
    }

    private List<Long> clientIds(long userId) {
        return brokerClientRepository.findByUserId(userId).stream().map(client -> client.getId()).toList();
    }

    public record DashboardData(List<PositionView> openPositions,
                                List<PositionView> closedPositions,
                                PageResponse<OrderView> orders,
                                PageResponse<SignalView> signals,
                                boolean engineOffline) {
    }

    private record Result<T>(T value, boolean offline) {
    }
}
