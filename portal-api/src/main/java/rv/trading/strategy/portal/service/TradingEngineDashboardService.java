package rv.trading.strategy.portal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.dto.dashboard.*;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentRepository;
import rv.trading.strategy.portal.mapper.InstrumentPairMapper;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TradingEngineDashboardService {
    private static final String UNKNOWN_CURRENCY = "UNKNOWN";

    private final TradingEngineClient tradingEngineClient;

    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final AlgotradingRepository algotradingRepository;

    private final InstrumentPairRepository instrumentPairRepository;

    private final InstrumentPairMapper instrumentPairMapper;

    private final InstrumentRepository instrumentRepository;

    public static BrokerCode parseBroker(String rawBroker) {
        if (rawBroker == null || rawBroker.isBlank()) {
            return null;
        }
        String normalized = rawBroker.trim().toUpperCase(Locale.ROOT);
        for (BrokerCode code : BrokerCode.values()) {
            if (code.name().equals(normalized)) {
                return code;
            }
        }
        return null;
    }

    public DashboardPositionsData positions(long userId,
                                            PositionStatus status,
                                            AccountMode requestedMode,
                                            BrokerCode requestedBroker) {
        DashboardFilterContext context = resolveFilterContext(userId, requestedMode, requestedBroker);
        EngineFetchResult<List<PositionView>> positions = fetchPositions(context.clientIds(), status);
        return new DashboardPositionsData(positions.value(), context.activeMode(), context.selectedBroker(),
                context.accountLabels(), instrumentPairLabels(pairIds(positions.value(), List.of())));
    }

    public DashboardOrdersData orders(long userId,
                                      int page,
                                      int size,
                                      AccountMode requestedMode,
                                      BrokerCode requestedBroker) {
        DashboardFilterContext context = resolveFilterContext(userId, requestedMode, requestedBroker);
        EngineFetchResult<PageResponse<OrderView>> orders = fetchOrders(context.clientIds(), page, size);
        return new DashboardOrdersData(orders.value(), context.activeMode(), context.selectedBroker(),
                context.accountLabels(), instrumentPairLabels(pairIds(List.of(), orders.value().content())));
    }

    public PageResponse<SignalView> signals(long userId, long algotradingId, int page, int size) {
        List<Long> clientIds = clientIds(userId);
        ensureOwned(clientIds, algotradingId);
        return fetchSignals(algotradingId, page, size).value();
    }

    public DashboardData dashboard(long userId,
                                   Long algotradingId,
                                   int page,
                                   int size,
                                   AccountMode requestedMode,
                                   BrokerCode requestedBroker) {
        DashboardFilterContext context = resolveFilterContext(userId, requestedMode, requestedBroker);
        List<Long> clientIds = context.clientIds();
        EngineFetchResult<List<PositionView>> openPositions = fetchPositions(clientIds, PositionStatus.OPEN);
        EngineFetchResult<List<PositionView>> closedPositions = fetchPositions(clientIds, PositionStatus.CLOSED);
        EngineFetchResult<PageResponse<OrderView>> orders = fetchOrders(clientIds, page, size);
        EngineFetchResult<PageResponse<SignalView>> signals = emptyResult(emptyPage(page, size));
        Long selectedBotId = null;

        if (algotradingId != null && isOwned(clientIds, algotradingId)) {
            selectedBotId = algotradingId;
            signals = fetchSignals(algotradingId, page, size);
        }

        List<CurrencyPnlSummary> pnlSummaries = summarizePnlByCurrency(closedPositions.value());
        Map<Long, String> instrumentPairLabels = instrumentPairLabels(pairIds(
                openPositions.value(), closedPositions.value(), orders.value().content()));
        boolean engineOffline = openPositions.offline() || closedPositions.offline()
                || orders.offline() || signals.offline();
        return new DashboardData(
                openPositions.value(),
                closedPositions.value(),
                orders.value(),
                signals.value(),
                engineOffline,
                context.activeMode(),
                context.hasRealAccounts(),
                context.hasDemoAccounts(),
                context.availableBrokers(),
                context.selectedBroker(),
                clientIds,
                selectedBotId,
                pnlSummaries,
                context.accountLabels(),
                instrumentPairLabels
        );
    }

    private DashboardFilterContext resolveFilterContext(long userId,
                                                        AccountMode requestedMode,
                                                        BrokerCode requestedBroker) {
        List<BrokerClientEntity> allClients = brokerClientRepository.findByUserId(userId);
        Map<Long, BrokerEntity> brokersById = loadBrokers(allClients);
        boolean hasRealAccounts = allClients.stream().anyMatch(client -> !client.isPaper());
        boolean hasDemoAccounts = allClients.stream().anyMatch(BrokerClientEntity::isPaper);
        AccountMode activeMode = resolveActiveMode(requestedMode, hasRealAccounts);
        List<BrokerClientEntity> modeClients = allClients.stream()
                .filter(client -> matchesMode(client, activeMode))
                .toList();
        List<BrokerOption> availableBrokers = buildAvailableBrokers(modeClients, brokersById);
        BrokerCode selectedBroker = resolveSelectedBroker(requestedBroker, availableBrokers);
        List<Long> filteredClientIds = modeClients.stream()
                .filter(client -> matchesBroker(client, selectedBroker, brokersById))
                .map(BrokerClientEntity::getId)
                .toList();
        Map<Long, ClientDisplay> accountLabels = buildAccountLabels(allClients, brokersById);
        return new DashboardFilterContext(activeMode, hasRealAccounts, hasDemoAccounts, availableBrokers,
                selectedBroker, filteredClientIds, accountLabels);
    }

    private Map<Long, BrokerEntity> loadBrokers(List<BrokerClientEntity> clients) {
        Set<Long> brokerIds = clients.stream()
                .map(BrokerClientEntity::getBrokerId)
                .collect(Collectors.toSet());
        if (brokerIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, BrokerEntity> brokersById = new LinkedHashMap<>();
        for (BrokerEntity broker : brokerRepository.findAllById(brokerIds)) {
            brokersById.put(broker.getId(), broker);
        }
        return brokersById;
    }

    private static AccountMode resolveActiveMode(AccountMode requestedMode, boolean hasRealAccounts) {
        if (requestedMode != null) {
            return requestedMode;
        }
        return hasRealAccounts ? AccountMode.REAL : AccountMode.DEMO;
    }

    private static boolean matchesMode(BrokerClientEntity client, AccountMode activeMode) {
        return client.isPaper() == (activeMode == AccountMode.DEMO);
    }

    private static List<BrokerOption> buildAvailableBrokers(List<BrokerClientEntity> modeClients,
                                                            Map<Long, BrokerEntity> brokersById) {
        Map<BrokerCode, BrokerOption> unique = new LinkedHashMap<>();
        for (BrokerClientEntity client : modeClients) {
            BrokerEntity broker = brokersById.get(client.getBrokerId());
            if (broker == null) {
                continue;
            }
            unique.putIfAbsent(broker.getCode(), new BrokerOption(broker.getCode(), broker.getName()));
        }
        return unique.values().stream()
                .sorted(Comparator.comparing(BrokerOption::name)
                        .thenComparing(option -> option.code().name()))
                .toList();
    }

    private static BrokerCode resolveSelectedBroker(BrokerCode requestedBroker,
                                                    List<BrokerOption> availableBrokers) {
        if (requestedBroker == null) {
            return null;
        }
        boolean available = availableBrokers.stream()
                .anyMatch(option -> option.code() == requestedBroker);
        return available ? requestedBroker : null;
    }

    private static boolean matchesBroker(BrokerClientEntity client,
                                         BrokerCode selectedBroker,
                                         Map<Long, BrokerEntity> brokersById) {
        if (selectedBroker == null) {
            return true;
        }
        BrokerEntity broker = brokersById.get(client.getBrokerId());
        return broker != null && broker.getCode() == selectedBroker;
    }

    private static Map<Long, ClientDisplay> buildAccountLabels(List<BrokerClientEntity> clients,
                                                               Map<Long, BrokerEntity> brokersById) {
        Map<Long, ClientDisplay> labels = new LinkedHashMap<>();
        for (BrokerClientEntity client : clients) {
            BrokerEntity broker = brokersById.get(client.getBrokerId());
            String brokerName = broker != null ? broker.getName() : "";
            labels.put(client.getId(), new ClientDisplay(client.getLabel(), brokerName));
        }
        return labels;
    }

    private List<CurrencyPnlSummary> summarizePnlByCurrency(List<PositionView> closedPositions) {
        if (closedPositions.isEmpty()) {
            return List.of();
        }
        Map<Long, String> quoteCurrenciesByPairId = loadQuoteCurrencies(closedPositions);
        Map<String, CurrencyPnlSummary> grouped = new TreeMap<>();
        for (PositionView position : closedPositions) {
            String currency = resolveCurrency(position, quoteCurrenciesByPairId);
            BigDecimal realizedPnl = zeroIfNull(position.realizedPnl());
            BigDecimal commission = zeroIfNull(position.totalCommission());
            CurrencyPnlSummary entry = new CurrencyPnlSummary(currency, 1L, realizedPnl, commission);
            grouped.merge(currency, entry, CurrencyPnlSummary::merge);
        }
        return List.copyOf(grouped.values());
    }

    private Map<Long, String> loadQuoteCurrencies(List<PositionView> closedPositions) {
        Set<Long> pairIds = closedPositions.stream()
                .map(PositionView::instrumentPairId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (pairIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> quoteInstrumentIdsByPairId = new LinkedHashMap<>();
        for (InstrumentPairEntity pair : instrumentPairRepository.findAllById(pairIds)) {
            if (pair.getQuoteInstrumentId() != null) {
                quoteInstrumentIdsByPairId.put(pair.getId(), pair.getQuoteInstrumentId());
            }
        }
        if (quoteInstrumentIdsByPairId.isEmpty()) {
            return Map.of();
        }
        Set<Long> quoteInstrumentIds = Set.copyOf(quoteInstrumentIdsByPairId.values());
        Map<Long, String> symbolsByInstrumentId = new LinkedHashMap<>();
        for (InstrumentEntity instrument : instrumentRepository.findAllById(quoteInstrumentIds)) {
            symbolsByInstrumentId.put(instrument.getId(), instrument.getSymbol());
        }
        Map<Long, String> result = new LinkedHashMap<>();
        for (Map.Entry<Long, Long> entry : quoteInstrumentIdsByPairId.entrySet()) {
            String symbol = symbolsByInstrumentId.get(entry.getValue());
            if (symbol != null && !symbol.isBlank()) {
                result.put(entry.getKey(), normalizeCurrency(symbol));
            }
        }
        return result;
    }

    private Map<Long, String> instrumentPairLabels(List<Long> instrumentPairIds) {
        Set<Long> distinctIds = instrumentPairIds.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        return instrumentPairMapper.toLabelsById(instrumentPairRepository.findAllById(distinctIds));
    }

    private static List<Long> pairIds(List<PositionView> positions, List<OrderView> orders) {
        return Stream.concat(
                        positions.stream().map(PositionView::instrumentPairId),
                        orders.stream().map(OrderView::instrumentPairId))
                .toList();
    }

    private static List<Long> pairIds(List<PositionView> openPositions,
                                      List<PositionView> closedPositions,
                                      List<OrderView> orders) {
        return Stream.concat(
                        Stream.concat(
                                openPositions.stream().map(PositionView::instrumentPairId),
                                closedPositions.stream().map(PositionView::instrumentPairId)),
                        orders.stream().map(OrderView::instrumentPairId))
                .toList();
    }

    private static String resolveCurrency(PositionView position,
                                          Map<Long, String> quoteCurrenciesByPairId) {
        String quoteCurrency = quoteCurrenciesByPairId.get(position.instrumentPairId());
        if (quoteCurrency != null && !quoteCurrency.isBlank()) {
            return quoteCurrency;
        }
        return normalizeCurrency(position.currency());
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return UNKNOWN_CURRENCY;
        }
        return currency.trim().toUpperCase(Locale.ROOT);
    }

    private EngineFetchResult<List<PositionView>> fetchPositions(List<Long> clientIds, PositionStatus status) {
        if (clientIds.isEmpty()) {
            return emptyResult(List.of());
        }
        try {
            return new EngineFetchResult<>(tradingEngineClient.positions(clientIds, status), false);
        } catch (RestClientException exception) {
            log.warn("Trading engine is unavailable while fetching positions", exception);
            return new EngineFetchResult<>(List.of(), true);
        }
    }

    private EngineFetchResult<PageResponse<OrderView>> fetchOrders(List<Long> clientIds, int page, int size) {
        if (clientIds.isEmpty()) {
            return emptyResult(emptyPage(page, size));
        }
        try {
            return new EngineFetchResult<>(tradingEngineClient.orders(clientIds, page, size), false);
        } catch (RestClientException exception) {
            log.warn("Trading engine is unavailable while fetching orders", exception);
            return new EngineFetchResult<>(emptyPage(page, size), true);
        }
    }

    private EngineFetchResult<PageResponse<SignalView>> fetchSignals(long algotradingId, int page, int size) {
        try {
            return new EngineFetchResult<>(tradingEngineClient.signals(algotradingId, page, size), false);
        } catch (RestClientException exception) {
            log.warn("Trading engine is unavailable while fetching signals", exception);
            return new EngineFetchResult<>(emptyPage(page, size), true);
        }
    }

    private void ensureOwned(List<Long> clientIds, long algotradingId) {
        if (!isOwned(clientIds, algotradingId)) {
            throw new ResourceNotFoundException("Algotrading not found");
        }
    }

    private boolean isOwned(List<Long> clientIds, long algotradingId) {
        if (clientIds.isEmpty()) {
            return false;
        }
        return algotradingRepository.findById(algotradingId)
                .filter(bot -> clientIds.contains(bot.getBrokerClientId()))
                .isPresent();
    }

    private static <T> EngineFetchResult<T> emptyResult(T value) {
        return new EngineFetchResult<>(value, false);
    }

    private static <T> PageResponse<T> emptyPage(int page, int size) {
        return new PageResponse<>(List.of(), page, size, 0, 0);
    }

    private List<Long> clientIds(long userId) {
        return brokerClientRepository.findByUserId(userId).stream()
                .map(BrokerClientEntity::getId)
                .toList();
    }
}
