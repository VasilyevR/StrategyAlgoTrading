package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.Positive;

import java.util.List;

public record BotOrchestratorAttachTemplateRequest(
        @Positive long templateId,
        @Positive long algotradingId,
        Boolean enabled,
        List<Long> timeframeIds
) {
}
