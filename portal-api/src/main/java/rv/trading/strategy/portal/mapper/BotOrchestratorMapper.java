package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.view.BotOrchestratorConditionView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorRuleView;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorConditionEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BotOrchestratorMapper {

    @Mapping(target = "leftIndicatorCode", source = "leftIndicator.code")
    @Mapping(target = "leftParams", source = "entity.leftParams")
    @Mapping(target = "leftMetricKey", source = "entity.leftMetricKey")
    @Mapping(target = "operator", source = "entity.operator")
    @Mapping(target = "rightOperandType", source = "entity.rightOperandType")
    @Mapping(target = "rightThreshold", source = "entity.rightThreshold")
    @Mapping(target = "rightIndicatorCode", expression = "java(rightIndicator != null ? rightIndicator.getCode() : null)")
    @Mapping(target = "rightParams", source = "entity.rightParams")
    @Mapping(target = "rightMetricKey", source = "entity.rightMetricKey")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    OrchestratorConditionConfig toConditionConfig(BotOrchestratorConditionEntity entity,
                                                  IndicatorEntity leftIndicator,
                                                  IndicatorEntity rightIndicator);

    @Mapping(target = "enabled", source = "rule.enabled")
    @Mapping(target = "timeframes", source = "timeframes")
    @Mapping(target = "conditions", source = "conditions")
    OrchestratorRuntimeConfig toRuntimeConfig(BotOrchestratorRuleEntity rule,
                                              List<TimeframeCode> timeframes,
                                              List<OrchestratorConditionConfig> conditions);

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
    BotOrchestratorConditionView toConditionView(BotOrchestratorConditionEntity entity,
                                                 IndicatorCode leftIndicatorCode,
                                                 IndicatorCode rightIndicatorCode);

    @Mapping(target = "id", source = "rule.id")
    @Mapping(target = "algotradingId", source = "bot.id")
    @Mapping(target = "symbol", source = "pair.symbol")
    @Mapping(target = "activeTimeframeCode", source = "activeTimeframe.code")
    @Mapping(target = "enabled", source = "rule.enabled")
    @Mapping(target = "timeframes", source = "timeframes")
    @Mapping(target = "timeframeIds", source = "timeframeIds")
    @Mapping(target = "conditions", source = "conditions")
    @Mapping(target = "createdAt", source = "rule.createdAt")
    @Mapping(target = "updatedAt", source = "rule.updatedAt")
    BotOrchestratorRuleView toRuleView(BotOrchestratorRuleEntity rule,
                                       AlgotradingEntity bot,
                                       InstrumentPairEntity pair,
                                       TimeframeEntity activeTimeframe,
                                       List<TimeframeCode> timeframes,
                                       List<Long> timeframeIds,
                                       List<BotOrchestratorConditionView> conditions);
}
