package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.dto.request.BotOrchestratorAttachTemplateRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorRuleRequest;
import rv.trading.strategy.portal.dto.view.BotOrchestratorRuleView;
import rv.trading.strategy.portal.event.AlgotradingControlRequestedEvent;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.mapper.BotOrchestratorMapper;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorConditionEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleTemplateEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTemplateConditionEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTimeframeEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorConditionRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorRuleRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorRuleTemplateRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorTemplateConditionRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorTimeframeRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.validator.IndicatorParameterValidator;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BotOrchestratorServiceTest {

    private static final long USER_ID = 10L;

    private static final long BOT_ID = 20L;

    private static final long CLIENT_ID = 30L;

    private static final long BROKER_ID = 50L;

    private static final long PAIR_ID = 40L;

    private static final long TF_M1_ID = 1L;

    private static final long TF_M5_ID = 2L;

    private static final long TF_H1_ID = 3L;

    private static final long IND_MACD_ID = 100L;

    @Mock
    private BotOrchestratorRuleRepository ruleRepository;

    @Mock
    private BotOrchestratorTimeframeRepository timeframeLinkRepository;

    @Mock
    private BotOrchestratorConditionRepository conditionRepository;

    @Mock
    private BotOrchestratorRuleTemplateRepository templateRepository;

    @Mock
    private BotOrchestratorTemplateConditionRepository templateConditionRepository;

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
    private IndicatorRepository indicatorRepository;

    @Mock
    private IndicatorParameterRepository indicatorParameterRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private TradingEngineClient tradingEngineClient;

    private BotOrchestratorService service;

    @BeforeEach
    void setUp() {
        OrchestratorConditionSupport conditionSupport = new OrchestratorConditionSupport(
                indicatorRepository,
                indicatorParameterRepository,
                new IndicatorParameterValidator()
        );
        service = new BotOrchestratorService(
                ruleRepository,
                timeframeLinkRepository,
                conditionRepository,
                templateRepository,
                templateConditionRepository,
                algotradingRepository,
                brokerClientRepository,
                brokerRepository,
                instrumentPairRepository,
                timeframeRepository,
                indicatorRepository,
                conditionSupport,
                Mappers.getMapper(BotOrchestratorMapper.class),
                eventPublisher,
                tradingEngineClient
        );

        lenient().when(ruleRepository.save(any(BotOrchestratorRuleEntity.class)))
                .thenAnswer(invocation -> {
                    BotOrchestratorRuleEntity entity = invocation.getArgument(0);
                    if (entity.getId() == null) {
                        entity.setId(500L);
                    }
                    return entity;
                });
        lenient().when(conditionRepository.saveAll(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createRejectsFewerThanTwoTimeframes() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        TimeframeEntity m1 = timeframe(TF_M1_ID, TimeframeCode.M1, 60);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID), List.of(validMacdCondition()));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining(PortalBusinessError.ORCHESTRATOR_MIN_TIMEFRAMES_REQUIRED.messageTemplate());
    }

    @Test
    void createRejectsWhenBotTimeframeIsNotIncluded() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        TimeframeEntity m5 = timeframe(TF_M5_ID, TimeframeCode.M5, 300);
        TimeframeEntity h1 = timeframe(TF_H1_ID, TimeframeCode.H1, 3600);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m5, h1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M5_ID, TF_H1_ID), List.of(validMacdCondition()));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining(PortalBusinessError.ORCHESTRATOR_BOT_TIMEFRAME_NOT_INCLUDED.messageTemplate());
    }

    @Test
    void createRejectsStepLadderWithoutObserverTimeframe() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, OrchestratorMode.STEP_LADDER, null, List.of(TF_M1_ID, TF_H1_ID),
                List.of(conditionWithAction(OrchestratorActionType.STEP_UP)));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining(PortalBusinessError.ORCHESTRATOR_OBSERVER_TIMEFRAME_REQUIRED.messageTemplate());
    }

    @Test
    void createRejectsStepConditionOutsideStepLadderMode() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, OrchestratorMode.PRIORITY_STICKY, null, List.of(TF_M1_ID, TF_H1_ID),
                List.of(conditionWithAction(OrchestratorActionType.STEP_UP)));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining("STEP_UP")
                .hasMessageContaining("PRIORITY_STICKY");
    }

    @Test
    void createAcceptsPauseOnlyRuleOnSingleTimeframeBot() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        TimeframeEntity m1 = timeframe(TF_M1_ID, TimeframeCode.M1, 60);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "symbol"), "BTCUSDT")
                .create();
        pair.setId(PAIR_ID);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(pair));
        when(timeframeRepository.findById(TF_M1_ID)).thenReturn(Optional.of(m1));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID),
                List.of(conditionWithAction(OrchestratorActionType.PAUSE)));

        BotOrchestratorRuleView view = service.create(USER_ID, request);

        assertThat(view.timeframes()).containsExactly(TimeframeCode.M1);
        assertThat(view.mode()).isEqualTo(OrchestratorMode.PRIORITY_STICKY);
    }

    @Test
    void createRejectsStepLadderWithoutStepConditions() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(timeframeRepository.getRequiredById(TF_M5_ID))
                .thenReturn(timeframe(TF_M5_ID, TimeframeCode.M5, 300));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, OrchestratorMode.STEP_LADDER, TF_M5_ID, List.of(TF_M1_ID, TF_H1_ID),
                List.of(conditionWithAction(OrchestratorActionType.PAUSE)));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining(PortalBusinessError.ORCHESTRATOR_STEP_CONDITION_REQUIRED.messageTemplate());
    }

    @Test
    void createRejectsInvalidMetricKey() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorConditionRequest invalidMetric = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "bogusMetric",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID, TF_H1_ID), List.of(invalidMetric));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining("bogusMetric");
    }

    @Test
    void createRejectsMissingThresholdWhenThresholdOperandSelected() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorConditionRequest missingThreshold = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                null, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID, TF_H1_ID), List.of(missingThreshold));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining(PortalBusinessError.ORCHESTRATOR_THRESHOLD_REQUIRED.messageTemplate());
    }

    @Test
    void createRejectsMissingRightIndicatorWhenIndicatorMetricSelected() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorConditionRequest missingRight = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "macd",
                ComparisonOperator.GT, OrchestratorRightOperandType.INDICATOR_METRIC,
                null, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID, TF_H1_ID), List.of(missingRight));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessageContaining(PortalBusinessError.ORCHESTRATOR_RIGHT_INDICATOR_REQUIRED.messageTemplate());
    }

    @Test
    void createPersistsRuleAndEmitsReloadParamsForActiveBot() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        TimeframeEntity m1 = timeframe(TF_M1_ID, TimeframeCode.M1, 60);
        TimeframeEntity h1 = timeframe(TF_H1_ID, TimeframeCode.H1, 3600);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m1, h1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "symbol"), "BTCUSDT")
                .create();
        pair.setId(PAIR_ID);
        when(instrumentPairRepository.findById(PAIR_ID))
                .thenReturn(Optional.of(pair));
        when(timeframeRepository.findById(TF_M1_ID)).thenReturn(Optional.of(m1));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID, TF_H1_ID), List.of(validMacdCondition()));

        BotOrchestratorRuleView view = service.create(USER_ID, request);

        assertThat(view.timeframes()).containsExactly(TimeframeCode.H1, TimeframeCode.M1);
        assertThat(view.enabled()).isTrue();
        ArgumentCaptor<AlgotradingControlRequestedEvent> eventCaptor =
                ArgumentCaptor.forClass(AlgotradingControlRequestedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().algotradingId()).isEqualTo(BOT_ID);
        assertThat(eventCaptor.getValue().command()).isEqualTo(BotControlCommand.RELOAD_PARAMS);
    }

    @Test
    void findEnabledRuntimeConfigCarriesModeAndObserverTimeframe() {
        BotOrchestratorRuleEntity rule = new BotOrchestratorRuleEntity();
        rule.setId(500L);
        rule.setAlgotradingId(BOT_ID);
        rule.setEnabled(true);
        rule.setMode(OrchestratorMode.STEP_LADDER);
        rule.setObserverTimeframeId(TF_M5_ID);
        when(ruleRepository.findByAlgotradingId(BOT_ID)).thenReturn(Optional.of(rule));
        when(timeframeLinkRepository.findByRuleId(500L)).thenReturn(List.of(
                timeframeLink(500L, TF_M1_ID), timeframeLink(500L, TF_H1_ID)));
        when(timeframeRepository.findAll()).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_M5_ID, TimeframeCode.M5, 300),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)
        ));
        when(conditionRepository.findByRuleIdOrderByConditionGroupAscSortOrderAscIdAsc(500L)).thenReturn(List.of());
        when(indicatorRepository.findAll()).thenReturn(List.of(macdIndicator()));

        Optional<OrchestratorRuntimeConfig> config = service.findEnabledRuntimeConfig(BOT_ID);

        assertThat(config).isPresent();
        assertThat(config.get().mode()).isEqualTo(OrchestratorMode.STEP_LADDER);
        assertThat(config.get().observerTimeframe()).isEqualTo(TimeframeCode.M5);
        assertThat(config.get().timeframes()).containsExactly(TimeframeCode.H1, TimeframeCode.M1);
    }

    @Test
    void findMonitoredTimeframesByBotIdsIncludesObserverTimeframe() {
        BotOrchestratorRuleEntity rule = new BotOrchestratorRuleEntity();
        rule.setId(500L);
        rule.setAlgotradingId(BOT_ID);
        rule.setEnabled(true);
        rule.setObserverTimeframeId(TF_M5_ID);
        when(ruleRepository.findByAlgotradingIdIn(any())).thenReturn(List.of(rule));
        when(timeframeLinkRepository.findByRuleIdIn(any())).thenReturn(List.of(
                timeframeLink(500L, TF_M1_ID), timeframeLink(500L, TF_H1_ID)));
        when(timeframeRepository.findAll()).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_M5_ID, TimeframeCode.M5, 300),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)
        ));

        Map<Long, List<TimeframeCode>> monitored = service.findMonitoredTimeframesByBotIds(List.of(BOT_ID));

        assertThat(monitored.get(BOT_ID)).containsExactly(TimeframeCode.H1, TimeframeCode.M1, TimeframeCode.M5);
    }

    @Test
    void findMonitoredTimeframesByBotIdsDoesNotDuplicateObserverInTradingList() {
        BotOrchestratorRuleEntity rule = new BotOrchestratorRuleEntity();
        rule.setId(500L);
        rule.setAlgotradingId(BOT_ID);
        rule.setEnabled(true);
        rule.setObserverTimeframeId(TF_M1_ID);
        when(ruleRepository.findByAlgotradingIdIn(any())).thenReturn(List.of(rule));
        when(timeframeLinkRepository.findByRuleIdIn(any())).thenReturn(List.of(
                timeframeLink(500L, TF_M1_ID), timeframeLink(500L, TF_H1_ID)));
        when(timeframeRepository.findAll()).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));

        Map<Long, List<TimeframeCode>> monitored = service.findMonitoredTimeframesByBotIds(List.of(BOT_ID));

        assertThat(monitored.get(BOT_ID)).containsExactly(TimeframeCode.H1, TimeframeCode.M1);
    }

    private static BotOrchestratorTimeframeEntity timeframeLink(long ruleId, long timeframeId) {
        BotOrchestratorTimeframeEntity link = new BotOrchestratorTimeframeEntity();
        link.setRuleId(ruleId);
        link.setTimeframeId(timeframeId);
        return link;
    }

    @Test
    void findEnabledRuntimeConfigOrdersTimeframesHighestToLowest() {
        BotOrchestratorRuleEntity rule = new BotOrchestratorRuleEntity();
        rule.setId(500L);
        rule.setAlgotradingId(BOT_ID);
        rule.setEnabled(true);
        when(ruleRepository.findByAlgotradingId(BOT_ID)).thenReturn(Optional.of(rule));

        BotOrchestratorTimeframeEntity linkM1 = new BotOrchestratorTimeframeEntity();
        linkM1.setRuleId(500L);
        linkM1.setTimeframeId(TF_M1_ID);
        BotOrchestratorTimeframeEntity linkH1 = new BotOrchestratorTimeframeEntity();
        linkH1.setRuleId(500L);
        linkH1.setTimeframeId(TF_H1_ID);
        BotOrchestratorTimeframeEntity linkM5 = new BotOrchestratorTimeframeEntity();
        linkM5.setRuleId(500L);
        linkM5.setTimeframeId(TF_M5_ID);
        when(timeframeLinkRepository.findByRuleId(500L)).thenReturn(List.of(linkM1, linkH1, linkM5));

        when(timeframeRepository.findAll()).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_M5_ID, TimeframeCode.M5, 300),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)
        ));

        BotOrchestratorConditionEntity cond = new BotOrchestratorConditionEntity();
        cond.setId(1L);
        cond.setRuleId(500L);
        cond.setLeftIndicatorId(IND_MACD_ID);
        cond.setLeftParams(Map.of());
        cond.setLeftMetricKey("macd");
        cond.setOperator(ComparisonOperator.LT);
        cond.setRightOperandType(OrchestratorRightOperandType.THRESHOLD);
        cond.setRightThreshold(BigDecimal.ZERO);
        cond.setRightParams(Map.of());
        cond.setConditionGroup(2);
        when(conditionRepository.findByRuleIdOrderByConditionGroupAscSortOrderAscIdAsc(500L)).thenReturn(List.of(cond));
        when(indicatorRepository.findAll()).thenReturn(List.of(macdIndicator()));

        Optional<OrchestratorRuntimeConfig> config = service.findEnabledRuntimeConfig(BOT_ID);

        assertThat(config).isPresent();
        assertThat(config.get().timeframes())
                .containsExactly(TimeframeCode.H1, TimeframeCode.M5, TimeframeCode.M1);
        assertThat(config.get().conditions().getFirst().conditionGroup()).isEqualTo(2);
    }

    @Test
    void updateReplacesTimeframesConditionsAndParamsBeforeDeletingAndEmitsReload() {
        BotOrchestratorRuleEntity existingRule = existingRule(500L, true);
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(ruleRepository.getRequiredById(500L)).thenReturn(existingRule);
        TimeframeEntity m1 = timeframe(TF_M1_ID, TimeframeCode.M1, 60);
        TimeframeEntity m5 = timeframe(TF_M5_ID, TimeframeCode.M5, 300);
        TimeframeEntity h1 = timeframe(TF_H1_ID, TimeframeCode.H1, 3600);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m1, m5, h1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        IndicatorParameterEntity fastPeriod = new IndicatorParameterEntity();
        fastPeriod.setIndicatorId(IND_MACD_ID);
        fastPeriod.setParamKey("fastPeriod");
        fastPeriod.setDataType(IndicatorParameterDataType.INT);
        fastPeriod.setDefaultValue("12");
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of(fastPeriod));
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "symbol"), "BTCUSDT")
                .create();
        pair.setId(PAIR_ID);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(pair));
        when(timeframeRepository.findById(TF_M1_ID)).thenReturn(Optional.of(m1));

        BotOrchestratorConditionRequest updatedCondition = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("fastPeriod", "12"), "macd",
                ComparisonOperator.GT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ONE, null, Map.of(), null, 2, OrchestratorActionType.ACTIVATE);
        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, false, null, null, List.of(TF_M1_ID, TF_M5_ID, TF_H1_ID), List.of(updatedCondition));

        BotOrchestratorRuleView view = service.update(USER_ID, 500L, request);

        assertThat(view.enabled()).isFalse();
        assertThat(view.timeframeIds()).containsExactly(TF_H1_ID, TF_M5_ID, TF_M1_ID);
        assertThat(view.conditions()).hasSize(1);
        assertThat(view.conditions().getFirst().leftIndicatorId()).isEqualTo(IND_MACD_ID);
        assertThat(view.conditions().getFirst().leftParams()).containsEntry("fastPeriod", 12);
        verify(timeframeLinkRepository).deleteByRuleId(500L);
        verify(timeframeLinkRepository).flush();
        verify(conditionRepository).deleteByRuleId(500L);
        verify(conditionRepository).flush();
        verify(eventPublisher).publishEvent(new AlgotradingControlRequestedEvent(BOT_ID, BotControlCommand.RELOAD_PARAMS));
    }

    @Test
    void updateValidatesParamsBeforeDeletingExistingRows() {
        BotOrchestratorRuleEntity existingRule = existingRule(500L, true);
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(ruleRepository.getRequiredById(500L)).thenReturn(existingRule);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(
                timeframe(TF_M1_ID, TimeframeCode.M1, 60),
                timeframe(TF_H1_ID, TimeframeCode.H1, 3600)));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());

        BotOrchestratorConditionRequest invalidParam = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("unknownParam", "5"), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID, TF_H1_ID), List.of(invalidParam));

        assertThatThrownBy(() -> service.update(USER_ID, 500L, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER.code());
        verify(timeframeLinkRepository, never()).deleteByRuleId(any());
        verify(conditionRepository, never()).deleteByRuleId(any());
    }

    @Test
    void updateAutoShiftsActiveTimeframeToLowestWhenFlat() {
        BotOrchestratorRuleEntity existingRule = existingRule(500L, true);
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(ruleRepository.getRequiredById(500L)).thenReturn(existingRule);
        TimeframeEntity m5 = timeframe(TF_M5_ID, TimeframeCode.M5, 300);
        TimeframeEntity h1 = timeframe(TF_H1_ID, TimeframeCode.H1, 3600);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(h1, m5));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, false, false));
        when(timeframeRepository.findById(TF_M5_ID)).thenReturn(Optional.of(m5));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M5_ID, TF_H1_ID), List.of(validMacdCondition()));

        BotOrchestratorRuleView view = service.update(USER_ID, 500L, request);

        assertThat(bot.getTimeframeId()).isEqualTo(TF_M5_ID);
        assertThat(view.activeTimeframeCode()).isEqualTo(TimeframeCode.M5);
        verify(algotradingRepository).save(bot);
    }

    @Test
    void updateRejectsRemovingActiveTimeframeWhenActiveBotHasOpenPositionOrOrders() {
        BotOrchestratorRuleEntity existingRule = existingRule(500L, true);
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        when(ruleRepository.getRequiredById(500L)).thenReturn(existingRule);
        TimeframeEntity m5 = timeframe(TF_M5_ID, TimeframeCode.M5, 300);
        TimeframeEntity h1 = timeframe(TF_H1_ID, TimeframeCode.H1, 3600);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m5, h1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());
        when(tradingEngineClient.executionSummary(BOT_ID))
                .thenReturn(new BotExecutionSummaryView(BOT_ID, true, false, true));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M5_ID, TF_H1_ID), List.of(validMacdCondition()));

        assertThatThrownBy(() -> service.update(USER_ID, 500L, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_TIMEFRAME_CHANGE_REQUIRES_FLAT.code());
        verify(timeframeLinkRepository, never()).deleteByRuleId(any());
        verify(conditionRepository, never()).deleteByRuleId(any());
    }

    @Test
    void createAndUpdateAllowH4TimeframeForBitfinexBot() {
        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot, BrokerCode.BITFINEX);
        TimeframeEntity m1 = timeframe(TF_M1_ID, TimeframeCode.M1, 60);
        TimeframeEntity h4 = timeframe(4L, TimeframeCode.H4, 14400);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m1, h4));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "symbol"), "tTESTBTC:TESTUSD")
                .create();
        pair.setId(PAIR_ID);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(pair));
        when(timeframeRepository.findById(TF_M1_ID)).thenReturn(Optional.of(m1));

        BotOrchestratorRuleRequest request = new BotOrchestratorRuleRequest(
                BOT_ID, true, null, null, List.of(TF_M1_ID, 4L), List.of(validMacdCondition()));

        BotOrchestratorRuleView created = service.create(USER_ID, request);
        assertThat(created.timeframes()).containsExactly(TimeframeCode.H4, TimeframeCode.M1);

        BotOrchestratorRuleEntity existingRule = existingRule(500L, true);
        when(ruleRepository.getRequiredById(500L)).thenReturn(existingRule);
        BotOrchestratorRuleView updated = service.update(USER_ID, 500L, request);
        assertThat(updated.timeframes()).containsExactly(TimeframeCode.H4, TimeframeCode.M1);
    }

    @Test
    void createFromTemplateCopiesConditionsAndEmitsReloadParams() {
        long templateId = 700L;
        BotOrchestratorRuleTemplateEntity template = new BotOrchestratorRuleTemplateEntity();
        template.setId(templateId);
        template.setUserId(USER_ID);
        template.setName("MACD Filter");
        when(templateRepository.findByIdAndUserId(templateId, USER_ID)).thenReturn(Optional.of(template));

        BotOrchestratorTemplateConditionEntity tplCond = new BotOrchestratorTemplateConditionEntity();
        tplCond.setId(1L);
        tplCond.setTemplateId(templateId);
        tplCond.setConditionGroup(2);
        tplCond.setLeftIndicatorId(IND_MACD_ID);
        tplCond.setLeftParams(Map.of("fastPeriod", 14));
        tplCond.setLeftMetricKey("macd");
        tplCond.setOperator(ComparisonOperator.GT);
        tplCond.setRightOperandType(OrchestratorRightOperandType.THRESHOLD);
        tplCond.setRightThreshold(BigDecimal.ZERO);
        tplCond.setRightParams(Map.of());
        when(templateConditionRepository.findByTemplateIdOrderByConditionGroupAscSortOrderAscIdAsc(templateId))
                .thenReturn(List.of(tplCond));

        AlgotradingEntity bot = activeBot(TF_M1_ID);
        stubOwnedBot(bot);
        TimeframeEntity m1 = timeframe(TF_M1_ID, TimeframeCode.M1, 60);
        TimeframeEntity h1 = timeframe(TF_H1_ID, TimeframeCode.H1, 3600);
        when(timeframeRepository.findAllById(any())).thenReturn(List.of(m1, h1));
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        IndicatorParameterEntity fastPeriod = new IndicatorParameterEntity();
        fastPeriod.setIndicatorId(IND_MACD_ID);
        fastPeriod.setParamKey("fastPeriod");
        fastPeriod.setDataType(IndicatorParameterDataType.INT);
        fastPeriod.setDefaultValue("12");
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of(fastPeriod));
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "symbol"), "BTCUSDT")
                .create();
        pair.setId(PAIR_ID);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(pair));
        when(timeframeRepository.findById(TF_M1_ID)).thenReturn(Optional.of(m1));

        BotOrchestratorAttachTemplateRequest request = new BotOrchestratorAttachTemplateRequest(
                templateId, BOT_ID, true, List.of(TF_M1_ID, TF_H1_ID));

        BotOrchestratorRuleView view = service.createFromTemplate(USER_ID, request);

        assertThat(view.algotradingId()).isEqualTo(BOT_ID);
        assertThat(view.enabled()).isTrue();
        assertThat(view.timeframes()).containsExactly(TimeframeCode.H1, TimeframeCode.M1);
        assertThat(view.conditions()).hasSize(1);
        assertThat(view.conditions().getFirst().conditionGroup()).isEqualTo(2);
        assertThat(view.conditions().getFirst().leftIndicatorId()).isEqualTo(IND_MACD_ID);
        assertThat(view.conditions().getFirst().leftParams()).containsEntry("fastPeriod", 14);
        verify(eventPublisher).publishEvent(new AlgotradingControlRequestedEvent(BOT_ID, BotControlCommand.RELOAD_PARAMS));
    }

    @Test
    void createFromTemplateRejectsMissingOrForeignTemplate() {
        when(templateRepository.findByIdAndUserId(999L, USER_ID)).thenReturn(Optional.empty());

        BotOrchestratorAttachTemplateRequest request = new BotOrchestratorAttachTemplateRequest(
                999L, BOT_ID, true, List.of(TF_M1_ID, TF_H1_ID));

        assertThatThrownBy(() -> service.createFromTemplate(USER_ID, request))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(ruleRepository, never()).save(any());
    }

    private static BotOrchestratorRuleEntity existingRule(long id, boolean enabled) {
        BotOrchestratorRuleEntity rule = new BotOrchestratorRuleEntity();
        rule.setId(id);
        rule.setAlgotradingId(BOT_ID);
        rule.setEnabled(enabled);
        return rule;
    }

    private void stubOwnedBot(AlgotradingEntity bot) {
        stubOwnedBot(bot, BrokerCode.BYBIT);
    }

    private void stubOwnedBot(AlgotradingEntity bot, BrokerCode brokerCode) {
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        client.setBrokerId(BROKER_ID);
        BrokerEntity broker = new BrokerEntity();
        broker.setId(BROKER_ID);
        broker.setCode(brokerCode);
        when(algotradingRepository.getRequiredById(BOT_ID)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(CLIENT_ID, USER_ID))
                .thenReturn(Optional.of(client));
        lenient().when(brokerRepository.getRequiredById(BROKER_ID)).thenReturn(broker);
    }

    private static AlgotradingEntity activeBot(long timeframeId) {
        AlgotradingEntity bot = Instancio.of(AlgotradingEntity.class)
                .set(Select.field(AlgotradingEntity.class, "brokerClientId"), CLIENT_ID)
                .set(Select.field(AlgotradingEntity.class, "instrumentPairId"), PAIR_ID)
                .set(Select.field(AlgotradingEntity.class, "timeframeId"), timeframeId)
                .set(Select.field(AlgotradingEntity.class, "status"), AlgotradingStatus.ACTIVE)
                .create();
        bot.setId(BOT_ID);
        return bot;
    }

    private static TimeframeEntity timeframe(long id, TimeframeCode code, int seconds) {
        TimeframeEntity entity = new TimeframeEntity();
        entity.setId(id);
        entity.setCode(code);
        entity.setDurationSeconds(seconds);
        return entity;
    }

    private static IndicatorEntity macdIndicator() {
        IndicatorEntity entity = new IndicatorEntity();
        entity.setId(IND_MACD_ID);
        entity.setCode(IndicatorCode.MACD);
        entity.setName("MACD");
        return entity;
    }

    private static BotOrchestratorConditionRequest validMacdCondition() {
        return conditionWithAction(OrchestratorActionType.ACTIVATE);
    }

    private static BotOrchestratorConditionRequest conditionWithAction(OrchestratorActionType actionType) {
        return new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, null, actionType);
    }

}
