package rv.trading.strategy.portal.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorTemplateRequest;
import rv.trading.strategy.portal.dto.view.BotOrchestratorConditionView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorTemplateView;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.mapper.BotOrchestratorTemplateMapper;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleTemplateEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTemplateConditionEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorRuleTemplateRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorTemplateConditionRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;
import rv.trading.strategy.portal.validation.OrchestratorTemplateConditionsConstraint;
import rv.trading.strategy.portal.validation.OrchestratorTemplateContext;
import rv.trading.strategy.portal.validation.OrchestratorTemplateModeConstraint;
import rv.trading.strategy.portal.validation.OrchestratorTemplateNameUniqueConstraint;
import rv.trading.strategy.portal.validation.PortalBusinessError;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
public class BotOrchestratorTemplateService {

    private static final List<BusinessConstraint<OrchestratorTemplateContext>> TEMPLATE_CONSTRAINTS = List.of(
            new OrchestratorTemplateNameUniqueConstraint(),
            new OrchestratorTemplateConditionsConstraint(),
            new OrchestratorTemplateModeConstraint()
    );

    private final BotOrchestratorRuleTemplateRepository templateRepository;

    private final BotOrchestratorTemplateConditionRepository conditionRepository;

    private final IndicatorRepository indicatorRepository;

    private final TimeframeRepository timeframeRepository;

    private final OrchestratorConditionSupport conditionSupport;

    private final BotOrchestratorTemplateMapper mapper;

    public BotOrchestratorTemplateService(BotOrchestratorRuleTemplateRepository templateRepository,
                                          BotOrchestratorTemplateConditionRepository conditionRepository,
                                          IndicatorRepository indicatorRepository,
                                          TimeframeRepository timeframeRepository,
                                          OrchestratorConditionSupport conditionSupport,
                                          BotOrchestratorTemplateMapper mapper) {
        this.templateRepository = templateRepository;
        this.conditionRepository = conditionRepository;
        this.indicatorRepository = indicatorRepository;
        this.timeframeRepository = timeframeRepository;
        this.conditionSupport = conditionSupport;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<BotOrchestratorTemplateView> listTemplates(long userId) {
        return listTemplates(userId, false);
    }

    @Transactional(readOnly = true)
    public List<BotOrchestratorTemplateView> listTemplates(long userId, boolean isAdmin) {
        List<BotOrchestratorRuleTemplateEntity> templates =
                templateRepository.findByUserIdOrUserIdIsNullOrderByNameAscIdAsc(userId);
        if (templates.isEmpty()) {
            return List.of();
        }
        List<Long> templateIds = templates.stream()
                .map(BotOrchestratorRuleTemplateEntity::getId)
                .toList();
        Map<Long, List<BotOrchestratorTemplateConditionEntity>> conditionsByTemplate = conditionRepository
                .findByTemplateIdInOrderByConditionGroupAscSortOrderAscIdAsc(templateIds)
                .stream()
                .collect(Collectors.groupingBy(BotOrchestratorTemplateConditionEntity::getTemplateId));
        Map<Long, IndicatorEntity> indicatorsById = indicatorRepository.findAll().stream()
                .collect(Collectors.toMap(IndicatorEntity::getId, Function.identity()));

        Map<Long, TimeframeEntity> timeframesById = timeframeRepository.findAll().stream()
                .collect(Collectors.toMap(TimeframeEntity::getId, Function.identity()));
        List<BotOrchestratorTemplateView> views = new ArrayList<>(templates.size());
        for (BotOrchestratorRuleTemplateEntity template : templates) {
            List<BotOrchestratorConditionView> conditionViews = conditionsByTemplate
                    .getOrDefault(template.getId(), List.of())
                    .stream()
                    .map(cond -> toConditionView(cond, indicatorsById))
                    .sorted(BotOrchestratorConditionView.DISPLAY_ORDER)
                    .toList();
            TimeframeEntity observerTimeframe = template.getObserverTimeframeId() == null
                    ? null
                    : timeframesById.get(template.getObserverTimeframeId());
            views.add(mapper.toTemplateView(template, observerTimeframe,
                    isEditable(template, userId, isAdmin), conditionViews));
        }
        return views;
    }

    public BotOrchestratorTemplateView create(long userId, BotOrchestratorTemplateRequest request) {
        return create(userId, false, request);
    }

    public BotOrchestratorTemplateView create(long userId, boolean isAdmin,
                                              BotOrchestratorTemplateRequest request) {
        String normalizedName = request.name().trim();
        boolean publicTemplate = isAdmin && Boolean.TRUE.equals(request.publicTemplate());
        if (Boolean.TRUE.equals(request.publicTemplate()) && !isAdmin) {
            throw new BusinessValidationException(
                    PortalBusinessError.ORCHESTRATOR_PUBLIC_TEMPLATE_ADMIN_REQUIRED,
                    PortalBusinessError.ORCHESTRATOR_PUBLIC_TEMPLATE_ADMIN_REQUIRED.messageTemplate());
        }
        BotOrchestratorTemplateRequest normalizedRequest =
                new BotOrchestratorTemplateRequest(normalizedName, request.description(),
                        publicTemplate, request.mode(), request.observerTimeframeId(), request.conditions());
        Map<Long, IndicatorEntity> indicatorsById = conditionSupport.resolveIndicators(normalizedRequest.conditions());
        boolean exists = publicTemplate
                ? templateRepository.existsPublicTemplateByNameIgnoreCase(normalizedName)
                : templateRepository.existsByUserIdAndName(userId, normalizedName);
        TimeframeEntity observerTimeframe = requireObserverTimeframe(request.observerTimeframeId());

        OrchestratorTemplateContext context = new OrchestratorTemplateContext(
                normalizedRequest, exists, indicatorsById);
        BusinessValidationChain.validate(context, TEMPLATE_CONSTRAINTS);

        Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator =
                conditionSupport.loadParametersByIndicator(indicatorsById.keySet());

        Instant now = Instant.now();
        BotOrchestratorRuleTemplateEntity template = mapper.toTemplateEntity(
                publicTemplate ? null : userId,
                normalizedName,
                normalizedDescription(request.description()),
                request.mode(),
                request.observerTimeframeId(),
                now);
        BotOrchestratorRuleTemplateEntity savedTemplate = templateRepository.save(template);
        List<BotOrchestratorTemplateConditionEntity> savedConditions = conditionRepository.saveAll(
                buildConditions(savedTemplate.getId(), normalizedRequest.conditions(), paramsByIndicator));

        log.info("Created orchestrator template id={} userId={} name={}",
                savedTemplate.getId(), userId, normalizedName);
        return buildTemplateView(savedTemplate, savedConditions, indicatorsById, observerTimeframe, userId, isAdmin);
    }

    public BotOrchestratorTemplateView update(long userId, long templateId, BotOrchestratorTemplateRequest request) {
        return update(userId, false, templateId, request);
    }

    public BotOrchestratorTemplateView update(long userId, boolean isAdmin, long templateId,
                                              BotOrchestratorTemplateRequest request) {
        BotOrchestratorRuleTemplateEntity template = findEditableTemplate(userId, isAdmin, templateId);
        String normalizedName = request.name().trim();
        boolean publicTemplate = isAdmin && request.publicTemplate() != null
                ? request.publicTemplate()
                : template.getUserId() == null;
        BotOrchestratorTemplateRequest normalizedRequest =
                new BotOrchestratorTemplateRequest(normalizedName, request.description(),
                        publicTemplate, request.mode(), request.observerTimeframeId(), request.conditions());
        Map<Long, IndicatorEntity> indicatorsById = conditionSupport.resolveIndicators(normalizedRequest.conditions());
        boolean exists = publicTemplate
                ? templateRepository.existsOtherPublicTemplateByNameIgnoreCase(normalizedName, templateId)
                : templateRepository.existsByUserIdAndNameAndIdNot(userId, normalizedName, templateId);
        TimeframeEntity observerTimeframe = requireObserverTimeframe(request.observerTimeframeId());

        OrchestratorTemplateContext context = new OrchestratorTemplateContext(
                normalizedRequest, exists, indicatorsById);
        BusinessValidationChain.validate(context, TEMPLATE_CONSTRAINTS);

        Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator =
                conditionSupport.loadParametersByIndicator(indicatorsById.keySet());
        List<BotOrchestratorTemplateConditionEntity> preparedConditions =
                buildConditions(template.getId(), normalizedRequest.conditions(), paramsByIndicator);

        conditionRepository.deleteByTemplateId(template.getId());
        conditionRepository.flush();
        List<BotOrchestratorTemplateConditionEntity> savedConditions =
                conditionRepository.saveAll(preparedConditions);

        template.setName(normalizedName);
        template.setDescription(normalizedDescription(request.description()));
        template.setMode(mapper.resolveMode(request.mode()));
        template.setObserverTimeframeId(request.observerTimeframeId());
        template.setUserId(publicTemplate ? null : userId);
        template.setUpdatedAt(Instant.now());
        BotOrchestratorRuleTemplateEntity savedTemplate = templateRepository.save(template);

        log.info("Updated orchestrator template id={} userId={} name={}",
                savedTemplate.getId(), userId, normalizedName);
        return buildTemplateView(savedTemplate, savedConditions, indicatorsById, observerTimeframe, userId, isAdmin);
    }

    public void delete(long userId, long templateId) {
        delete(userId, false, templateId);
    }

    public void delete(long userId, boolean isAdmin, long templateId) {
        BotOrchestratorRuleTemplateEntity template = findEditableTemplate(userId, isAdmin, templateId);
        templateRepository.delete(template);
        log.info("Deleted orchestrator template id={} userId={}", templateId, userId);
    }

    private BotOrchestratorRuleTemplateEntity findEditableTemplate(long userId, boolean isAdmin,
                                                                    long templateId) {
        BotOrchestratorRuleTemplateEntity template = templateRepository.findById(templateId)
                .orElseThrow(() -> new ResourceNotFoundException("Orchestrator rule template not found"));
        if (isEditable(template, userId, isAdmin)) {
            return template;
        }
        throw new ResourceNotFoundException("Orchestrator rule template not found");
    }

    private String normalizedDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.trim();
    }

    private TimeframeEntity requireObserverTimeframe(Long observerTimeframeId) {
        if (observerTimeframeId == null) {
            return null;
        }
        return timeframeRepository.getRequiredById(observerTimeframeId);
    }

    private List<BotOrchestratorTemplateConditionEntity> buildConditions(
            long templateId,
            List<BotOrchestratorConditionRequest> requests,
            Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator) {
        List<BotOrchestratorTemplateConditionEntity> entities = new ArrayList<>(requests.size());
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
            entities.add(mapper.toConditionEntity(templateId, req, parsedLeftParams, parsedRightParams, i));
        }
        return entities;
    }

    private BotOrchestratorTemplateView buildTemplateView(
            BotOrchestratorRuleTemplateEntity template,
            List<BotOrchestratorTemplateConditionEntity> conditions,
            Map<Long, IndicatorEntity> indicatorsById,
            TimeframeEntity observerTimeframe,
            long userId,
            boolean isAdmin) {
        List<BotOrchestratorConditionView> conditionViews = conditions.stream()
                .map(cond -> toConditionView(cond, indicatorsById))
                .sorted(BotOrchestratorConditionView.DISPLAY_ORDER)
                .toList();
        return mapper.toTemplateView(template, observerTimeframe, isEditable(template, userId, isAdmin), conditionViews);
    }

    private boolean isEditable(BotOrchestratorRuleTemplateEntity template, long userId, boolean isAdmin) {
        return Objects.equals(template.getUserId(), userId)
                || (template.getUserId() == null && isAdmin);
    }

    private BotOrchestratorConditionView toConditionView(BotOrchestratorTemplateConditionEntity cond,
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
}
