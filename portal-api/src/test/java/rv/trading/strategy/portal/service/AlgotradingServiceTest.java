package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.event.AlgotradingControlRequestedEvent;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.mapper.AlgotradingMapper;
import rv.trading.strategy.portal.mapper.StrategyMapper;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyIndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlgotradingServiceTest {
    private static final long USER_ID = 15L;

    private static final long BOT_ID = 24L;

    private static final long CLIENT_ID = 34L;

    private static final long BROKER_ID = 7L;

    @Mock
    private AlgotradingRepository algotradingRepository;

    @Mock
    private BrokerClientRepository brokerClientRepository;

    @Mock
    private BrokerRepository brokerRepository;

    @Mock
    private InstrumentPairRepository instrumentPairRepository;

    @Mock
    private TimeframeRepository timeframeRepository;

    @Mock
    private StrategyIndicatorRepository strategyIndicatorRepository;

    @Mock
    private IndicatorRepository indicatorRepository;

    @Mock
    private StrategyService strategyService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private TradingEngineClient tradingEngineClient;

    @Mock
    private BotOrchestratorService botOrchestratorService;

    private final AlgotradingMapper algotradingMapper = Mappers.getMapper(AlgotradingMapper.class);

    private AlgotradingService service;

    @BeforeEach
    void setUp() {
        service = new AlgotradingService(algotradingRepository, brokerClientRepository, brokerRepository,
                instrumentPairRepository, timeframeRepository, strategyIndicatorRepository, indicatorRepository,
                strategyService, eventPublisher, algotradingMapper, Mappers.getMapper(StrategyMapper.class),
                tradingEngineClient, botOrchestratorService);
        lenient().when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker(BrokerCode.BYBIT));
        lenient().when(algotradingRepository.save(any(AlgotradingEntity.class)))
                .thenAnswer(invocation -> {
                    AlgotradingEntity entity = invocation.getArgument(0);
                    if (entity.getId() == null) {
                        entity.setId(BOT_ID);
                    }
                    return entity;
                });
    }

    @Test
    void preventsAccessWhenBotBrokerClientIsNotOwned() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.start(USER_ID, BOT_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Broker client not found");
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void conflictsWhenDeletingAnActiveBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        assertThatThrownBy(() -> service.delete(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_STOP_REQUIRED.code());
        verify(algotradingRepository, never()).delete(any(AlgotradingEntity.class));
        verify(tradingEngineClient, never()).executionSummary(BOT_ID);
    }

    @Test
    void archivesStoppedBotWhenExecutionHistoryExistsOnDelete() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, false, false));

        service.delete(USER_ID, BOT_ID);

        assertThat(bot.getStatus()).isEqualTo(AlgotradingStatus.ARCHIVED);
        assertThat(bot.getArchivedAt()).isNotNull();
        assertThat(bot.getErrorMessage()).isNull();
        verify(algotradingRepository).save(bot);
        verify(algotradingRepository, never()).delete(bot);
        verify(tradingEngineClient, never()).deleteExecutionHistory(BOT_ID);
        ArgumentCaptor<AlgotradingControlRequestedEvent> eventCaptor =
                ArgumentCaptor.forClass(AlgotradingControlRequestedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().command()).isEqualTo(BotControlCommand.STOP);
    }

    @Test
    void physicallyDeletesStoppedBotWhenNoExecutionHistoryExists() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, false, false, false));

        service.delete(USER_ID, BOT_ID);

        InOrder deletionOrder = inOrder(tradingEngineClient, algotradingRepository, eventPublisher);
        deletionOrder.verify(tradingEngineClient).executionSummary(BOT_ID);
        deletionOrder.verify(algotradingRepository).delete(bot);
        deletionOrder.verify(eventPublisher).publishEvent(any(AlgotradingControlRequestedEvent.class));
    }

    @Test
    void conflictsWhenArchivingOrDeletingBotWithOpenPositionOrActiveOrders() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, true, false));

        assertThatThrownBy(() -> service.delete(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_HAS_ACTIVE_EXECUTION.code());

        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, false, true));

        assertThatThrownBy(() -> service.archive(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_HAS_ACTIVE_EXECUTION.code());
        verify(algotradingRepository, never()).delete(bot);
    }

    @Test
    void doesNotDeleteStoppedBotWhenExecutionSummaryIsUnavailable() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenThrow(new RestClientException("Trading engine is offline"));

        assertThatThrownBy(() -> service.delete(USER_ID, BOT_ID))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Bot execution state could not be verified")
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

        verify(algotradingRepository, never()).delete(bot);
    }

    @Test
    void archivedBotRejectsMutationsAndControlCommands() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ARCHIVED, 3L, 4L);
        AlgotradingRequest request = Instancio.create(AlgotradingRequest.class);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        assertThatThrownBy(() -> service.start(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_ARCHIVED_READ_ONLY.code());
        assertThatThrownBy(() -> service.update(USER_ID, BOT_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_ARCHIVED_READ_ONLY.code());
        assertThatThrownBy(() -> service.reloadParameters(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_ARCHIVED_READ_ONLY.code());
        assertThatThrownBy(() -> service.delete(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_ARCHIVED_CANNOT_DELETE.code());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void listExcludesArchivedByDefaultAndIncludesWhenRequested() {
        AlgotradingEntity active = bot(AlgotradingStatus.ACTIVE, 3L, 4L);
        AlgotradingEntity archived = bot(AlgotradingStatus.ARCHIVED, 3L, 4L);
        AlgotradingView activeView = algotradingMapper.toView(active);
        AlgotradingView archivedView = algotradingMapper.toView(archived);
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(client()));
        when(algotradingRepository.findByBrokerClientIdInAndStatusNot(List.of(CLIENT_ID), AlgotradingStatus.ARCHIVED))
                .thenReturn(List.of(active));
        when(algotradingRepository.findByBrokerClientIdIn(List.of(CLIENT_ID)))
                .thenReturn(List.of(active, archived));

        assertThat(service.list(USER_ID)).containsExactly(activeView);
        assertThat(service.list(USER_ID, true)).containsExactly(activeView, archivedView);
    }

    @Test
    void publishesStartStopAndReloadCommandsAndAppliesStateTransitions() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(strategyService.canExecute(USER_ID, bot.getStrategyId())).thenReturn(true);
        when(instrumentPairRepository.getRequiredById(3L)).thenReturn(pair(3L));
        when(timeframeRepository.getRequiredById(4L)).thenReturn(timeframe(TimeframeCode.M5));

        service.start(USER_ID, BOT_ID);
        assertThat(bot.getStatus()).isEqualTo(AlgotradingStatus.ACTIVE);
        service.stop(USER_ID, BOT_ID);
        assertThat(bot.getStatus()).isEqualTo(AlgotradingStatus.STOPPED);
        service.reloadParameters(USER_ID, BOT_ID);

        ArgumentCaptor<AlgotradingControlRequestedEvent> events = ArgumentCaptor.forClass(AlgotradingControlRequestedEvent.class);
        verify(eventPublisher, org.mockito.Mockito.times(3)).publishEvent(events.capture());
        assertThat(events.getAllValues()).extracting(AlgotradingControlRequestedEvent::command)
                .containsExactly(BotControlCommand.START, BotControlCommand.STOP, BotControlCommand.RELOAD_PARAMS);
        assertThat(events.getAllValues()).extracting(AlgotradingControlRequestedEvent::algotradingId)
                .containsOnly(BOT_ID);
    }

    @Test
    void groupsActiveSubscriptionsByInstrumentPairAndDeduplicatesTimeframes() {
        AlgotradingEntity first = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        AlgotradingEntity second = bot(AlgotradingStatus.STOPPED, 8L, 4L);
        AlgotradingEntity third = bot(AlgotradingStatus.ERROR, 9L, 4L);
        when(algotradingRepository.findByStatusNot(AlgotradingStatus.ARCHIVED))
                .thenReturn(List.of(first, second, third));
        InstrumentPairEntity pair = pair(8L);
        InstrumentPairEntity otherPair = pair(9L);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(pair);
        when(instrumentPairRepository.getRequiredById(9L)).thenReturn(otherPair);
        BrokerEntity broker = new BrokerEntity();
        broker.setId(7L);
        broker.setCode(BrokerCode.BYBIT);
        when(brokerRepository.findById(7L)).thenReturn(Optional.of(broker));
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.M1));
        when(timeframeRepository.getRequiredById(4L)).thenReturn(timeframe(TimeframeCode.M5));

        List<MarketSubscription> subscriptions = service.activeSubscriptions();

        assertThat(subscriptions).hasSize(2);
        assertThat(subscriptions).extracting(MarketSubscription::instrumentPairId).containsExactly(8L, 9L);
        assertThat(subscriptions.getFirst().timeframes()).containsExactly(TimeframeCode.M1, TimeframeCode.M5);
    }

    @Test
    void createsValidLeveragedBotForLinearPerpetualWithProtectiveStop() {
        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingRequest.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingRequest.class, "instrumentPairId"), 8L)
                .set(Select.field(AlgotradingRequest.class, "timeframeId"), 3L)
                .set(Select.field(AlgotradingRequest.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingRequest.class, "leverage"), 5)
                .create();
        InstrumentPairEntity linearPair = pair(8L);
        linearPair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        linearPair.setMaxLeverage(25);
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(strategyService.canExecute(USER_ID, 44L)).thenReturn(true);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(linearPair);
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.M1));
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(strategy);

        service.create(USER_ID, request);

        ArgumentCaptor<AlgotradingEntity> saved = ArgumentCaptor.forClass(AlgotradingEntity.class);
        verify(algotradingRepository).save(saved.capture());
        assertThat(saved.getValue().getLeverage()).isEqualTo(5);
    }

    @Test
    void rejectsLeverageGreaterThanOneForSpotExceedingMaxLeverageOrSignalMarket() {
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(strategyService.canExecute(USER_ID, 44L)).thenReturn(true);
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.M1));

        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingRequest.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingRequest.class, "instrumentPairId"), 8L)
                .set(Select.field(AlgotradingRequest.class, "timeframeId"), 3L)
                .set(Select.field(AlgotradingRequest.class, "leverage"), 5)
                .create();

        InstrumentPairEntity spotPair = pair(8L);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(spotPair);
        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessage("Leverage greater than 1x is only supported for LINEAR_PERPETUAL and MARGIN pairs")
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_UNSUPPORTED_MARKET.code());

        InstrumentPairEntity cappedLinearPair = pair(8L);
        cappedLinearPair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        cappedLinearPair.setMaxLeverage(3);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(cappedLinearPair);
        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_EXCEEDS_PAIR_MAX.code());

        cappedLinearPair.setMaxLeverage(25);
        StrategyEntity signalMarketStrategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.SIGNAL_MARKET)
                .create();
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(signalMarketStrategy);
        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_REQUIRES_PROTECTIVE_STOP.code());
    }

    @Test
    void activeSubscriptionsIncludesAllOrchestratedTimeframes() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        when(algotradingRepository.findByStatusNot(AlgotradingStatus.ARCHIVED)).thenReturn(List.of(bot));
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(pair(8L));
        BrokerEntity broker = new BrokerEntity();
        broker.setId(7L);
        broker.setCode(BrokerCode.BYBIT);
        when(brokerRepository.findById(7L)).thenReturn(Optional.of(broker));
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.M1));
        when(botOrchestratorService.findEnabledTimeframesByBotIds(List.of(BOT_ID)))
                .thenReturn(Map.of(BOT_ID, List.of(TimeframeCode.H1, TimeframeCode.M15, TimeframeCode.M1)));

        List<MarketSubscription> subscriptions = service.activeSubscriptions();

        assertThat(subscriptions).hasSize(1);
        assertThat(subscriptions.getFirst().timeframes())
                .containsExactlyInAnyOrder(TimeframeCode.M1, TimeframeCode.M15, TimeframeCode.H1);
    }

    @Test
    void updateActiveTimeframeFromEngineUpdatesWithoutReloadEvent() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        TimeframeEntity h1 = timeframe(TimeframeCode.H1);
        h1.setId(9L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(timeframeRepository.findByCode(TimeframeCode.H1)).thenReturn(Optional.of(h1));

        service.updateActiveTimeframeFromEngine(BOT_ID, TimeframeCode.H1);

        assertThat(bot.getTimeframeId()).isEqualTo(9L);
        verify(algotradingRepository).save(bot);
        verify(eventPublisher, org.mockito.Mockito.never()).publishEvent(any());
    }

    @Test
    void updateParametersUpdatesVolumeAndLeverageAndEmitsReloadForActiveBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        InstrumentPairEntity linearPair = pair(8L);
        linearPair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        linearPair.setMaxLeverage(25);
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(linearPair);
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(strategy);
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, false, false));

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(new BigDecimal("0.25"), 5, SizingMode.FIXED_VOLUME, null);
        AlgotradingView view = service.updateParameters(USER_ID, BOT_ID, request);

        assertThat(view.orderVolume()).isEqualByComparingTo("0.25");
        assertThat(view.leverage()).isEqualTo(5);
        ArgumentCaptor<AlgotradingControlRequestedEvent> eventCaptor =
                ArgumentCaptor.forClass(AlgotradingControlRequestedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().algotradingId()).isEqualTo(BOT_ID);
        assertThat(eventCaptor.getValue().command()).isEqualTo(BotControlCommand.RELOAD_PARAMS);
    }

    @Test
    void updateParametersDoesNotEmitReloadForStoppedBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(new BigDecimal("0.5"), 1, SizingMode.FIXED_VOLUME, null);
        AlgotradingView view = service.updateParameters(USER_ID, BOT_ID, request);

        assertThat(view.orderVolume()).isEqualByComparingTo("0.5");
        assertThat(view.leverage()).isEqualTo(1);
        verify(eventPublisher, never()).publishEvent(any());
        verify(tradingEngineClient, never()).executionSummary(any(Long.class));
    }

    @Test
    void updateParametersEnforcesLeverageConstraints() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        InstrumentPairEntity spotPair = pair(8L);
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(spotPair);
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(strategy);

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(new BigDecimal("0.1"), 3, SizingMode.FIXED_VOLUME, null);

        assertThatThrownBy(() -> service.updateParameters(USER_ID, BOT_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessage("Leverage greater than 1x is only supported for LINEAR_PERPETUAL and MARGIN pairs")
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_UNSUPPORTED_MARKET.code());
    }

    @Test
    void updateParametersAllowsOrderVolumeOnlyChangeWhenActiveWithOpenPosition() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        bot.setLeverage(5);
        InstrumentPairEntity linearPair = pair(8L);
        linearPair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        linearPair.setMaxLeverage(25);
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(linearPair);
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(strategy);

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(new BigDecimal("0.75"), 5, SizingMode.FIXED_VOLUME, null);
        AlgotradingView view = service.updateParameters(USER_ID, BOT_ID, request);

        assertThat(view.orderVolume()).isEqualByComparingTo("0.75");
        verify(tradingEngineClient, never()).executionSummary(any(Long.class));
        verify(eventPublisher).publishEvent(new AlgotradingControlRequestedEvent(BOT_ID, BotControlCommand.RELOAD_PARAMS));
    }

    @Test
    void updateParametersRejectsLeverageChangeWhenActiveBotHasOpenPositionOrActiveOrders() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        InstrumentPairEntity linearPair = pair(8L);
        linearPair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        linearPair.setMaxLeverage(25);
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(linearPair);
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(strategy);
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, true, false));

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(new BigDecimal("0.1"), 5, SizingMode.FIXED_VOLUME, null);

        assertThatThrownBy(() -> service.updateParameters(USER_ID, BOT_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_CHANGE_REQUIRES_FLAT.code());
        verify(algotradingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void rejectsRiskPercentWithoutTrailingStopOnCreateAndStart() {
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(strategyService.canExecute(USER_ID, 44L)).thenReturn(true);
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.M1));
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(pair(8L));
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        strategy.setId(44L);
        when(strategyService.findVisibleByIdForRuntime(44L)).thenReturn(strategy);
        when(strategyIndicatorRepository.existsByStrategyIdAndRole(44L, IndicatorRole.TRAILING_STOP))
                .thenReturn(false);

        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingRequest.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingRequest.class, "instrumentPairId"), 8L)
                .set(Select.field(AlgotradingRequest.class, "timeframeId"), 3L)
                .set(Select.field(AlgotradingRequest.class, "sizingMode"), SizingMode.RISK_PERCENT)
                .set(Select.field(AlgotradingRequest.class, "leverage"), 1)
                .create();
        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.RISK_PERCENT_REQUIRES_TRAILING_STOP.code());

        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        bot.setSizingMode(SizingMode.RISK_PERCENT);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        assertThatThrownBy(() -> service.start(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.RISK_PERCENT_REQUIRES_TRAILING_STOP.code());
    }

    @Test
    void calculateKellyRiskEnforcesOwnershipAndDelegatesToTradingEngine() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        BotKellyRiskView expected = new BotKellyRiskView(
                BOT_ID, 24, 13, new BigDecimal("54.17"), new BigDecimal("1.60"),
                new BigDecimal("10.00"), new BigDecimal("2.5"), true, true);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(tradingEngineClient.kellyRisk(BOT_ID)).thenReturn(expected);

        BotKellyRiskView actual = service.calculateKellyRisk(USER_ID, BOT_ID);
        assertThat(actual).isEqualTo(expected);

        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID + 1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.calculateKellyRisk(USER_ID + 1, BOT_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateParametersRejectsSwitchingToRiskPercentWithoutTrailingStop() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        StrategyEntity strategy = Instancio.of(StrategyEntity.class)
                .set(Select.field(StrategyEntity.class, "exitMode"), ExitMode.TRAILING_STOP)
                .create();
        strategy.setId(bot.getStrategyId());
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(strategyService.findVisibleByIdForRuntime(bot.getStrategyId())).thenReturn(strategy);
        when(strategyIndicatorRepository.existsByStrategyIdAndRole(bot.getStrategyId(), IndicatorRole.TRAILING_STOP))
                .thenReturn(false);

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(
                new BigDecimal("1.0"), 1, SizingMode.RISK_PERCENT, null);

        assertThatThrownBy(() -> service.updateParameters(USER_ID, BOT_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.RISK_PERCENT_REQUIRES_TRAILING_STOP.code());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void updateParametersChangesTimeframeForStoppedBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        TimeframeEntity newTimeframe = timeframe(TimeframeCode.H1);
        newTimeframe.setId(9L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(timeframeRepository.getRequiredById(9L)).thenReturn(newTimeframe);

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(
                new BigDecimal("0.5"), 1, SizingMode.FIXED_VOLUME, 9L);
        AlgotradingView view = service.updateParameters(USER_ID, BOT_ID, request);

        assertThat(bot.getTimeframeId()).isEqualTo(9L);
        assertThat(view.timeframeId()).isEqualTo(9L);
        verify(timeframeRepository).getRequiredById(9L);
        verify(algotradingRepository).save(bot);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void updateParametersRejectsTimeframeChangeForActiveBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(
                new BigDecimal("0.5"), 1, SizingMode.FIXED_VOLUME, 9L);

        assertThatThrownBy(() -> service.updateParameters(USER_ID, BOT_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_TIMEFRAME_CHANGE_REQUIRES_STOPPED.code());
        verify(timeframeRepository, never()).getRequiredById(any());
        verify(algotradingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void updateParametersAllowsActiveBotUpdateWhenTimeframeMatchesCurrent() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(
                new BigDecimal("0.75"), 1, SizingMode.FIXED_VOLUME, 3L);
        AlgotradingView view = service.updateParameters(USER_ID, BOT_ID, request);

        assertThat(view.orderVolume()).isEqualByComparingTo("0.75");
        assertThat(view.timeframeId()).isEqualTo(3L);
        verify(timeframeRepository, never()).getRequiredById(any());
        verify(eventPublisher).publishEvent(new AlgotradingControlRequestedEvent(BOT_ID, BotControlCommand.RELOAD_PARAMS));
    }

    @Test
    void updateParametersThrowsNotFoundForUnknownTimeframe() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(timeframeRepository.getRequiredById(999L))
                .thenThrow(new ResourceNotFoundException("Timeframe not found"));

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(
                new BigDecimal("0.5"), 1, SizingMode.FIXED_VOLUME, 999L);

        assertThatThrownBy(() -> service.updateParameters(USER_ID, BOT_ID, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Timeframe not found");
        verify(algotradingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void updateParametersRejectsUnsupportedBrokerTimeframe() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        TimeframeEntity h4 = timeframe(TimeframeCode.H4);
        h4.setId(9L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker(BrokerCode.BITFINEX));
        when(timeframeRepository.getRequiredById(9L)).thenReturn(h4);

        AlgotradingParametersRequest request = new AlgotradingParametersRequest(
                new BigDecimal("0.5"), 1, SizingMode.FIXED_VOLUME, 9L);

        assertThatThrownBy(() -> service.updateParameters(USER_ID, BOT_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.UNSUPPORTED_BROKER_TIMEFRAME.code());
        verify(algotradingRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void rejectsBitfinexPaperSymbolMismatchOnCreateAndStart() {
        BrokerClientEntity paperClient = client();
        paperClient.setPaper(true);
        InstrumentPairEntity livePair = pair(8L);
        livePair.setSymbol("tBTCUSD");
        when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker(BrokerCode.BITFINEX));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(paperClient));
        when(strategyService.canExecute(USER_ID, 44L)).thenReturn(true);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(livePair);
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.H1));

        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingRequest.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingRequest.class, "instrumentPairId"), 8L)
                .set(Select.field(AlgotradingRequest.class, "timeframeId"), 3L)
                .set(Select.field(AlgotradingRequest.class, "leverage"), 1)
                .create();

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BITFINEX_PAPER_SYMBOL_MISMATCH.code());

        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 8L, 3L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        assertThatThrownBy(() -> service.start(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BITFINEX_PAPER_SYMBOL_MISMATCH.code());
    }

    @Test
    void rejectsBitfinexH4TimeframeOnCreateAndReload() {
        BrokerClientEntity paperClient = client();
        paperClient.setPaper(true);
        InstrumentPairEntity paperPair = pair(8L);
        paperPair.setSymbol("tTESTBTC:TESTUSD");
        when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker(BrokerCode.BITFINEX));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(paperClient));
        when(strategyService.canExecute(USER_ID, 44L)).thenReturn(true);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(paperPair);
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.H4));

        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingRequest.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingRequest.class, "instrumentPairId"), 8L)
                .set(Select.field(AlgotradingRequest.class, "timeframeId"), 3L)
                .set(Select.field(AlgotradingRequest.class, "leverage"), 1)
                .create();

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.UNSUPPORTED_BROKER_TIMEFRAME.code());

        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 8L, 3L);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        assertThatThrownBy(() -> service.reloadParameters(USER_ID, BOT_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.UNSUPPORTED_BROKER_TIMEFRAME.code());
    }

    @Test
    void rejectsMismatchedBrokerPairBeforeOtherCompatibilityChecks() {
        BrokerClientEntity paperClient = client();
        paperClient.setPaper(true);
        InstrumentPairEntity otherExchangePair = pair(8L);
        otherExchangePair.setBrokerId(BROKER_ID + 1);
        otherExchangePair.setSymbol("tBTCUSD");
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(paperClient));
        when(strategyService.canExecute(USER_ID, 44L)).thenReturn(true);
        when(instrumentPairRepository.getRequiredById(8L)).thenReturn(otherExchangePair);
        when(timeframeRepository.getRequiredById(3L)).thenReturn(timeframe(TimeframeCode.H4));

        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingRequest.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingRequest.class, "instrumentPairId"), 8L)
                .set(Select.field(AlgotradingRequest.class, "timeframeId"), 3L)
                .set(Select.field(AlgotradingRequest.class, "leverage"), 1)
                .create();

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_BROKER_PAIR_MISMATCH.code());
        verify(brokerRepository, never()).getRequiredById(any());
    }

    private static AlgotradingEntity bot(AlgotradingStatus status, long pairId, long timeframeId) {
        AlgotradingEntity entity = Instancio.of(AlgotradingEntity.class)
                .set(Select.field(AlgotradingEntity.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingEntity.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingEntity.class, "instrumentPairId"), pairId)
                .set(Select.field(AlgotradingEntity.class, "timeframeId"), timeframeId)
                .set(Select.field(AlgotradingEntity.class, "status"), status)
                .set(Select.field(AlgotradingEntity.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingEntity.class, "leverage"), 1)
                .create();
        entity.setId(BOT_ID);
        return entity;
    }

    private static BrokerClientEntity client() {
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        client.setId(CLIENT_ID);
        client.setUserId(USER_ID);
        client.setBrokerId(BROKER_ID);
        return client;
    }

    private static BrokerEntity broker(BrokerCode code) {
        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(code);
        return broker;
    }

    private static InstrumentPairEntity pair(long id) {
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "brokerId"), 7L)
                .set(Select.field(InstrumentPairEntity.class, "symbol"), "TEST-USD")
                .set(Select.field(InstrumentPairEntity.class, "marketType"), InstrumentMarketType.SPOT)
                .create();
        pair.setId(id);
        return pair;
    }

    private static TimeframeEntity timeframe(TimeframeCode code) {
        return Instancio.of(TimeframeEntity.class)
                .set(Select.field(TimeframeEntity.class, "code"), code)
                .create();
    }
}
