package rv.trading.strategy.portal.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BotOrchestratorTemplateRequest(
        @NotBlank @Size(max = 100) String name,
        List<@Valid BotOrchestratorConditionRequest> conditions
) {
}
