package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.OrchestratorRightOperandType;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.portal.dto.view.AlgotradingView;
import rv.trading.strategy.portal.dto.request.BotOrchestratorConditionRequest;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorConditionEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorRuleEntity;
import rv.trading.strategy.portal.persistence.entity.BotOrchestratorTimeframeEntity;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BotOrchestratorMapperTest {
    private final BotOrchestratorMapper mapper = Mappers.getMapper(BotOrchestratorMapper.class);

    @Test
    void formatsBotLabelsAndFallsBackWhenReferencesAreMissing() {
        AlgotradingView bot = Instancio.of(AlgotradingView.class)
                .set(Select.field(AlgotradingView.class, "id"), 21L)
                .set(Select.field(AlgotradingView.class, "instrumentPairId"), 31L)
                .set(Select.field(AlgotradingView.class, "timeframeId"), 41L)
                .set(Select.field(AlgotradingView.class, "status"), AlgotradingStatus.STOPPED)
                .set(Select.field(AlgotradingView.class, "directionMode"), DirectionMode.BOTH)
                .set(Select.field(AlgotradingView.class, "sizingMode"), SizingMode.FIXED_VOLUME)
                .set(Select.field(AlgotradingView.class, "orderVolume"), BigDecimal.ONE)
                .create();

        Map<Long, String> labels = mapper.toBotLabels(
                List.of(bot), Map.of(31L, "BTCUSDT"), Map.of());

        assertThat(labels).containsEntry(21L, "Bot #21 (BTCUSDT, #41)");
        assertThat(mapper.toBotLabels(List.of(), null, null)).isEmpty();
    }

    @Test
    void toRuleEntityMapsFieldsAndTimestamps() {
        long algotradingId = Instancio.create(Long.class);
        boolean enabled = Instancio.create(Boolean.class);
        Instant now = Instant.now();

        BotOrchestratorRuleEntity entity = mapper.toRuleEntity(algotradingId, enabled, null, null, now);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getAlgotradingId()).isEqualTo(algotradingId);
        assertThat(entity.isEnabled()).isEqualTo(enabled);
        assertThat(entity.getCreatedAt()).isEqualTo(now);
        assertThat(entity.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    void toTimeframeEntityMapsRuleAndTimeframeIds() {
        long ruleId = Instancio.create(Long.class);
        long timeframeId = Instancio.create(Long.class);

        BotOrchestratorTimeframeEntity entity = mapper.toTimeframeEntity(ruleId, timeframeId);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getRuleId()).isEqualTo(ruleId);
        assertThat(entity.getTimeframeId()).isEqualTo(timeframeId);
    }

    @Test
    void toConditionEntityClearsIndicatorFieldsForThresholdAndDefaultsGroup() {
        long ruleId = Instancio.create(Long.class);
        Map<String, Object> leftParams = Map.of("period", 14);
        BotOrchestratorConditionRequest request = Instancio.of(BotOrchestratorConditionRequest.class)
                .set(Select.field(BotOrchestratorConditionRequest.class, "rightOperandType"),
                        OrchestratorRightOperandType.THRESHOLD)
                .set(Select.field(BotOrchestratorConditionRequest.class, "conditionGroup"), null)
                .create();

        BotOrchestratorConditionEntity entity = mapper.toConditionEntity(ruleId, request, leftParams, Map.of(), 2);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getRuleId()).isEqualTo(ruleId);
        assertThat(entity.getLeftIndicatorId()).isEqualTo(request.leftIndicatorId());
        assertThat(entity.getLeftParams()).isEqualTo(leftParams);
        assertThat(entity.getLeftMetricKey()).isEqualTo(request.leftMetricKey());
        assertThat(entity.getOperator()).isEqualTo(request.operator());
        assertThat(entity.getRightOperandType()).isEqualTo(OrchestratorRightOperandType.THRESHOLD);
        assertThat(entity.getRightThreshold()).isEqualByComparingTo(request.rightThreshold());
        assertThat(entity.getRightIndicatorId()).isNull();
        assertThat(entity.getRightMetricKey()).isNull();
        assertThat(entity.getRightParams()).isEmpty();
        assertThat(entity.getSortOrder()).isEqualTo(2);
        assertThat(entity.getConditionGroup()).isEqualTo(1);
    }

    @Test
    void toConditionEntityClearsThresholdForIndicatorMetricOperand() {
        long ruleId = Instancio.create(Long.class);
        Map<String, Object> leftParams = Map.of("fast", 12);
        Map<String, Object> rightParams = Map.of("slow", 26);
        BotOrchestratorConditionRequest request = Instancio.of(BotOrchestratorConditionRequest.class)
                .set(Select.field(BotOrchestratorConditionRequest.class, "rightOperandType"),
                        OrchestratorRightOperandType.INDICATOR_METRIC)
                .set(Select.field(BotOrchestratorConditionRequest.class, "conditionGroup"), 3)
                .create();

        BotOrchestratorConditionEntity entity = mapper.toConditionEntity(
                ruleId, request, leftParams, rightParams, 0);

        assertThat(entity.getRightThreshold()).isNull();
        assertThat(entity.getRightIndicatorId()).isEqualTo(request.rightIndicatorId());
        assertThat(entity.getRightMetricKey()).isEqualTo(request.rightMetricKey());
        assertThat(entity.getRightParams()).isEqualTo(rightParams);
        assertThat(entity.getSortOrder()).isZero();
        assertThat(entity.getConditionGroup()).isEqualTo(3);
    }
}
