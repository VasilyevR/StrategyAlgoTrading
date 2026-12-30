package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.dto.view.BotOrchestratorConditionView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorTemplateView;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleTemplateEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTemplateConditionEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BotOrchestratorTemplateMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", source = "userId")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "description", source = "description")
    @Mapping(target = "createdAt", source = "now")
    @Mapping(target = "updatedAt", source = "now")
    @Mapping(target = "mode", source = "mode", qualifiedByName = "resolveMode")
    @Mapping(target = "observerTimeframeId", source = "observerTimeframeId")
    BotOrchestratorRuleTemplateEntity toTemplateEntity(Long userId, String name, String description,
                                                       OrchestratorMode mode, Long observerTimeframeId,
                                                       Instant now);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "templateId", source = "templateId")
    @Mapping(target = "leftIndicatorId", source = "request.leftIndicatorId")
    @Mapping(target = "leftParams", source = "leftParams")
    @Mapping(target = "leftMetricKey", source = "request.leftMetricKey")
    @Mapping(target = "operator", source = "request.operator")
    @Mapping(target = "rightOperandType", source = "request.rightOperandType")
    @Mapping(target = "rightThreshold", source = "request", qualifiedByName = "resolveTemplateRightThreshold")
    @Mapping(target = "rightIndicatorId", source = "request", qualifiedByName = "resolveTemplateRightIndicatorId")
    @Mapping(target = "rightParams", source = "rightParams")
    @Mapping(target = "rightMetricKey", source = "request", qualifiedByName = "resolveTemplateRightMetricKey")
    @Mapping(target = "sortOrder", source = "sortOrder")
    @Mapping(target = "conditionGroup", source = "request", qualifiedByName = "resolveTemplateConditionGroup")
    @Mapping(target = "actionType", source = "request", qualifiedByName = "resolveTemplateActionType")
    BotOrchestratorTemplateConditionEntity toConditionEntity(long templateId,
                                                             BotOrchestratorConditionRequest request,
                                                             Map<String, Object> leftParams,
                                                             Map<String, Object> rightParams,
                                                             int sortOrder);

    @Mapping(target = "id", source = "entity.id")
    @Mapping(target = "leftIndicatorId", source = "entity.leftIndicatorId")
    @Mapping(target = "leftIndicatorCode", source = "leftIndicatorCode")
    @Mapping(target = "leftParams", source = "entity.leftParams")
    @Mapping(target = "leftMetricKey", source = "entity.leftMetricKey")
    @Mapping(target = "operator", source = "entity.operator")
    @Mapping(target = "rightOperandType", source = "entity.rightOperandType")
    @Mapping(target = "rightThreshold", source = "entity.rightThreshold")
    @Mapping(target = "rightIndicatorId", source = "entity.rightIndicatorId")
    @Mapping(target = "rightIndicatorCode", source = "rightIndicatorCode")
    @Mapping(target = "rightParams", source = "entity.rightParams")
    @Mapping(target = "rightMetricKey", source = "entity.rightMetricKey")
    @Mapping(target = "sortOrder", source = "entity.sortOrder")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    @Mapping(target = "actionType", source = "entity.actionType")
    BotOrchestratorConditionView toConditionView(BotOrchestratorTemplateConditionEntity entity,
                                                 IndicatorCode leftIndicatorCode,
                                                 IndicatorCode rightIndicatorCode);

    @Mapping(target = "id", source = "entity.id")
    @Mapping(target = "ownerId", source = "entity.userId")
    @Mapping(target = "name", source = "entity.name")
    @Mapping(target = "description", source = "entity.description")
    @Mapping(target = "mode", source = "entity.mode")
    @Mapping(target = "observerTimeframeId", source = "entity.observerTimeframeId")
    @Mapping(target = "observerTimeframeCode", source = "observerTimeframe.code")
    @Mapping(target = "publicTemplate", expression = "java(entity.getUserId() == null)")
    @Mapping(target = "editable", source = "editable")
    @Mapping(target = "conditions", source = "conditions")
    BotOrchestratorTemplateView toTemplateView(BotOrchestratorRuleTemplateEntity entity,
                                               TimeframeEntity observerTimeframe,
                                               boolean editable,
                                               List<BotOrchestratorConditionView> conditions);

    @Named("resolveTemplateRightThreshold")
    default BigDecimal resolveRightThreshold(BotOrchestratorConditionRequest request) {
        return request != null && request.rightOperandType() == OrchestratorRightOperandType.THRESHOLD
                ? request.rightThreshold()
                : null;
    }

    @Named("resolveTemplateRightIndicatorId")
    default Long resolveRightIndicatorId(BotOrchestratorConditionRequest request) {
        return request != null && request.rightOperandType() == OrchestratorRightOperandType.INDICATOR_METRIC
                ? request.rightIndicatorId()
                : null;
    }

    @Named("resolveTemplateRightMetricKey")
    default String resolveRightMetricKey(BotOrchestratorConditionRequest request) {
        return request != null && request.rightOperandType() == OrchestratorRightOperandType.INDICATOR_METRIC
                ? request.rightMetricKey()
                : null;
    }

    @Named("resolveTemplateConditionGroup")
    default int resolveConditionGroup(BotOrchestratorConditionRequest request) {
        return request == null || request.conditionGroup() == null ? 1 : request.conditionGroup();
    }

    @Named("resolveTemplateActionType")
    default OrchestratorActionType resolveActionType(BotOrchestratorConditionRequest request) {
        return request == null || request.actionType() == null
                ? OrchestratorActionType.ACTIVATE
                : request.actionType();
    }

    @Named("resolveMode")
    default OrchestratorMode resolveMode(OrchestratorMode mode) {
        return mode == null ? OrchestratorMode.PRIORITY_STICKY : mode;
    }
}
