package rv.trading.strategy.portal.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;
import rv.trading.strategy.contracts.dto.internal.OrchestratorConditionConfig;
import rv.trading.strategy.contracts.dto.internal.OrchestratorRuntimeConfig;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorConditionView;
import rv.trading.strategy.portal.dto.view.BotOrchestratorRuleView;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorConditionEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTimeframeEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface BotOrchestratorMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "algotradingId", source = "algotradingId")
    @Mapping(target = "enabled", source = "enabled")
    @Mapping(target = "mode", source = "mode", qualifiedByName = "resolveMode")
    @Mapping(target = "observerTimeframeId", source = "observerTimeframeId")
    @Mapping(target = "createdAt", source = "now")
    @Mapping(target = "updatedAt", source = "now")
    BotOrchestratorRuleEntity toRuleEntity(long algotradingId, boolean enabled, OrchestratorMode mode,
                                           Long observerTimeframeId, Instant now);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "ruleId", source = "ruleId")
    @Mapping(target = "timeframeId", source = "timeframeId")
    BotOrchestratorTimeframeEntity toTimeframeEntity(long ruleId, long timeframeId);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "ruleId", source = "ruleId")
    @Mapping(target = "leftIndicatorId", source = "request.leftIndicatorId")
    @Mapping(target = "leftParams", source = "leftParams")
    @Mapping(target = "leftMetricKey", source = "request.leftMetricKey")
    @Mapping(target = "operator", source = "request.operator")
    @Mapping(target = "rightOperandType", source = "request.rightOperandType")
    @Mapping(target = "rightThreshold", source = "request", qualifiedByName = "resolveRightThreshold")
    @Mapping(target = "rightIndicatorId", source = "request", qualifiedByName = "resolveRightIndicatorId")
    @Mapping(target = "rightParams", source = "rightParams")
    @Mapping(target = "rightMetricKey", source = "request", qualifiedByName = "resolveRightMetricKey")
    @Mapping(target = "sortOrder", source = "sortOrder")
    @Mapping(target = "conditionGroup", source = "request", qualifiedByName = "resolveConditionGroup")
    @Mapping(target = "actionType", source = "request", qualifiedByName = "resolveActionType")
    BotOrchestratorConditionEntity toConditionEntity(long ruleId,
                                                     BotOrchestratorConditionRequest request,
                                                     Map<String, Object> leftParams,
                                                     Map<String, Object> rightParams,
                                                     int sortOrder);

    @Mapping(target = "leftIndicatorCode", source = "leftIndicator.code")
    @Mapping(target = "leftParams", source = "entity.leftParams")
    @Mapping(target = "leftMetricKey", source = "entity.leftMetricKey")
    @Mapping(target = "operator", source = "entity.operator")
    @Mapping(target = "rightOperandType", source = "entity.rightOperandType")
    @Mapping(target = "rightThreshold", source = "entity.rightThreshold")
    @Mapping(target = "rightIndicatorCode", source = "rightIndicator.code")
    @Mapping(target = "rightParams", source = "entity.rightParams")
    @Mapping(target = "rightMetricKey", source = "entity.rightMetricKey")
    @Mapping(target = "conditionGroup", source = "entity.conditionGroup")
    @Mapping(target = "actionType", source = "entity.actionType")
    OrchestratorConditionConfig toConditionConfig(BotOrchestratorConditionEntity entity,
                                                  IndicatorEntity leftIndicator,
                                                  IndicatorEntity rightIndicator);

    @Mapping(target = "enabled", source = "rule.enabled")
    @Mapping(target = "mode", source = "rule.mode")
    @Mapping(target = "observerTimeframe", source = "observerTimeframe")
    @Mapping(target = "timeframes", source = "timeframes")
    @Mapping(target = "conditions", source = "conditions")
    OrchestratorRuntimeConfig toRuntimeConfig(BotOrchestratorRuleEntity rule,
                                              TimeframeCode observerTimeframe,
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
    @Mapping(target = "actionType", source = "entity.actionType")
    BotOrchestratorConditionView toConditionView(BotOrchestratorConditionEntity entity,
                                                 IndicatorCode leftIndicatorCode,
                                                 IndicatorCode rightIndicatorCode);

    @Mapping(target = "id", source = "rule.id")
    @Mapping(target = "algotradingId", source = "bot.id")
    @Mapping(target = "symbol", source = "pair.symbol")
    @Mapping(target = "activeTimeframeCode", source = "activeTimeframe.code")
    @Mapping(target = "enabled", source = "rule.enabled")
    @Mapping(target = "mode", source = "rule.mode")
    @Mapping(target = "observerTimeframeId", source = "rule.observerTimeframeId")
    @Mapping(target = "observerTimeframeCode", source = "observerTimeframe.code")
    @Mapping(target = "timeframes", source = "timeframes")
    @Mapping(target = "timeframeIds", source = "timeframeIds")
    @Mapping(target = "conditions", source = "conditions")
    @Mapping(target = "createdAt", source = "rule.createdAt")
    @Mapping(target = "updatedAt", source = "rule.updatedAt")
    BotOrchestratorRuleView toRuleView(BotOrchestratorRuleEntity rule,
                                       AlgotradingEntity bot,
                                       InstrumentPairEntity pair,
                                       TimeframeEntity activeTimeframe,
                                       TimeframeEntity observerTimeframe,
                                       List<TimeframeCode> timeframes,
                                       List<Long> timeframeIds,
                                       List<BotOrchestratorConditionView> conditions);

    default Map<Long, String> toBotLabels(Collection<AlgotradingView> bots,
                                          Map<Long, String> pairLabels,
                                          Map<Long, String> timeframeLabels) {
        Map<Long, String> labels = new LinkedHashMap<>();
        if (bots == null) {
            return labels;
        }
        for (AlgotradingView bot : bots) {
            if (bot == null) {
                continue;
            }
            String pair = pairLabels == null ? null : pairLabels.get(bot.instrumentPairId());
            String timeframe = timeframeLabels == null ? null : timeframeLabels.get(bot.timeframeId());
            labels.putIfAbsent(bot.id(), "Bot #" + bot.id() + " ("
                    + labelOrFallback(pair, bot.instrumentPairId()) + ", "
                    + labelOrFallback(timeframe, bot.timeframeId()) + ")");
        }
        return labels;
    }

    @Named("resolveRightThreshold")
    default BigDecimal resolveRightThreshold(BotOrchestratorConditionRequest request) {
        return request != null && request.rightOperandType() == OrchestratorRightOperandType.THRESHOLD
                ? request.rightThreshold()
                : null;
    }

    @Named("resolveRightIndicatorId")
    default Long resolveRightIndicatorId(BotOrchestratorConditionRequest request) {
        return request != null && request.rightOperandType() == OrchestratorRightOperandType.INDICATOR_METRIC
                ? request.rightIndicatorId()
                : null;
    }

    @Named("resolveRightMetricKey")
    default String resolveRightMetricKey(BotOrchestratorConditionRequest request) {
        return request != null && request.rightOperandType() == OrchestratorRightOperandType.INDICATOR_METRIC
                ? request.rightMetricKey()
                : null;
    }

    @Named("resolveConditionGroup")
    default int resolveConditionGroup(BotOrchestratorConditionRequest request) {
        return request == null || request.conditionGroup() == null ? 1 : request.conditionGroup();
    }

    @Named("resolveActionType")
    default OrchestratorActionType resolveActionType(BotOrchestratorConditionRequest request) {
        return request == null || request.actionType() == null
                ? OrchestratorActionType.ACTIVATE
                : request.actionType();
    }

    @Named("resolveMode")
    default OrchestratorMode resolveMode(OrchestratorMode mode) {
        return mode == null ? OrchestratorMode.PRIORITY_STICKY : mode;
    }

    private static String labelOrFallback(String label, long id) {
        return label == null || label.isBlank() ? "#" + id : label;
    }
}
