package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.portal.dto.request.StrategyRequest;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;

import java.util.List;
import java.util.Map;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class StrategyMapperTest {
    private final StrategyMapper mapper = Mappers.getMapper(StrategyMapper.class);

    @Test
    void mapsStrategyEntityToAndFromRequestAndView() {
        StrategyRequest request = Instancio.create(StrategyRequest.class);

        StrategyEntity entity = mapper.toEntity(request);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getUserId()).isNull();
        assertThat(entity.getName()).isEqualTo(request.name());
        assertThat(entity.getDescription()).isEqualTo(request.description());
        assertThat(entity.getExitMode()).isEqualTo(request.exitMode());

        StrategyView view = mapper.toView(entity, true, false, List.of());
        assertThat(view.name()).isEqualTo(entity.getName());
        assertThat(view.description()).isEqualTo(entity.getDescription());
        assertThat(view.exitMode()).isEqualTo(entity.getExitMode());
        assertThat(view.editable()).isTrue();
        assertThat(view.copyAllowed()).isFalse();
    }

    @Test
    void updatesStrategyEntityAndMapsIndicatorEntitiesAndConfigs() {
        StrategyEntity entity = Instancio.create(StrategyEntity.class);
        Long originalId = entity.getId();
        StrategyRequest request = Instancio.create(StrategyRequest.class);

        mapper.updateEntity(request, entity);

        assertThat(entity.getId()).isEqualTo(originalId);
        assertThat(entity.getName()).isEqualTo(request.name());
        assertThat(entity.getExitMode()).isEqualTo(request.exitMode());

        StrategyRequest.IndicatorRequest definition = mapper.toIndicatorDefinition(
                5L, "fast", IndicatorRole.TRIGGER, 1, Map.of("period", 9));
        StrategyRequest assembled = mapper.toStrategyRequest(
                "Momentum", "Desc", ExitMode.TRAILING_STOP, List.of(definition));
        assertThat(assembled.indicators()).containsExactly(definition);

        StrategyIndicatorEntity indicatorEntity = mapper.toIndicatorEntity(42L, definition);
        assertThat(indicatorEntity.getId()).isNull();
        assertThat(indicatorEntity.getStrategyId()).isEqualTo(42L);
        assertThat(indicatorEntity.getAlias()).isEqualTo("fast");

        StrategyIndicatorEntity copied = mapper.copyIndicatorEntity(99L, indicatorEntity);
        assertThat(copied.getId()).isNull();
        assertThat(copied.getStrategyId()).isEqualTo(99L);
        assertThat(copied.getParams()).containsEntry("period", 9);

        IndicatorEntity indicator = Instancio.create(IndicatorEntity.class);
        StrategyView.IndicatorView indicatorView = mapper.toIndicatorView(indicatorEntity, indicator);
        assertThat(indicatorView.indicatorCode()).isEqualTo(indicator.getCode().name());

        StrategyIndicatorConfig config = mapper.toIndicatorConfig(indicatorEntity, indicator);
        assertThat(config.indicatorCode()).isEqualTo(indicator.getCode());
    }

    @Test
    void mapsStrategyLabelsByIdSkippingNullBlankAndDuplicates() {
        assertThat(mapper.toLabelsById(null)).isEmpty();
        assertThat(mapper.toLabelsById(List.of())).isEmpty();

        StrategyView first = Instancio.of(StrategyView.class)
                .set(Select.field(StrategyView.class, "id"), 1L)
                .set(Select.field(StrategyView.class, "name"), "Dual SMA Crossover")
                .create();
        StrategyView duplicate = Instancio.of(StrategyView.class)
                .set(Select.field(StrategyView.class, "id"), 1L)
                .set(Select.field(StrategyView.class, "name"), "Duplicate Name")
                .create();
        StrategyView blank = Instancio.of(StrategyView.class)
                .set(Select.field(StrategyView.class, "id"), 2L)
                .set(Select.field(StrategyView.class, "name"), "   ")
                .create();
        StrategyView nullName = Instancio.of(StrategyView.class)
                .set(Select.field(StrategyView.class, "id"), 3L)
                .set(Select.field(StrategyView.class, "name"), null)
                .create();
        StrategyView second = Instancio.of(StrategyView.class)
                .set(Select.field(StrategyView.class, "id"), 4L)
                .set(Select.field(StrategyView.class, "name"), "Momentum")
                .create();

        Map<Long, String> labels = mapper.toLabelsById(Arrays.asList(null, first, duplicate, blank, nullName, second));

        assertThat(labels)
                .containsEntry(1L, "Dual SMA Crossover")
                .containsEntry(4L, "Momentum")
                .hasSize(2);
    }
}
