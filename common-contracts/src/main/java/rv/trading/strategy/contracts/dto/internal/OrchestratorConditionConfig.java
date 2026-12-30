package rv.trading.strategy.contracts.dto.internal;

import rv.trading.strategy.contracts.enums.ComparisonOperator;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.OrchestratorActionType;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.Map;

public record OrchestratorConditionConfig(
        @NotNull IndicatorCode leftIndicatorCode,
        @NotNull Map<String, Object> leftParams,
        @NotBlank String leftMetricKey,
        @NotNull ComparisonOperator operator,
        @NotNull OrchestratorRightOperandType rightOperandType,
        BigDecimal rightThreshold,
        IndicatorCode rightIndicatorCode,
        Map<String, Object> rightParams,
        String rightMetricKey,
        @Min(1) int conditionGroup,
        @NotNull OrchestratorActionType actionType
) {
}
