package rv.trading.strategy.portal.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.OrchestratorMode;

import java.util.List;

public record BotOrchestratorTemplateRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 1000) String description,
        Boolean publicTemplate,
        OrchestratorMode mode,
        Long observerTimeframeId,
        List<@Valid BotOrchestratorConditionRequest> conditions
) {
}
