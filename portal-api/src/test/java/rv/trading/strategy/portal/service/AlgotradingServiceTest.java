package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.event.AlgotradingControlRequestedEvent;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.mapper.PortalViewMapper;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyIndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlgotradingServiceTest {
    private static final long USER_ID = 15L;

    private static final long BOT_ID = 24L;

    private static final long CLIENT_ID = 34L;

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
    private PortalViewMapper mapper;

    @Mock
    private TradingEngineClient tradingEngineClient;

    private AlgotradingService service;

    @BeforeEach
    void setUp() {
        service = new AlgotradingService(algotradingRepository, brokerClientRepository, brokerRepository,
                instrumentPairRepository, timeframeRepository, strategyIndicatorRepository, indicatorRepository,
                strategyService, eventPublisher, mapper, tradingEngineClient);
        lenient().when(algotradingRepository.save(any(AlgotradingEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void preventsAccessWhenBotBrokerClientIsNotOwned() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.findById(BOT_ID)).thenReturn(Optional.of(bot));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.start(USER_ID, BOT_ID))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void conflictsWhenDeletingAnActiveBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.ACTIVE, 3L, 4L);
        when(algotradingRepository.findById(BOT_ID)).thenReturn(Optional.of(bot));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        assertThatThrownBy(() -> service.delete(USER_ID, BOT_ID))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        verify(algotradingRepository, never()).delete(any(AlgotradingEntity.class));
        verify(tradingEngineClient, never()).deleteExecutionHistory(BOT_ID);
    }

    @Test
    void deletesHistoryBeforeDeletingAStoppedBot() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.findById(BOT_ID)).thenReturn(Optional.of(bot));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));

        service.delete(USER_ID, BOT_ID);

        InOrder deletionOrder = inOrder(tradingEngineClient, algotradingRepository);
        deletionOrder.verify(tradingEngineClient).deleteExecutionHistory(BOT_ID);
        deletionOrder.verify(algotradingRepository).delete(bot);
    }

    @Test
    void doesNotDeleteStoppedBotWhenHistoryCleanupIsUnavailable() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.findById(BOT_ID)).thenReturn(Optional.of(bot));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        doThrow(new RestClientException("Trading engine is offline"))
                .when(tradingEngineClient).deleteExecutionHistory(BOT_ID);

        assertThatThrownBy(() -> service.delete(USER_ID, BOT_ID))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Trading history could not be cleaned up")
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);

        verify(algotradingRepository, never()).delete(bot);
    }

    @Test
    void publishesStartStopAndReloadCommandsAndAppliesStateTransitions() {
        AlgotradingEntity bot = bot(AlgotradingStatus.STOPPED, 3L, 4L);
        when(algotradingRepository.findById(BOT_ID)).thenReturn(Optional.of(bot));
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID)).thenReturn(Optional.of(client()));
        when(strategyService.canExecute(USER_ID, bot.getStrategyId())).thenReturn(true);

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
        AlgotradingEntity second = bot(AlgotradingStatus.ACTIVE, 8L, 4L);
        AlgotradingEntity third = bot(AlgotradingStatus.ACTIVE, 9L, 4L);
        when(algotradingRepository.findByStatus(AlgotradingStatus.ACTIVE)).thenReturn(List.of(first, second, third));
        InstrumentPairEntity pair = pair(8L);
        InstrumentPairEntity otherPair = pair(9L);
        when(instrumentPairRepository.findById(8L)).thenReturn(Optional.of(pair));
        when(instrumentPairRepository.findById(9L)).thenReturn(Optional.of(otherPair));
        BrokerEntity broker = new BrokerEntity();
        broker.setId(7L);
        broker.setCode(BrokerCode.BYBIT);
        when(brokerRepository.findById(7L)).thenReturn(Optional.of(broker));
        when(timeframeRepository.findById(3L)).thenReturn(Optional.of(timeframe(TimeframeCode.M1)));
        when(timeframeRepository.findById(4L)).thenReturn(Optional.of(timeframe(TimeframeCode.M5)));

        List<MarketSubscription> subscriptions = service.activeSubscriptions();

        assertThat(subscriptions).hasSize(2);
        assertThat(subscriptions).extracting(MarketSubscription::instrumentPairId).containsExactly(8L, 9L);
        assertThat(subscriptions.getFirst().timeframes()).containsExactly(TimeframeCode.M1, TimeframeCode.M5);
    }

    private static AlgotradingEntity bot(AlgotradingStatus status, long pairId, long timeframeId) {
        AlgotradingEntity entity = Instancio.of(AlgotradingEntity.class)
                .set(Select.field(AlgotradingEntity.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingEntity.class, "strategyId"), 44L)
                .set(Select.field(AlgotradingEntity.class, "instrumentPairId"), pairId)
                .set(Select.field(AlgotradingEntity.class, "timeframeId"), timeframeId)
                .set(Select.field(AlgotradingEntity.class, "status"), status)
                .create();
        entity.setId(BOT_ID);
        return entity;
    }

    private static BrokerClientEntity client() {
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        client.setId(CLIENT_ID);
        client.setUserId(USER_ID);
        return client;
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
