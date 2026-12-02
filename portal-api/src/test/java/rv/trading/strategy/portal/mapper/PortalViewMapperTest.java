package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PortalViewMapperTest {
    private final PortalViewMapper mapper = Mappers.getMapper(PortalViewMapper.class);

    @Test
    void parsesAllowedValuesFromCommaSeparatedRequest() {
        IndicatorParameterRequest request = Instancio.of(IndicatorParameterRequest.class)
                .set(Select.field(IndicatorParameterRequest.class, "allowedValues"), " CROSS, , THRESHOLD, ")
                .create();

        IndicatorParameterEntity entity = mapper.toIndicatorParameterEntity(request);

        assertThat(entity.getAllowedValues()).containsExactly("CROSS", "THRESHOLD");
    }

    @Test
    void mapsInstrumentPairOrderLimitsToAndFromRequestAndView() {
        BigDecimal minOrderQty = new BigDecimal("0.01");
        BigDecimal maxOrderQty = new BigDecimal("10.00");
        BigDecimal minNotionalValue = new BigDecimal("5.00");
        InstrumentPairRequest request = Instancio.of(InstrumentPairRequest.class)
                .set(Select.field(InstrumentPairRequest.class, "minOrderQty"), minOrderQty)
                .set(Select.field(InstrumentPairRequest.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(InstrumentPairRequest.class, "minNotionalValue"), minNotionalValue)
                .create();

        InstrumentPairEntity entity = mapper.toInstrumentPairEntity(request);
        InstrumentPairView view = mapper.toInstrumentPairView(entity);

        assertThat(entity.getMinOrderQty()).isEqualByComparingTo(minOrderQty);
        assertThat(entity.getMaxOrderQty()).isEqualByComparingTo(maxOrderQty);
        assertThat(entity.getMinNotionalValue()).isEqualByComparingTo(minNotionalValue);
        assertThat(view.minOrderQty()).isEqualByComparingTo(minOrderQty);
        assertThat(view.maxOrderQty()).isEqualByComparingTo(maxOrderQty);
        assertThat(view.minNotionalValue()).isEqualByComparingTo(minNotionalValue);
    }

    @Test
    void updatesInstrumentPairOrderLimitsFromRequest() {
        BigDecimal minOrderQty = new BigDecimal("0.02");
        BigDecimal maxOrderQty = new BigDecimal("20.00");
        BigDecimal minNotionalValue = new BigDecimal("10.00");
        InstrumentPairRequest request = Instancio.of(InstrumentPairRequest.class)
                .set(Select.field(InstrumentPairRequest.class, "minOrderQty"), minOrderQty)
                .set(Select.field(InstrumentPairRequest.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(InstrumentPairRequest.class, "minNotionalValue"), minNotionalValue)
                .create();
        InstrumentPairEntity entity = Instancio.create(InstrumentPairEntity.class);

        mapper.updateInstrumentPair(request, entity);

        assertThat(entity.getMinOrderQty()).isEqualByComparingTo(minOrderQty);
        assertThat(entity.getMaxOrderQty()).isEqualByComparingTo(maxOrderQty);
        assertThat(entity.getMinNotionalValue()).isEqualByComparingTo(minNotionalValue);
    }

    @Test
    void mapsInstrumentPairOrderLimitsIntoRuntimeConfig() {
        BigDecimal minOrderQty = new BigDecimal("0.03");
        BigDecimal maxOrderQty = new BigDecimal("30.00");
        BigDecimal minNotionalValue = new BigDecimal("15.00");
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "minOrderQty"), minOrderQty)
                .set(Select.field(InstrumentPairEntity.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(InstrumentPairEntity.class, "minNotionalValue"), minNotionalValue)
                .create();

        AlgotradingRuntimeConfig config = mapper.toRuntimeConfig(
                Instancio.create(AlgotradingEntity.class), pair,
                Instancio.create(TimeframeEntity.class), Instancio.create(StrategyEntity.class), List.of());

        assertThat(config.minOrderQty()).isEqualByComparingTo(minOrderQty);
        assertThat(config.maxOrderQty()).isEqualByComparingTo(maxOrderQty);
        assertThat(config.minNotionalValue()).isEqualByComparingTo(minNotionalValue);
    }
}
