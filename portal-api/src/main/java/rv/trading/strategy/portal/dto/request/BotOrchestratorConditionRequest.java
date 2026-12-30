package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;

import java.math.BigDecimal;
import java.util.Map;

public record BotOrchestratorConditionRequest(
        @NotNull Long leftIndicatorId,
        Map<String, String> leftParams,
        @NotBlank String leftMetricKey,
        @NotNull ComparisonOperator operator,
        @NotNull OrchestratorRightOperandType rightOperandType,
        BigDecimal rightThreshold,
        Long rightIndicatorId,
        Map<String, String> rightParams,
        String rightMetricKey,
        @Min(1) Integer conditionGroup,
        OrchestratorActionType actionType
) {
}
