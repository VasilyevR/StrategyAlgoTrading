package rv.trading.strategy.portal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyIndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.event.AlgotradingControlRequestedEvent;
import rv.trading.strategy.portal.mapper.AlgotradingMapper;
import rv.trading.strategy.portal.mapper.StrategyMapper;
import rv.trading.strategy.portal.validation.AlgotradingLeverageContext;
import rv.trading.strategy.portal.validation.BotNoOpenExecutionConstraint;
import rv.trading.strategy.portal.validation.BotNotActiveConstraint;
import rv.trading.strategy.portal.validation.BotNotArchivedConstraint;
import rv.trading.strategy.portal.validation.LeveragedExitModeConstraint;
import rv.trading.strategy.portal.validation.LeveragedMarketTypeConstraint;
import rv.trading.strategy.portal.validation.MaxPairLeverageConstraint;
import rv.trading.strategy.portal.validation.MinimumLeverageConstraint;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional
public class AlgotradingService {
    private static final String NOT_FOUND = "Algotrading not found";

    private static final String EXECUTION_SUMMARY_UNAVAILABLE =
            "Bot execution state could not be verified because the trading engine is unavailable. Try again later.";

    private static final List<BusinessConstraint<AlgotradingLeverageContext>> LEVERAGE_CONSTRAINTS = List.of(
            new MinimumLeverageConstraint(),
            new LeveragedMarketTypeConstraint(),
            new MaxPairLeverageConstraint(),
            new LeveragedExitModeConstraint()
    );

    private final AlgotradingRepository algotradingRepository;

    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final InstrumentPairRepository instrumentPairRepository;

    private final TimeframeRepository timeframeRepository;

    private final StrategyIndicatorRepository strategyIndicatorRepository;

    private final IndicatorRepository indicatorRepository;

    private final StrategyService strategyService;

    private final ApplicationEventPublisher eventPublisher;

    private final AlgotradingMapper algotradingMapper;

    private final StrategyMapper strategyMapper;

    private final TradingEngineClient tradingEngineClient;

    private final BotOrchestratorService botOrchestratorService;

    public AlgotradingService(AlgotradingRepository algotradingRepository,
                              BrokerClientRepository brokerClientRepository,
                              BrokerRepository brokerRepository,
                              InstrumentPairRepository instrumentPairRepository,
                              TimeframeRepository timeframeRepository,
                              StrategyIndicatorRepository strategyIndicatorRepository,
                              IndicatorRepository indicatorRepository,
                              StrategyService strategyService,
                              ApplicationEventPublisher eventPublisher,
                              AlgotradingMapper algotradingMapper,
                              StrategyMapper strategyMapper,
                              TradingEngineClient tradingEngineClient,
                              BotOrchestratorService botOrchestratorService) {
        this.algotradingRepository = algotradingRepository;
        this.brokerClientRepository = brokerClientRepository;
        this.brokerRepository = brokerRepository;
        this.instrumentPairRepository = instrumentPairRepository;
        this.timeframeRepository = timeframeRepository;
        this.strategyIndicatorRepository = strategyIndicatorRepository;
        this.indicatorRepository = indicatorRepository;
        this.strategyService = strategyService;
        this.eventPublisher = eventPublisher;
        this.algotradingMapper = algotradingMapper;
        this.strategyMapper = strategyMapper;
        this.tradingEngineClient = tradingEngineClient;
        this.botOrchestratorService = botOrchestratorService;
    }

    public AlgotradingView create(long userId, AlgotradingRequest request) {
        ensureOwnedBrokerClient(userId, request.brokerClientId());
        ensureExecutableStrategy(userId, request.strategyId());
        InstrumentPairEntity pair = requireInstrumentPair(request.instrumentPairId());
        requireTimeframe(request.timeframeId());
        int leverage = Objects.requireNonNullElse(request.leverage(), 1);
        StrategyEntity strategy = leverage > 1 ? strategyService.findVisibleByIdForRuntime(request.strategyId()) : null;
        BusinessValidationChain.validate(new AlgotradingLeverageContext(leverage, pair, strategy), LEVERAGE_CONSTRAINTS);
        AlgotradingEntity entity = algotradingMapper.toEntity(request);
        entity.setStatus(AlgotradingStatus.STOPPED);
        entity.setCreatedAt(Instant.now());
        entity.setUpdatedAt(entity.getCreatedAt());
        AlgotradingEntity saved = algotradingRepository.save(entity);
        eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(saved.getId(), BotControlCommand.STOP));
        return algotradingMapper.toView(saved);
    }

    public AlgotradingView update(long userId, long id, AlgotradingRequest request) {
        AlgotradingEntity entity = findOwned(userId, id);
        BusinessValidationChain.validate(entity, new BotNotArchivedConstraint());
        boolean subscriptionChanged = isSubscriptionChanged(entity, request);
        ensureOwnedBrokerClient(userId, request.brokerClientId());
        ensureExecutableStrategy(userId, request.strategyId());
        InstrumentPairEntity pair = requireInstrumentPair(request.instrumentPairId());
        requireTimeframe(request.timeframeId());
        int leverage = Objects.requireNonNullElse(request.leverage(), 1);
        StrategyEntity strategy = leverage > 1 ? strategyService.findVisibleByIdForRuntime(request.strategyId()) : null;
        BusinessValidationChain.validate(new AlgotradingLeverageContext(leverage, pair, strategy), LEVERAGE_CONSTRAINTS);
        algotradingMapper.updateEntity(request, entity);
        entity.setUpdatedAt(Instant.now());
        AlgotradingEntity saved = algotradingRepository.save(entity);
        if (subscriptionChanged && saved.getStatus() != AlgotradingStatus.ACTIVE) {
            eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(saved.getId(), BotControlCommand.STOP));
        }
        return algotradingMapper.toView(saved);
    }

    public AlgotradingView updateParameters(long userId, long id, AlgotradingParametersRequest request) {
        AlgotradingEntity entity = findOwned(userId, id);
        BusinessValidationChain.validate(entity, new BotNotArchivedConstraint());

        int leverage = Objects.requireNonNullElse(request.leverage(), 1);
        InstrumentPairEntity pair = leverage > 1 ? requireInstrumentPair(entity.getInstrumentPairId()) : null;
        StrategyEntity strategy = leverage > 1 ? strategyService.findVisibleByIdForRuntime(entity.getStrategyId()) : null;
        BusinessValidationChain.validate(new AlgotradingLeverageContext(leverage, pair, strategy), LEVERAGE_CONSTRAINTS);

        boolean leverageChanged = !Objects.equals(Objects.requireNonNullElse(entity.getLeverage(), 1), leverage);
        if (leverageChanged && entity.getStatus() == AlgotradingStatus.ACTIVE) {
            BotExecutionSummaryView summary = fetchExecutionSummary(entity.getId());
            BusinessValidationChain.validate(
                    summary,
                    new BotNoOpenExecutionConstraint(PortalBusinessError.LEVERAGE_CHANGE_REQUIRES_FLAT)
            );
        }

        algotradingMapper.updateParameters(request, entity);
        entity.setUpdatedAt(Instant.now());
        AlgotradingEntity saved = algotradingRepository.save(entity);
        if (saved.getStatus() == AlgotradingStatus.ACTIVE) {
            eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(saved.getId(), BotControlCommand.RELOAD_PARAMS));
        }
        return algotradingMapper.toView(saved);
    }

    public AlgotradingView archive(long userId, long id) {
        AlgotradingEntity entity = findOwned(userId, id);
        if (entity.getStatus() == AlgotradingStatus.ARCHIVED) {
            return algotradingMapper.toView(entity);
        }
        ensureCanArchiveOrDelete(entity);
        return archiveEntity(entity);
    }

    public void delete(long userId, long id) {
        AlgotradingEntity entity = findOwned(userId, id);
        BusinessValidationChain.validate(
                entity,
                new BotNotArchivedConstraint(PortalBusinessError.BOT_ARCHIVED_CANNOT_DELETE)
        );
        BotExecutionSummaryView summary = ensureCanArchiveOrDelete(entity);
        if (summary.hasHistory()) {
            archiveEntity(entity);
            return;
        }
        algotradingRepository.delete(entity);
        eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(id, BotControlCommand.STOP));
    }

    @Transactional(readOnly = true)
    public List<AlgotradingView> list(long userId) {
        return list(userId, false);
    }

    @Transactional(readOnly = true)
    public List<AlgotradingView> list(long userId, boolean includeArchived) {
        List<Long> clientIds = brokerClientRepository.findByUserId(userId).stream()
                .map(client -> client.getId()).toList();
        if (clientIds.isEmpty()) {
            return List.of();
        }
        List<AlgotradingEntity> bots = includeArchived
                ? algotradingRepository.findByBrokerClientIdIn(clientIds)
                : algotradingRepository.findByBrokerClientIdInAndStatusNot(clientIds, AlgotradingStatus.ARCHIVED);
        return bots.stream().map(algotradingMapper::toView).toList();
    }

    public void start(long userId, long id) {
        AlgotradingEntity entity = findOwned(userId, id);
        BusinessValidationChain.validate(entity, new BotNotArchivedConstraint());
        ensureExecutableStrategy(userId, entity.getStrategyId());
        int leverage = Objects.requireNonNullElse(entity.getLeverage(), 1);
        InstrumentPairEntity pair = leverage > 1 ? requireInstrumentPair(entity.getInstrumentPairId()) : null;
        StrategyEntity strategy = leverage > 1 ? strategyService.findVisibleByIdForRuntime(entity.getStrategyId()) : null;
        BusinessValidationChain.validate(new AlgotradingLeverageContext(leverage, pair, strategy), LEVERAGE_CONSTRAINTS);
        entity.setStatus(AlgotradingStatus.ACTIVE);
        entity.setErrorMessage(null);
        publish(entity, BotControlCommand.START);
    }

    public void stop(long userId, long id) {
        AlgotradingEntity entity = findOwned(userId, id);
        BusinessValidationChain.validate(entity, new BotNotArchivedConstraint());
        entity.setStatus(AlgotradingStatus.STOPPED);
        publish(entity, BotControlCommand.STOP);
    }

    public void reloadParameters(long userId, long id) {
        AlgotradingEntity entity = findOwned(userId, id);
        BusinessValidationChain.validate(entity, new BotNotArchivedConstraint());
        ensureExecutableStrategy(userId, entity.getStrategyId());
        int leverage = Objects.requireNonNullElse(entity.getLeverage(), 1);
        InstrumentPairEntity pair = leverage > 1 ? requireInstrumentPair(entity.getInstrumentPairId()) : null;
        StrategyEntity strategy = leverage > 1 ? strategyService.findVisibleByIdForRuntime(entity.getStrategyId()) : null;
        BusinessValidationChain.validate(new AlgotradingLeverageContext(leverage, pair, strategy), LEVERAGE_CONSTRAINTS);
        publish(entity, BotControlCommand.RELOAD_PARAMS);
    }

    public void updateWorkerStatus(long id, AlgotradingStatus status, String errorMessage) {
        if (status == AlgotradingStatus.PAUSED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paused status is not supported by storage");
        }
        AlgotradingEntity entity = algotradingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
        if (entity.getStatus() == AlgotradingStatus.ARCHIVED) {
            return;
        }
        entity.setStatus(status);
        entity.setErrorMessage(errorMessage);
        entity.setUpdatedAt(Instant.now());
        algotradingRepository.save(entity);
    }

    public void updateActiveTimeframeFromEngine(long id, TimeframeCode timeframeCode) {
        AlgotradingEntity entity = algotradingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
        if (entity.getStatus() == AlgotradingStatus.ARCHIVED) {
            return;
        }
        TimeframeEntity timeframe = timeframeRepository.findByCode(timeframeCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Timeframe not found"));
        if (!timeframe.getId().equals(entity.getTimeframeId())) {
            entity.setTimeframeId(timeframe.getId());
            entity.setUpdatedAt(Instant.now());
            algotradingRepository.save(entity);
        }
    }

    @Transactional(readOnly = true)
    public List<AlgotradingRuntimeConfig> activeRuntimeConfigs() {
        return algotradingRepository.findByStatus(AlgotradingStatus.ACTIVE).stream().map(this::runtimeConfig).toList();
    }

    @Transactional(readOnly = true)
    public AlgotradingRuntimeConfig runtimeConfig(long id) {
        return runtimeConfig(algotradingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND)));
    }

    @Transactional(readOnly = true)
    public List<MarketSubscription> activeSubscriptions() {
        List<AlgotradingEntity> bots = algotradingRepository.findByStatusNot(AlgotradingStatus.ARCHIVED);
        List<Long> botIds = bots.stream().map(AlgotradingEntity::getId).toList();
        Map<Long, List<TimeframeCode>> orchestratedTimeframesByBot =
                botOrchestratorService.findEnabledTimeframesByBotIds(botIds);

        Map<Long, SubscriptionBuilder> grouped = new LinkedHashMap<>();
        for (AlgotradingEntity bot : bots) {
            InstrumentPairEntity pair = requireInstrumentPair(bot.getInstrumentPairId());
            BrokerEntity broker = brokerRepository.findById(pair.getBrokerId())
                    .orElseThrow(() -> new IllegalStateException("Instrument pair references an unknown broker"));
            TimeframeEntity timeframe = requireTimeframe(bot.getTimeframeId());
            SubscriptionBuilder builder = grouped.computeIfAbsent(pair.getId(), ignored -> new SubscriptionBuilder(
                    pair.getId(), broker.getCode(), pair.getSymbol(), pair.getMarketType().marketCategory()));
            builder.timeframes.add(timeframe.getCode());
            List<TimeframeCode> orchestrated = orchestratedTimeframesByBot.get(bot.getId());
            if (orchestrated != null && !orchestrated.isEmpty()) {
                builder.timeframes.addAll(orchestrated);
            }
        }
        return grouped.values().stream().map(SubscriptionBuilder::toSubscription).toList();
    }

    private AlgotradingRuntimeConfig runtimeConfig(AlgotradingEntity entity) {
        InstrumentPairEntity pair = requireInstrumentPair(entity.getInstrumentPairId());
        TimeframeEntity timeframe = requireTimeframe(entity.getTimeframeId());
        StrategyEntity strategy = strategyService.findVisibleByIdForRuntime(entity.getStrategyId());
        List<StrategyIndicatorConfig> configs = strategyIndicatorRepository.findByStrategyId(strategy.getId()).stream()
                .map(this::indicatorConfig).toList();
        OrchestratorRuntimeConfig orchestrator = botOrchestratorService
                .findEnabledRuntimeConfig(entity.getId())
                .orElse(null);
        return algotradingMapper.toRuntimeConfig(entity, pair, timeframe, strategy, configs, orchestrator);
    }

    private StrategyIndicatorConfig indicatorConfig(StrategyIndicatorEntity entity) {
        IndicatorEntity indicator = indicatorRepository.findById(entity.getIndicatorId())
                .orElseThrow(() -> new IllegalStateException("Strategy indicator references an unknown indicator"));
        return strategyMapper.toIndicatorConfig(entity, indicator);
    }

    private AlgotradingEntity findOwned(long userId, long id) {
        AlgotradingEntity entity = algotradingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
        ensureOwnedBrokerClient(userId, entity.getBrokerClientId());
        return entity;
    }

    private BotExecutionSummaryView ensureCanArchiveOrDelete(AlgotradingEntity entity) {
        BusinessValidationChain.validate(entity, new BotNotActiveConstraint());
        BotExecutionSummaryView summary = fetchExecutionSummary(entity.getId());
        BusinessValidationChain.validate(summary, new BotNoOpenExecutionConstraint());
        return summary;
    }

    private BotExecutionSummaryView fetchExecutionSummary(long algotradingId) {
        try {
            return tradingEngineClient.executionSummary(algotradingId);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    EXECUTION_SUMMARY_UNAVAILABLE,
                    exception
            );
        }
    }

    private AlgotradingView archiveEntity(AlgotradingEntity entity) {
        Instant now = Instant.now();
        entity.setStatus(AlgotradingStatus.ARCHIVED);
        entity.setArchivedAt(now);
        entity.setErrorMessage(null);
        entity.setUpdatedAt(now);
        AlgotradingEntity saved = algotradingRepository.save(entity);
        eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(saved.getId(), BotControlCommand.STOP));
        return algotradingMapper.toView(saved);
    }

    private static boolean isSubscriptionChanged(AlgotradingEntity entity, AlgotradingRequest request) {
        return !entity.getInstrumentPairId().equals(request.instrumentPairId())
                || !entity.getTimeframeId().equals(request.timeframeId());
    }

    private void ensureOwnedBrokerClient(long userId, long brokerClientId) {
        brokerClientRepository.findByIdAndUserId(brokerClientId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Broker account is not owned"));
    }

    private void ensureExecutableStrategy(long userId, long strategyId) {
        if (!strategyService.canExecute(userId, strategyId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Strategy execution is not allowed");
        }
    }

    private InstrumentPairEntity requireInstrumentPair(long id) {
        return instrumentPairRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instrument pair not found"));
    }

    private TimeframeEntity requireTimeframe(long id) {
        return timeframeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Timeframe not found"));
    }

    private void publish(AlgotradingEntity entity, BotControlCommand command) {
        entity.setUpdatedAt(Instant.now());
        algotradingRepository.save(entity);
        eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(entity.getId(), command));
    }

    private static final class SubscriptionBuilder {
        private final long instrumentPairId;

        private final BrokerCode brokerCode;

        private final String symbol;

        private final String marketCategory;

        private final List<TimeframeCode> timeframes = new ArrayList<>();

        private SubscriptionBuilder(long instrumentPairId, BrokerCode brokerCode, String symbol, String marketCategory) {
            this.instrumentPairId = instrumentPairId;
            this.brokerCode = brokerCode;
            this.symbol = symbol;
            this.marketCategory = marketCategory;
        }

        private MarketSubscription toSubscription() {
            return new MarketSubscription(instrumentPairId, brokerCode, symbol, marketCategory,
                    timeframes.stream().distinct().toList());
        }
    }
}
