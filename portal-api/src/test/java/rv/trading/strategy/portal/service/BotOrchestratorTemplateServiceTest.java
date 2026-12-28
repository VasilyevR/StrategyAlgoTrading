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
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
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
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorRuleTemplateRepository;
import rv.trading.strategy.portal.persistence.repository.BotOrchestratorTemplateConditionRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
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

    @Mock
    private BotOrchestratorRuleTemplateRepository templateRepository;

    @Mock
    private BotOrchestratorTemplateConditionRepository conditionRepository;

    @Mock
    private IndicatorRepository indicatorRepository;

    @Mock
    private IndicatorParameterRepository indicatorParameterRepository;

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
                BigDecimal.ZERO, null, Map.of(), null, 2);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(name, null, false, List.of(cond));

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
        when(templateRepository.existsByUserIdAndName(null, "Public MACD")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Public MACD", "MACD trend activation template", true,
                List.of(validCondition()));

        BotOrchestratorTemplateView view = service.create(USER_ID, true, request);

        assertThat(view.ownerId()).isNull();
        assertThat(view.publicTemplate()).isTrue();
        assertThat(view.description()).isEqualTo("MACD trend activation template");

        ArgumentCaptor<BotOrchestratorRuleTemplateEntity> templateCaptor =
                ArgumentCaptor.forClass(BotOrchestratorRuleTemplateEntity.class);
        verify(templateRepository).save(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getUserId()).isNull();
        assertThat(templateCaptor.getValue().getDescription()).isEqualTo("MACD trend activation template");
    }

    @Test
    void createRejectsDuplicateNameForUser() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Trend")).thenReturn(true);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));

        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Trend", null, false, List.of(validCondition()));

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
                BigDecimal.ZERO, null, Map.of(), null, 1);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Bad Metric", null, false, List.of(badCond));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ORCHESTRATOR_INVALID_METRIC_KEY.code());
    }

    @Test
    void createRejectsUnknownIndicatorParameter() {
        when(templateRepository.existsByUserIdAndName(USER_ID, "Bad Param")).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of());

        BotOrchestratorConditionRequest badCond = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("unknownParam", "5"), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Bad Param", null, false, List.of(badCond));

        assertThatThrownBy(() -> service.create(USER_ID, request))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER.code());
    }

    @Test
    void updateReplacesConditionsAndValidatesOwnership() {
        BotOrchestratorRuleTemplateEntity existing = existingTemplate();
        when(templateRepository.findByIdAndUserId(TEMPLATE_ID, USER_ID)).thenReturn(Optional.of(existing));
        when(templateRepository.existsByUserIdAndNameAndIdNot(USER_ID, "Renamed", TEMPLATE_ID)).thenReturn(false);
        when(indicatorRepository.findAllById(any())).thenReturn(List.of(macdIndicator()));
        when(indicatorParameterRepository.findByIndicatorIdIn(any())).thenReturn(List.of(fastPeriodParam()));

        BotOrchestratorConditionRequest cond = new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of("fastPeriod", "9"), "macd",
                ComparisonOperator.GT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ONE, null, Map.of(), null, 1);
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest("Renamed", null, false, List.of(cond));

        BotOrchestratorTemplateView view = service.update(USER_ID, TEMPLATE_ID, request);

        assertThat(view.name()).isEqualTo("Renamed");
        assertThat(view.conditions()).hasSize(1);
        assertThat(view.conditions().getFirst().leftParams()).containsEntry("fastPeriod", 9);
        verify(conditionRepository).deleteByTemplateId(TEMPLATE_ID);
        verify(conditionRepository).flush();
    }

    @Test
    void updateAndDeleteRejectForeignTemplate() {
        when(templateRepository.findByIdAndUserId(TEMPLATE_ID, USER_ID)).thenReturn(Optional.empty());
        BotOrchestratorTemplateRequest request = new BotOrchestratorTemplateRequest(
                "Any", null, false, List.of(validCondition()));

        assertThatThrownBy(() -> service.update(USER_ID, TEMPLATE_ID, request))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete(USER_ID, TEMPLATE_ID))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(templateRepository, never()).delete(any());
    }

    @Test
    void deleteRemovesOwnedTemplate() {
        BotOrchestratorRuleTemplateEntity existing = existingTemplate();
        when(templateRepository.findByIdAndUserId(TEMPLATE_ID, USER_ID)).thenReturn(Optional.of(existing));

        service.delete(USER_ID, TEMPLATE_ID);

        verify(templateRepository).delete(existing);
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
        BotOrchestratorRuleTemplateEntity entity = new BotOrchestratorRuleTemplateEntity();
        entity.setId(TEMPLATE_ID);
        entity.setUserId(USER_ID);
        entity.setName("Initial");
        return entity;
    }

    private static BotOrchestratorConditionRequest validCondition() {
        return new BotOrchestratorConditionRequest(
                IND_MACD_ID, Map.of(), "macd",
                ComparisonOperator.LT, OrchestratorRightOperandType.THRESHOLD,
                BigDecimal.ZERO, null, Map.of(), null, 1);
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
