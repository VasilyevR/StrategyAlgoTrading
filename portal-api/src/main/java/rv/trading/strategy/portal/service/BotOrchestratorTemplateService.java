package rv.trading.strategy.portal.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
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
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorRuleTemplateRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorTemplateConditionRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.validation.OrchestratorTemplateConditionsConstraint;
import rv.trading.strategy.portal.validation.OrchestratorTemplateContext;
import rv.trading.strategy.portal.validation.OrchestratorTemplateNameUniqueConstraint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
public class BotOrchestratorTemplateService {

    private static final List<BusinessConstraint<OrchestratorTemplateContext>> TEMPLATE_CONSTRAINTS = List.of(
            new OrchestratorTemplateNameUniqueConstraint(),
            new OrchestratorTemplateConditionsConstraint()
    );

    private final BotOrchestratorRuleTemplateRepository templateRepository;

    private final BotOrchestratorTemplateConditionRepository conditionRepository;

    private final IndicatorRepository indicatorRepository;

    private final OrchestratorConditionSupport conditionSupport;

    private final BotOrchestratorTemplateMapper mapper;

    public BotOrchestratorTemplateService(BotOrchestratorRuleTemplateRepository templateRepository,
                                          BotOrchestratorTemplateConditionRepository conditionRepository,
                                          IndicatorRepository indicatorRepository,
                                          OrchestratorConditionSupport conditionSupport,
                                          BotOrchestratorTemplateMapper mapper) {
        this.templateRepository = templateRepository;
        this.conditionRepository = conditionRepository;
        this.indicatorRepository = indicatorRepository;
        this.conditionSupport = conditionSupport;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<BotOrchestratorTemplateView> listTemplates(long userId) {
        List<BotOrchestratorRuleTemplateEntity> templates =
                templateRepository.findByUserIdOrderByNameAscIdAsc(userId);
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

        List<BotOrchestratorTemplateView> views = new ArrayList<>(templates.size());
        for (BotOrchestratorRuleTemplateEntity template : templates) {
            List<BotOrchestratorConditionView> conditionViews = conditionsByTemplate
                    .getOrDefault(template.getId(), List.of())
                    .stream()
                    .map(cond -> toConditionView(cond, indicatorsById))
                    .toList();
            views.add(mapper.toTemplateView(template, conditionViews));
        }
        return views;
    }

    public BotOrchestratorTemplateView create(long userId, BotOrchestratorTemplateRequest request) {
        String normalizedName = request.name().trim();
        BotOrchestratorTemplateRequest normalizedRequest =
                new BotOrchestratorTemplateRequest(normalizedName, request.conditions());
        Map<Long, IndicatorEntity> indicatorsById = conditionSupport.resolveIndicators(normalizedRequest.conditions());
        boolean exists = templateRepository.existsByUserIdAndName(userId, normalizedName);

        OrchestratorTemplateContext context = new OrchestratorTemplateContext(
                normalizedRequest, exists, indicatorsById);
        BusinessValidationChain.validate(context, TEMPLATE_CONSTRAINTS);

        Map<Long, Map<String, IndicatorParameterEntity>> paramsByIndicator =
                conditionSupport.loadParametersByIndicator(indicatorsById.keySet());

        Instant now = Instant.now();
        BotOrchestratorRuleTemplateEntity template = mapper.toTemplateEntity(userId, normalizedName, now);
        BotOrchestratorRuleTemplateEntity savedTemplate = templateRepository.save(template);
        List<BotOrchestratorTemplateConditionEntity> savedConditions = conditionRepository.saveAll(
                buildConditions(savedTemplate.getId(), normalizedRequest.conditions(), paramsByIndicator));

        log.info("Created orchestrator template id={} userId={} name={}",
                savedTemplate.getId(), userId, normalizedName);
        return buildTemplateView(savedTemplate, savedConditions, indicatorsById);
    }

    public BotOrchestratorTemplateView update(long userId, long templateId, BotOrchestratorTemplateRequest request) {
        BotOrchestratorRuleTemplateEntity template = findOwnedTemplate(userId, templateId);
        String normalizedName = request.name().trim();
        BotOrchestratorTemplateRequest normalizedRequest =
                new BotOrchestratorTemplateRequest(normalizedName, request.conditions());
        Map<Long, IndicatorEntity> indicatorsById = conditionSupport.resolveIndicators(normalizedRequest.conditions());
        boolean exists = templateRepository.existsByUserIdAndNameAndIdNot(userId, normalizedName, templateId);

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
        template.setUpdatedAt(Instant.now());
        BotOrchestratorRuleTemplateEntity savedTemplate = templateRepository.save(template);

        log.info("Updated orchestrator template id={} userId={} name={}",
                savedTemplate.getId(), userId, normalizedName);
        return buildTemplateView(savedTemplate, savedConditions, indicatorsById);
    }

    public void delete(long userId, long templateId) {
        BotOrchestratorRuleTemplateEntity template = findOwnedTemplate(userId, templateId);
        templateRepository.delete(template);
        log.info("Deleted orchestrator template id={} userId={}", templateId, userId);
    }

    private BotOrchestratorRuleTemplateEntity findOwnedTemplate(long userId, long templateId) {
        return templateRepository.findByIdAndUserId(templateId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Orchestrator rule template not found"));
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
            Map<Long, IndicatorEntity> indicatorsById) {
        List<BotOrchestratorConditionView> conditionViews = conditions.stream()
                .map(cond -> toConditionView(cond, indicatorsById))
                .toList();
        return mapper.toTemplateView(template, conditionViews);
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
