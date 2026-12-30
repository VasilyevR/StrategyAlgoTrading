package rv.trading.strategy.portal.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.dto.request.BotOrchestratorAttachTemplateRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorRuleRequest;
import rv.trading.strategy.portal.dto.view.BotOrchestratorConditionView;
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
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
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
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;
import rv.trading.strategy.portal.validation.BotNoOpenExecutionConstraint;
import rv.trading.strategy.portal.validation.BotNotArchivedConstraint;
import rv.trading.strategy.portal.validation.OrchestratorConditionsConstraint;
import rv.trading.strategy.portal.validation.OrchestratorModeConstraint;
import rv.trading.strategy.portal.validation.OrchestratorRuleContext;
import rv.trading.strategy.portal.validation.OrchestratorRuleNotDuplicateConstraint;
import rv.trading.strategy.portal.validation.OrchestratorTimeframesConstraint;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
public class BotOrchestratorService {

    private static final String EXECUTION_SUMMARY_UNAVAILABLE =
            "Bot execution state could not be verified because the trading engine is unavailable. Try again later.";

    private static final List<BusinessConstraint<OrchestratorRuleContext>> RULE_CONSTRAINTS = List.of(
            new OrchestratorRuleNotDuplicateConstraint(),
            new OrchestratorTimeframesConstraint(),
            new OrchestratorConditionsConstraint(),
            new OrchestratorModeConstraint()
    );

    private final BotOrchestratorRuleRepository ruleRepository;

    private final BotOrchestratorTimeframeRepository timeframeLinkRepository;

    private final BotOrchestratorConditionRepository conditionRepository;

    private final BotOrchestratorRuleTemplateRepository templateRepository;

    private final BotOrchestratorTemplateConditionRepository templateConditionRepository;

    private final AlgotradingRepository algotradingRepository;

    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final InstrumentPairRepository instrumentPairRepository;

    private final TimeframeRepository timeframeRepository;

    private final IndicatorRepository indicatorRepository;

    private final OrchestratorConditionSupport conditionSupport;

    private final BotOrchestratorMapper mapper;

    private final ApplicationEventPublisher eventPublisher;

    private final TradingEngineClient tradingEngineClient;

    public BotOrchestratorService(BotOrchestratorRuleRepository ruleRepository,
                                  BotOrchestratorTimeframeRepository timeframeLinkRepository,
                                  BotOrchestratorConditionRepository conditionRepository,
                                  BotOrchestratorRuleTemplateRepository templateRepository,
                                  BotOrchestratorTemplateConditionRepository templateConditionRepository,
                                  AlgotradingRepository algotradingRepository,
                                  BrokerClientRepository brokerClientRepository,
                                  BrokerRepository brokerRepository,
                                  InstrumentPairRepository instrumentPairRepository,
                                  TimeframeRepository timeframeRepository,
                                  IndicatorRepository indicatorRepository,
                                  OrchestratorConditionSupport conditionSupport,
                                  BotOrchestratorMapper mapper,
                                  ApplicationEventPublisher eventPublisher,
                                  TradingEngineClient tradingEngineClient) {
        this.ruleRepository = ruleRepository;
        this.timeframeLinkRepository = timeframeLinkRepository;
        this.conditionRepository = conditionRepository;
        this.templateRepository = templateRepository;
        this.templateConditionRepository = templateConditionRepository;
        this.algotradingRepository = algotradingRepository;
        this.brokerClientRepository = brokerClientRepository;
        this.brokerRepository = brokerRepository;
        this.instrumentPairRepository = instrumentPairRepository;
        this.timeframeRepository = timeframeRepository;
        this.indicatorRepository = indicatorRepository;
        this.conditionSupport = conditionSupport;
        this.mapper = mapper;
        this.eventPublisher = eventPublisher;
        this.tradingEngineClient = tradingEngineClient;
    }

    @Transactional(readOnly = true)
    public List<BotOrchestratorRuleView> listRules(long userId) {
        List<Long> clientIds = brokerClientRepository.findByUserId(userId).stream()
                .map(client -> client.getId())
                .toList();
        if (clientIds.isEmpty()) {
            return List.of();
        }
        List<AlgotradingEntity> bots = algotradingRepository.findByBrokerClientIdInAndStatusNot(
                clientIds, AlgotradingStatus.ARCHIVED);
        if (bots.isEmpty()) {
            return List.of();
        }
        Map<Long, AlgotradingEntity> botsById = bots.stream()
                .collect(Collectors.toMap(AlgotradingEntity::getId, Function.identity()));
        List<BotOrchestratorRuleEntity> rules = ruleRepository.findByAlgotradingIdIn(botsById.keySet());
        if (rules.isEmpty()) {
            return List.of();
        }
        List<Long> ruleIds = rules.stream().map(BotOrchestratorRuleEntity::getId).toList();
        Map<Long, List<BotOrchestratorTimeframeEntity>> tfLinksByRule = timeframeLinkRepository.findByRuleIdIn(ruleIds)
                .stream().collect(Collectors.groupingBy(BotOrchestratorTimeframeEntity::getRuleId));
        Map<Long, List<BotOrchestratorConditionEntity>> conditionsByRule = conditionRepository
                .findByRuleIdInOrderByConditionGroupAscSortOrderAscIdAsc(ruleIds)
                .stream().collect(Collectors.groupingBy(BotOrchestratorConditionEntity::getRuleId));
        Map<Long, TimeframeEntity> timeframesById = timeframeRepository.findAll().stream()
                .collect(Collectors.toMap(TimeframeEntity::getId, Function.identity()));
        Map<Long, IndicatorEntity> indicatorsById = indicatorRepository.findAll().stream()
                .collect(Collectors.toMap(IndicatorEntity::getId, Function.identity()));
        Map<Long, InstrumentPairEntity> pairsById = instrumentPairRepository.findAll().stream()
                .collect(Collectors.toMap(InstrumentPairEntity::getId, Function.identity()));

        List<BotOrchestratorRuleView> views = new ArrayList<>(rules.size());
        for (BotOrchestratorRuleEntity rule : rules) {
            AlgotradingEntity bot = botsById.get(rule.getAlgotradingId());
            InstrumentPairEntity pair = pairsById.get(bot.getInstrumentPairId());
            TimeframeEntity activeTf = timeframesById.get(bot.getTimeframeId());
            TimeframeEntity observerTf = findObserverTimeframe(rule, timeframesById).orElse(null);
            List<TimeframeEntity> orderedTimeframes = orderedTimeframes(
                    tfLinksByRule.getOrDefault(rule.getId(), List.of()), timeframesById);
            List<TimeframeCode> orderedCodes = orderedTimeframes.stream()
                    .map(TimeframeEntity::getCode).toList();
            List<Long> orderedIds = orderedTimeframes.stream()
                    .map(TimeframeEntity::getId).toList();
            List<BotOrchestratorConditionView> conditionViews = conditionsByRule
                    .getOrDefault(rule.getId(), List.of())
                    .stream()
                    .map(cond -> toConditionView(cond, indicatorsById))
                    .sorted(BotOrchestratorConditionView.DISPLAY_ORDER)
                    .toList();
            views.add(mapper.toRuleView(rule, bot, pair, activeTf, observerTf, orderedCodes, orderedIds, conditionViews));
        }
        return views;
    }

    @Transactional(readOnly = true)
    public Optional<OrchestratorRuntimeConfig> findEnabledRuntimeConfig(long algotradingId) {
        Optional<BotOrchestratorRuleEntity> maybeRule = ruleRepository.findByAlgotradingId(algotradingId);
        if (maybeRule.isEmpty() || !maybeRule.get().isEnabled()) {
            return Optional.empty();
        }
        BotOrchestratorRuleEntity rule = maybeRule.get();
        List<BotOrchestratorTimeframeEntity> tfLinks = timeframeLinkRepository.findByRuleId(rule.getId());
        Map<Long, TimeframeEntity> timeframesById = timeframeRepository.findAll().stream()
                .collect(Collectors.toMap(TimeframeEntity::getId, Function.identity()));
        List<TimeframeCode> orderedTimeframes = orderedTimeframeCodes(tfLinks, timeframesById);

        List<BotOrchestratorConditionEntity> conditionEntities =
                conditionRepository.findByRuleIdOrderByConditionGroupAscSortOrderAscIdAsc(rule.getId());
        Map<Long, IndicatorEntity> indicatorsById = indicatorRepository.findAll().stream()
                .collect(Collectors.toMap(IndicatorEntity::getId, Function.identity()));
        List<OrchestratorConditionConfig> conditionConfigs = conditionEntities.stream()
                .map(cond -> toConditionConfig(cond, indicatorsById))
                .toList();

        TimeframeCode observerCode = findObserverTimeframe(rule, timeframesById)
                .map(TimeframeEntity::getCode)
                .orElse(null);
        return Optional.of(mapper.toRuntimeConfig(rule, observerCode, orderedTimeframes, conditionConfigs));
    }

    @Transactional(readOnly = true)
    public Map<Long, List<TimeframeCode>> findMonitoredTimeframesByBotIds(Collection<Long> botIds) {
        if (botIds == null || botIds.isEmpty()) {
            return Map.of();
        }
        List<BotOrchestratorRuleEntity> enabledRules = ruleRepository.findByAlgotradingIdIn(botIds).stream()
                .filter(BotOrchestratorRuleEntity::isEnabled)
                .toList();
        if (enabledRules.isEmpty()) {
            return Map.of();
        }
        List<Long> ruleIds = enabledRules.stream().map(BotOrchestratorRuleEntity::getId).toList();
        Map<Long, List<BotOrchestratorTimeframeEntity>> tfLinksByRule = timeframeLinkRepository.findByRuleIdIn(ruleIds)
                .stream().collect(Collectors.groupingBy(BotOrchestratorTimeframeEntity::getRuleId));
        Map<Long, TimeframeEntity> timeframesById = timeframeRepository.findAll().stream()
                .collect(Collectors.toMap(TimeframeEntity::getId, Function.identity()));

        Map<Long, List<TimeframeCode>> result = new LinkedHashMap<>();
        for (BotOrchestratorRuleEntity rule : enabledRules) {
            Set<TimeframeCode> codes = new LinkedHashSet<>(orderedTimeframeCodes(
                    tfLinksByRule.getOrDefault(rule.getId(), List.of()), timeframesById));
            findObserverTimeframe(rule, timeframesById)
                    .ifPresent(observerTimeframe -> codes.add(observerTimeframe.getCode()));
            result.put(rule.getAlgotradingId(), List.copyOf(codes));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Set<Long> findEnabledBotIds(Collection<Long> botIds) {
        if (botIds == null || botIds.isEmpty()) {
            return Set.of();
        }
        return ruleRepository.findByAlgotradingIdIn(botIds).stream()
                .filter(BotOrchestratorRuleEntity::isEnabled)
                .map(BotOrchestratorRuleEntity::getAlgotradingId)
                .collect(Collectors.toSet());
    }

    public BotOrchestratorRuleView create(long userId, BotOrchestratorRuleRequest request) {
        OwnedBot owned = findOwnedBotWithClient(userId, request.algotradingId());
        AlgotradingEntity bot = owned.bot();
        BusinessValidationChain.validate(bot, new BotNotArchivedConstraint());

        List<TimeframeEntity> resolvedTimeframes = resolveTimeframes(request.timeframeIds());
        Map<Long, IndicatorEntity> indicatorsById = conditionSupport.resolveIndicators(request.conditions());
        boolean exists = ruleRepository.existsByAlgotradingId(bot.getId());
        TimeframeEntity observerTimeframe = requireObserverTimeframe(request.observerTimeframeId());

        OrchestratorRuleContext context = new OrchestratorRuleContext(
                request, bot, true, exists, resolvedTimeframes, indicatorsById);
        BusinessValidationChain.validate(context, RULE_CONSTRAINTS);

        Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator =
                conditionSupport.loadParametersByIndicator(indicatorsById.keySet());

        Instant now = Instant.now();
        BotOrchestratorRuleEntity rule = mapper.toRuleEntity(
                bot.getId(), request.enabled(), request.mode(), request.observerTimeframeId(), now);
        BotOrchestratorRuleEntity savedRule = ruleRepository.save(rule);

        saveTimeframes(savedRule.getId(), resolvedTimeframes);
        List<BotOrchestratorConditionEntity> savedConditions =
                saveConditions(savedRule.getId(), request.conditions(), paramsByIndicator);

        publishReloadIfActive(bot);
        return buildSingleRuleView(savedRule, bot, resolvedTimeframes, observerTimeframe, savedConditions, indicatorsById);
    }

    public BotOrchestratorRuleView createFromTemplate(long userId, BotOrchestratorAttachTemplateRequest request) {
        BotOrchestratorRuleTemplateEntity template = templateRepository
                .findByIdAndUserId(request.templateId(), userId)
                .or(() -> templateRepository.findByIdAndUserIdIsNull(request.templateId()))
                .orElseThrow(() -> new ResourceNotFoundException("Orchestrator rule template not found"));
        List<BotOrchestratorTemplateConditionEntity> templateConditions = templateConditionRepository
                .findByTemplateIdOrderByConditionGroupAscSortOrderAscIdAsc(template.getId());
        List<BotOrchestratorConditionRequest> conditionRequests = templateConditions.stream()
                .map(this::toConditionRequest)
                .toList();
        BotOrchestratorRuleRequest ruleRequest = new BotOrchestratorRuleRequest(
                request.algotradingId(),
                Boolean.TRUE.equals(request.enabled()),
                template.getMode(),
                template.getObserverTimeframeId(),
                request.timeframeIds(),
                conditionRequests
        );
        return create(userId, ruleRequest);
    }

    public BotOrchestratorRuleView update(long userId, long ruleId, BotOrchestratorRuleRequest request) {
        BotOrchestratorRuleEntity rule = ruleRepository.getRequiredById(ruleId);
        OwnedBot owned = findOwnedBotWithClient(userId, rule.getAlgotradingId());
        AlgotradingEntity bot = owned.bot();
        BusinessValidationChain.validate(bot, new BotNotArchivedConstraint());

        List<TimeframeEntity> resolvedTimeframes = resolveTimeframes(request.timeframeIds());
        Map<Long, IndicatorEntity> indicatorsById = conditionSupport.resolveIndicators(request.conditions());

        TimeframeEntity observerTimeframe = requireObserverTimeframe(request.observerTimeframeId());
        OrchestratorRuleContext context = new OrchestratorRuleContext(
                request, bot, false, true, resolvedTimeframes, indicatorsById);
        BusinessValidationChain.validate(context, RULE_CONSTRAINTS);

        Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator =
                conditionSupport.loadParametersByIndicator(indicatorsById.keySet());
        List<BotOrchestratorConditionEntity> preparedConditions =
                buildConditions(rule.getId(), request.conditions(), paramsByIndicator);

        Instant now = Instant.now();
        Set<Long> resolvedTimeframeIds = resolvedTimeframes.stream()
                .map(TimeframeEntity::getId)
                .collect(Collectors.toSet());
        if (!resolvedTimeframeIds.contains(bot.getTimeframeId())) {
            if (bot.getStatus() == AlgotradingStatus.ACTIVE) {
                BotExecutionSummaryView summary = fetchExecutionSummary(bot.getId());
                BusinessValidationChain.validate(
                        summary,
                        new BotNoOpenExecutionConstraint(PortalBusinessError.ORCHESTRATOR_TIMEFRAME_CHANGE_REQUIRES_FLAT)
                );
            }
            TimeframeEntity lowestTimeframe = resolvedTimeframes.stream()
                    .min(Comparator.comparingInt(TimeframeEntity::getDurationSeconds))
                    .orElseThrow();
            bot.setTimeframeId(lowestTimeframe.getId());
            bot.setUpdatedAt(now);
            algotradingRepository.save(bot);
        }

        timeframeLinkRepository.deleteByRuleId(rule.getId());
        timeframeLinkRepository.flush();
        saveTimeframes(rule.getId(), resolvedTimeframes);
        conditionRepository.deleteByRuleId(rule.getId());
        conditionRepository.flush();
        List<BotOrchestratorConditionEntity> savedConditions = conditionRepository.saveAll(preparedConditions);

        rule.setEnabled(request.enabled());
        rule.setMode(mapper.resolveMode(request.mode()));
        rule.setObserverTimeframeId(request.observerTimeframeId());
        rule.setUpdatedAt(now);
        BotOrchestratorRuleEntity savedRule = ruleRepository.save(rule);
        publishReloadIfActive(bot);
        return buildSingleRuleView(savedRule, bot, resolvedTimeframes, observerTimeframe, savedConditions, indicatorsById);
    }

    public void toggleEnabled(long userId, long ruleId) {
        BotOrchestratorRuleEntity rule = ruleRepository.getRequiredById(ruleId);
        AlgotradingEntity bot = findOwnedBot(userId, rule.getAlgotradingId());
        BusinessValidationChain.validate(bot, new BotNotArchivedConstraint());

        rule.setEnabled(!rule.isEnabled());
        rule.setUpdatedAt(Instant.now());
        ruleRepository.save(rule);
        publishReloadIfActive(bot);
    }

    public void delete(long userId, long ruleId) {
        BotOrchestratorRuleEntity rule = ruleRepository.getRequiredById(ruleId);
        AlgotradingEntity bot = findOwnedBot(userId, rule.getAlgotradingId());
        BusinessValidationChain.validate(bot, new BotNotArchivedConstraint());

        ruleRepository.delete(rule);
        publishReloadIfActive(bot);
    }

    private AlgotradingEntity findOwnedBot(long userId, long algotradingId) {
        return findOwnedBotWithClient(userId, algotradingId).bot();
    }

    private OwnedBot findOwnedBotWithClient(long userId, long algotradingId) {
        AlgotradingEntity bot = algotradingRepository.getRequiredById(algotradingId);
        BrokerClientEntity client = brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Broker client not found"));
        return new OwnedBot(bot, client);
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

    private List<TimeframeEntity> resolveTimeframes(List<Long> timeframeIds) {
        if (timeframeIds == null || timeframeIds.isEmpty()) {
            return List.of();
        }
        Set<Long> distinctIds = new LinkedHashSet<>(timeframeIds);
        return timeframeRepository.findAllById(distinctIds);
    }

    private TimeframeEntity requireObserverTimeframe(Long observerTimeframeId) {
        if (observerTimeframeId == null) {
            return null;
        }
        return timeframeRepository.getRequiredById(observerTimeframeId);
    }

    private void saveTimeframes(long ruleId, List<TimeframeEntity> timeframes) {
        List<BotOrchestratorTimeframeEntity> entities = new ArrayList<>(timeframes.size());
        for (TimeframeEntity timeframe : timeframes) {
            entities.add(mapper.toTimeframeEntity(ruleId, timeframe.getId()));
        }
        timeframeLinkRepository.saveAll(entities);
    }

    private List<BotOrchestratorConditionEntity> saveConditions(
            long ruleId,
            List<BotOrchestratorConditionRequest> requests,
            Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator) {
        return conditionRepository.saveAll(buildConditions(ruleId, requests, paramsByIndicator));
    }

    private List<BotOrchestratorConditionEntity> buildConditions(
            long ruleId,
            List<BotOrchestratorConditionRequest> requests,
            Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator) {
        List<BotOrchestratorConditionEntity> entities = new ArrayList<>(requests.size());
        for (int i = 0; i < requests.size(); i++) {
            BotOrchestratorConditionRequest req = requests.get(i);
            Map<String, Object> parsedLeftParams = conditionSupport.parseIndicatorParams(
                    req.leftParams(),
                    paramsByIndicator.getOrDefault(req.leftIndicatorId(), Map.of())
            );
            Map<String, Object> parsedRightParams = Map.of();
            if (req.rightOperandType() == OrchestratorRightOperandType.INDICATOR_METRIC) {
                parsedRightParams = conditionSupport.parseIndicatorParams(
                        req.rightParams(),
                        paramsByIndicator.getOrDefault(req.rightIndicatorId(), Map.of())
                );
            }

            entities.add(mapper.toConditionEntity(ruleId, req, parsedLeftParams, parsedRightParams, i));
        }
        return entities;
    }

    private BotOrchestratorConditionRequest toConditionRequest(BotOrchestratorTemplateConditionEntity entity) {
        return new BotOrchestratorConditionRequest(
                entity.getLeftIndicatorId(),
                conditionSupport.toStringParams(entity.getLeftParams()),
                entity.getLeftMetricKey(),
                entity.getOperator(),
                entity.getRightOperandType(),
                entity.getRightThreshold(),
                entity.getRightIndicatorId(),
                conditionSupport.toStringParams(entity.getRightParams()),
                entity.getRightMetricKey(),
                entity.getConditionGroup(),
                entity.getActionType()
        );
    }

    private void publishReloadIfActive(AlgotradingEntity bot) {
        if (bot.getStatus() == AlgotradingStatus.ACTIVE) {
            eventPublisher.publishEvent(new AlgotradingControlRequestedEvent(bot.getId(), BotControlCommand.RELOAD_PARAMS));
        }
    }

    private static Optional<TimeframeEntity> findObserverTimeframe(BotOrchestratorRuleEntity rule,
                                                                   Map<Long, TimeframeEntity> timeframesById) {
        Long observerTimeframeId = rule.getObserverTimeframeId();
        if (observerTimeframeId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(timeframesById.get(observerTimeframeId));
    }

    private List<TimeframeEntity> orderedTimeframes(List<BotOrchestratorTimeframeEntity> links,
                                                    Map<Long, TimeframeEntity> timeframesById) {
        return links.stream()
                .map(link -> timeframesById.get(link.getTimeframeId()))
                .filter(tf -> tf != null)
                .sorted(Comparator.comparingInt(TimeframeEntity::getDurationSeconds).reversed())
                .toList();
    }

    private List<TimeframeCode> orderedTimeframeCodes(List<BotOrchestratorTimeframeEntity> links,
                                                      Map<Long, TimeframeEntity> timeframesById) {
        return orderedTimeframes(links, timeframesById).stream()
                .map(TimeframeEntity::getCode)
                .toList();
    }

    private OrchestratorConditionConfig toConditionConfig(BotOrchestratorConditionEntity cond,
                                                          Map<Long, IndicatorEntity> indicatorsById) {
        IndicatorEntity left = indicatorsById.get(cond.getLeftIndicatorId());
        IndicatorEntity right = cond.getRightIndicatorId() != null
                ? indicatorsById.get(cond.getRightIndicatorId())
                : null;
        return mapper.toConditionConfig(cond, left, right);
    }

    private BotOrchestratorConditionView toConditionView(BotOrchestratorConditionEntity cond,
                                                         Map<Long, IndicatorEntity> indicatorsById) {
        IndicatorEntity left = indicatorsById.get(cond.getLeftIndicatorId());
        IndicatorEntity right = cond.getRightIndicatorId() != null
                ? indicatorsById.get(cond.getRightIndicatorId())
                : null;
        return mapper.toConditionView(
                cond,
                left != null ? left.getCode() : null,
                right != null ? right.getCode() : null
        );
    }

    private BotOrchestratorRuleView buildSingleRuleView(BotOrchestratorRuleEntity rule,
                                                        AlgotradingEntity bot,
                                                        List<TimeframeEntity> resolvedTimeframes,
                                                        TimeframeEntity observerTimeframe,
                                                        List<BotOrchestratorConditionEntity> conditions,
                                                        Map<Long, IndicatorEntity> indicatorsById) {
        InstrumentPairEntity pair = instrumentPairRepository.findById(bot.getInstrumentPairId()).orElse(null);
        TimeframeEntity activeTf = timeframeRepository.findById(bot.getTimeframeId()).orElse(null);
        List<TimeframeEntity> ordered = resolvedTimeframes.stream()
                .sorted(Comparator.comparingInt(TimeframeEntity::getDurationSeconds).reversed())
                .toList();
        List<TimeframeCode> orderedCodes = ordered.stream()
                .map(TimeframeEntity::getCode)
                .toList();
        List<Long> orderedIds = ordered.stream()
                .map(TimeframeEntity::getId)
                .toList();
        List<BotOrchestratorConditionView> conditionViews = conditions.stream()
                .map(cond -> toConditionView(cond, indicatorsById))
                .sorted(BotOrchestratorConditionView.DISPLAY_ORDER)
                .toList();
        return mapper.toRuleView(rule, bot, pair, activeTf, observerTimeframe, orderedCodes, orderedIds, conditionViews);
    }

    private record OwnedBot(AlgotradingEntity bot, BrokerClientEntity client) {
    }
}
