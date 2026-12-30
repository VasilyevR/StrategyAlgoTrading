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
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.dto.request.BotOrchestratorTemplateRequest;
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
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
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
class BotOrchestratorTemplateServiceTest {

    private static final long USER_ID = 10L;

    private static final long TEMPLATE_ID = 700L;

    private static final long IND_MACD_ID = 100L;

    private static final long TF_M5_ID = 2L;

    @Mock
    private BotOrchestratorRuleTemplateRepository templateRepository;

    @Mock
    private BotOrchestratorTemplateConditionRepository conditionRepository;

    @Mock
    private IndicatorRepository indicatorRepository;

    @Mock
    private IndicatorParameterRepository indicatorParameterRepository;

    @Mock
    private TimeframeRepository timeframeRepository;

    private BotOrchestratorTemplateService service;

    @BeforeEach
    void setUp() {
        OrchestratorConditionSupport conditionSupport = new OrchestratorConditionSupport(
                indicatorRepository,
                indicatorParameterRepository,
                new IndicatorParameterValidator()
        );
        service = new BotOrchestratorTemplateService(
                templateRepository,
                conditionRepository,
                indicatorRepository,
                timeframeRepository,
                conditionSupport,
                Mappers.getMapper(BotOrchestratorTemplateMapper.class)
        );
        lenient().when(templateRepository.save(any(BotOrchestratorRuleTemplateEntity.class)))
                .thenAnswer(invocation -> {
                    BotOrchestratorRuleTemplateEntity entity = invocation.getArgument(0);
                    if (entity.getId() == null) {
                        entity.setId(TEMPLATE_ID);
                    }
                    return entity;
                });
        lenient().when(conditionRepository.saveAll(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createPersistsTemplateAndConditions() {
        String name = Instancio.create(String.class);
        when(templateRepository.existsByUserIdAndName(USER_ID, name)).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of(fastPeriodParam()));

        BotOrchestratorConditionRequest cond = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("fastPeriod", "14"), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 2, OrchestratorActionType.ACTIVATE);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(name, null, false, null, null, List.of(cond));

        BotOrchestratorTemplateView view = service.create(USER_ID, request);

        assertThat(view.id()).isEqualTo(TEMPLATE_ID);
        assertThat(view.name()).isEqualTo(name);
        assertThat(view.conditions()).hasSize(1);
        assertThat(view.conditions().getFirst().leftIndicatorId()).isEqualTo(IND_MACD_ID);
        assertThat(view.conditions().getFirst().leftIndicatorCode()).isEqualTo(IndicatorCode.MACD);
        assertThat(view.conditions().getFirst().leftParams()).containsEntry("fastPeriod", 14);
        assertThat(view.conditions().getFirst().conditionGroup()).isEqualTo(2);

        ArgumentCaptor<BotOrchestratorRuleTemplateEntity> templateCaptor =
                ArgumentCaptor.forClass(BotOrchestratorRuleTemplateEntity.class);
        verify(templateRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getUserId()).isEqualTo(USER_ID);
        assertThat(templateCaptor.getValue().getName()).isEqualTo(name);
    }

    @Test
    void adminCanCreatePublicTemplateWithDescription() {
        when(templateRepository.existsPublicTemplateByNameIgnoreCase("Public MACD")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Public MACD", "MACD trend activation template", true,
                null, null, List.of(validCondition()));

        BotOrchestratorTemplateView view = service.create(USER_ID, true, request);

        assertThat(view.ownerId()).isNull();
        assertThat(view.publicTemplate()).isTrue();
        assertThat(view.editable()).isTrue();
        assertThat(view.description()).isEqualTo("MACD trend activation template");

        ArgumentCaptor<BotOrchestratorRuleTemplateEntity> templateCaptor =
                ArgumentCaptor.forClass(BotOrchestratorRuleTemplateEntity.class);
        verify(templateRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getUserId()).isNull();
        assertThat(templateCaptor.getValue().getDescription()).isEqualTo("MACD trend activation template");
    }

    @Test
    void nonAdminCannotCreatePublicTemplate() {
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Public MACD", null, true, null, null, List.of(validCondition()));

        assertThatThrownBy(() -> service.create(USER_ID, false, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_PUBLIC_TEMPLATE_ADMIN_REQUIRED.code());
        verify(templateRepository, never()).save(any());
    }

    @Test
    void publicTemplateNameCollisionIsCaseInsensitive() {
        when(templateRepository.existsPublicTemplateByNameIgnoreCase("public macd")).thenReturn(true);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "public macd", null, true, null, null, List.of(validCondition()));

        assertThatThrownBy(() -> service.create(USER_ID, true, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_TEMPLATE_NAME_EXISTS.code());
        verify(templateRepository, never()).save(any());
    }

    @Test
    void updateRejectsPublicTemplateNameCollisionIgnoringCase() {
        BotOrchestratorRuleTemplateEntity publicTemplate = template(TEMPLATE_ID, null, "First");
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(publicTemplate));
        when(templateRepository.existsOtherPublicTemplateByNameIgnoreCase("public macd", TEMPLATE_ID))
                .thenReturn(true);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "public macd", null, true, null, null, List.of(validCondition()));

        assertThatThrownBy(() -> service.update(USER_ID, true, TEMPLATE_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_TEMPLATE_NAME_EXISTS.code());
        verify(templateRepository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateNameForUser() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Trend")).thenReturn(true);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Trend", null, false, null, null, List.of(validCondition()));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_TEMPLATE_NAME_EXISTS.code());
        verify(templateRepository, never()).save(any());
    }

    @Test
    void createRejectsInvalidMetricKey() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Bad Metric")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorConditionRequest badCond = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "bogusMetric",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Bad Metric", null, false, null, null, List.of(badCond));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_INVALID_METRIC_KEY.code());
    }

    @Test
    void createRejectsStepLadderTemplateWithoutObserverTimeframe() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Ladder")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Ladder", null, false, OrchestratorMode.STEP_LADDER, null,
                List.of(conditionWithAction(OrchestratorActionType.STEP_UP)));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_OBSERVER_TIMEFRAME_REQUIRED.code());
    }

    @Test
    void createRejectsStepConditionInPriorityModeTemplate() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Priority")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Priority", null, false, OrchestratorMode.PRIORITY_STICKY, null,
                List.of(conditionWithAction(OrchestratorActionType.STEP_UP)));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_ACTION_NOT_ALLOWED_FOR_MODE.code());
    }

    @Test
    void createStepLadderTemplateReturnsObserverTimeframeAndActionType() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Ladder")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of(fastPeriodParam()));
        when(timeframeRepository.getRequiredById(TF_M5_ID))
                .thenReturn(timeframe(TF_M5_ID, TimeframeCode.M5, 300));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Ladder", null, false, OrchestratorMode.STEP_LADDER, TF_M5_ID,
                List.of(conditionWithAction(OrchestratorActionType.STEP_UP)));

        BotOrchestratorTemplateView view = service.create(USER_ID, request);

        assertThat(view.mode()).isEqualTo(OrchestratorMode.STEP_LADDER);
        assertThat(view.observerTimeframeId()).isEqualTo(TF_M5_ID);
        assertThat(view.observerTimeframeCode()).isEqualTo(TimeframeCode.M5);
        assertThat(view.conditions().getFirst().actionType()).isEqualTo(OrchestratorActionType.STEP_UP);
    }

    @Test
    void createRejectsUnknownIndicatorParameter() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Bad Param")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());

        BotOrchestratorConditionRequest badCond = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("unknownParam", "5"), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Bad Param", null, false, null, null, List.of(badCond));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER.code());
    }

    @Test
    void updateReplacesConditionsAndValidatesOwnership() {
        BotOrchestratorRuleTemplateEntity existing = existingTemplate();
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(existing));
        when(templateRepository.existsByUserIdAndNameAndIdNot(USER_ID, "Renamed", TEMPLATE_ID)).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of(fastPeriodParam()));

        BotOrchestratorConditionRequest cond = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("fastPeriod", "9"), "macd",
                ComparisonOperator.GT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ONE, null, Map.of(), null, 1, OrchestratorActionType.ACTIVATE);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest("Renamed", null, true, null, null, List.of(cond));

        BotOrchestratorTemplateView view = service.update(USER_ID, TEMPLATE_ID, request);

        assertThat(view.name()).isEqualTo("Renamed");
        assertThat(view.publicTemplate()).isFalse();
        assertThat(view.editable()).isTrue();
        assertThat(view.conditions()).hasSize(1);
        assertThat(view.conditions().getFirst().leftParams()).containsEntry("fastPeriod", 9);
        verify(conditionRepository).deleteByTemplateId(TEMPLATE_ID);
        verify(conditionRepository).flush();
    }

    @Test
    void adminCanChangePrivateTemplateToPublic() {
        BotOrchestratorRuleTemplateEntity existing = existingTemplate();
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(existing));
        when(templateRepository.existsOtherPublicTemplateByNameIgnoreCase("Initial", TEMPLATE_ID))
                .thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Initial", null, true, null, null, List.of(validCondition()));

        BotOrchestratorTemplateView view = service.update(USER_ID, true, TEMPLATE_ID, request);

        assertThat(view.publicTemplate()).isTrue();
        assertThat(view.ownerId()).isNull();
        assertThat(view.editable()).isTrue();
        verify(templateRepository).existsOtherPublicTemplateByNameIgnoreCase("Initial", TEMPLATE_ID);
        verify(templateRepository, never()).existsByUserIdAndNameAndIdNot(USER_ID, "Initial", TEMPLATE_ID);
        ArgumentCaptor<BotOrchestratorRuleTemplateEntity> templateCaptor =
                ArgumentCaptor.forClass(BotOrchestratorRuleTemplateEntity.class);
        verify(templateRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getUserId()).isNull();
    }

    @Test
    void adminCanChangePublicTemplateToPrivate() {
        BotOrchestratorRuleTemplateEntity existing = template(TEMPLATE_ID, null, "Public");
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(existing));
        when(templateRepository.existsByUserIdAndNameAndIdNot(USER_ID, "Public", TEMPLATE_ID))
                .thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Public", null, false, null, null, List.of(validCondition()));

        BotOrchestratorTemplateView view = service.update(USER_ID, true, TEMPLATE_ID, request);

        assertThat(view.publicTemplate()).isFalse();
        assertThat(view.ownerId()).isEqualTo(USER_ID);
        assertThat(view.editable()).isTrue();
        verify(templateRepository).existsByUserIdAndNameAndIdNot(USER_ID, "Public", TEMPLATE_ID);
        verify(templateRepository, never()).existsOtherPublicTemplateByNameIgnoreCase("Public", TEMPLATE_ID);
        ArgumentCaptor<BotOrchestratorRuleTemplateEntity> templateCaptor =
                ArgumentCaptor.forClass(BotOrchestratorRuleTemplateEntity.class);
        verify(templateRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getUserId()).isEqualTo(USER_ID);
    }

    @Test
    void updateAndDeleteRejectForeignTemplate() {
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.empty());
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Any", null, false, null, null, List.of(validCondition()));

        assertThatThrownBy(() -> service.update(USER_ID, TEMPLATE_ID, request))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(USER_ID, TEMPLATE_ID))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(templateRepository, never()).delete(any());
    }

    @Test
    void deleteRemovesOwnedTemplate() {
        BotOrchestratorRuleTemplateEntity existing = existingTemplate();
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(existing));

        service.delete(USER_ID, TEMPLATE_ID);

        verify(templateRepository).delete(existing);
    }

    @Test
    void adminCannotEditOrDeleteAnotherUsersPrivateTemplate() {
        BotOrchestratorRuleTemplateEntity foreignTemplate = template(TEMPLATE_ID, USER_ID + 1, "Private");
        when(templateRepository.findById(TEMPLATE_ID)).thenReturn(Optional.of(foreignTemplate));
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Changed", null, false, null, null, List.of(validCondition()));

        assertThatThrownBy(() -> service.update(USER_ID, true, TEMPLATE_ID, request))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(USER_ID, true, TEMPLATE_ID))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(templateRepository, never()).save(any());
        verify(templateRepository, never()).delete(any());
        verify(conditionRepository, never()).deleteByTemplateId(TEMPLATE_ID);
    }

    @Test
    void listTemplatesMarksOnlyOwnedOrAdminPublicTemplatesEditable() {
        BotOrchestratorRuleTemplateEntity ownedTemplate = template(TEMPLATE_ID, USER_ID, "Owned");
        BotOrchestratorRuleTemplateEntity foreignTemplate = template(TEMPLATE_ID + 1, USER_ID + 1, "Foreign");
        BotOrchestratorRuleTemplateEntity publicTemplate = template(TEMPLATE_ID + 2, null, "Public");
        List<BotOrchestratorRuleTemplateEntity> templates =
                List.of(ownedTemplate, foreignTemplate, publicTemplate);
        when(templateRepository.findByUserIdOrUserIdIsNullOrderByNameAscIdAsc(USER_ID)).thenReturn(templates);
        when(conditionRepository.findByTemplateIdInOrderByConditionGroupAscSortOrderAscIdAsc(
                List.of(TEMPLATE_ID, TEMPLATE_ID + 1, TEMPLATE_ID + 2))).thenReturn(List.of());
        when(indicatorRepository.findAll()).thenReturn(List.of());

        List<BotOrchestratorTemplateView> userViews = service.listTemplates(USER_ID, false);
        List<BotOrchestratorTemplateView> adminViews = service.listTemplates(USER_ID, true);

        assertThat(userViews).extracting(BotOrchestratorTemplateView::editable)
                .containsExactly(true, false, false);
        assertThat(adminViews).extracting(BotOrchestratorTemplateView::editable)
                .containsExactly(true, false, true);
    }

    @Test
    void listTemplatesReturnsMappedViews() {
        BotOrchestratorRuleTemplateEntity existing = existingTemplate();
        BotOrchestratorTemplateConditionEntity cond = Instancio.of(BotOrchestratorTemplateConditionEntity.class)
                .set(Select.field(BotOrchestratorTemplateConditionEntity.class, "templateId"), TEMPLATE_ID)
                .set(Select.field(BotOrchestratorTemplateConditionEntity.class, "leftIndicatorId"), IND_MACD_ID)
                .set(Select.field(BotOrchestratorTemplateConditionEntity.class, "rightIndicatorId"), null)
                .set(Select.field(BotOrchestratorTemplateConditionEntity.class, "rightOperandType"),
                        OrchestratorRightOperandType.THRESHOLD)
                .create();
        when(templateRepository.findByUserIdOrUserIdIsNullOrderByNameAscIdAsc(USER_ID)).thenReturn(List.of(existing));
        when(conditionRepository.findByTemplateIdInOrderByConditionGroupAscSortOrderAscIdAsc(List.of(TEMPLATE_ID)))
                .thenReturn(List.of(cond));
        when(indicatorRepository.findAll()).thenReturn(List.of(macdIndicator()));

        List<BotOrchestratorTemplateView> views = service.listTemplates(USER_ID);

        assertThat(views).hasSize(1);
        assertThat(views.getFirst().id()).isEqualTo(TEMPLATE_ID);
        assertThat(views.getFirst().name()).isEqualTo(existing.getName());
        assertThat(views.getFirst().conditions()).hasSize(1);
        assertThat(views.getFirst().conditions().getFirst().leftMetricKey()).isEqualTo(cond.getLeftMetricKey());
    }

    private static BotOrchestratorRuleTemplateEntity existingTemplate() {
        return template(TEMPLATE_ID, USER_ID, "Initial");
    }

    private static BotOrchestratorRuleTemplateEntity template(long id, Long ownerId, String name) {
        BotOrchestratorRuleTemplateEntity entity = new BotOrchestratorRuleTemplateEntity();
        entity.setId(id);
        entity.setUserId(ownerId);
        entity.setName(name);
        return entity;
    }

    private static BotOrchestratorConditionRequest validCondition() {
        return conditionWithAction(OrchestratorActionType.ACTIVATE);
    }

    private static BotOrchestratorConditionRequest conditionWithAction(OrchestratorActionType actionType) {
        return new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1, actionType);
    }

    private static TimeframeEntity timeframe(long id, TimeframeCode code, int seconds) {
        TimeframeEntity entity = new TimeframeEntity();
        entity.setId(id);
        entity.setCode(code);
        entity.setDurationSeconds(seconds);
        return entity;
    }

    private static IndicatorEntity macdIndicator() {
        IndicatorEntity indicator = new IndicatorEntity();
        indicator.setId(IND_MACD_ID);
        indicator.setCode(IndicatorCode.MACD);
        indicator.setName("MACD");
        return indicator;
    }

    private static IndicatorParameterEntity fastPeriodParam() {
        IndicatorParameterEntity param = new IndicatorParameterEntity();
        param.setIndicatorId(IND_MACD_ID);
        param.setParamKey("fastPeriod");
        param.setDataType(IndicatorParameterDataType.INT);
        param.setDefaultValue("12");
        return param;
    }
}
