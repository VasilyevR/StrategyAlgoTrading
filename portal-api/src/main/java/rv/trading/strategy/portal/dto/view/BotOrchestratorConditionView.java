package rv.trading.strategy.portal.dto.view;

import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.Map;

public record BotOrchestratorConditionView(
        Long id,
        Long leftIndicatorId,
        IndicatorCode leftIndicatorCode,
        Map<String, Object> leftParams,
        String leftMetricKey,
        ComparisonOperator operator,
        OrchestratorRightOperandType rightOperandType,
        BigDecimal rightThreshold,
        Long rightIndicatorId,
        IndicatorCode rightIndicatorCode,
        Map<String, Object> rightParams,
        String rightMetricKey,
        int sortOrder,
        int conditionGroup,
        OrchestratorActionType actionType
) {
    public static final Comparator<BotOrchestratorConditionView> DISPLAY_ORDER = Comparator
            .comparing(BotOrchestratorConditionView::actionType, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparingInt(BotOrchestratorConditionView::conditionGroup)
            .thenComparingInt(BotOrchestratorConditionView::sortOrder);
}
