package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class InstrumentPairMapperTest {
    private final InstrumentPairMapper mapper = Mappers.getMapper(InstrumentPairMapper.class);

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

        InstrumentPairEntity entity = mapper.toEntity(request);
        InstrumentPairView view = mapper.toView(entity);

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
        Long originalId = entity.getId();

        mapper.updateEntity(request, entity);

        assertThat(entity.getId()).isEqualTo(originalId);
        assertThat(entity.getMinOrderQty()).isEqualByComparingTo(minOrderQty);
        assertThat(entity.getMaxOrderQty()).isEqualByComparingTo(maxOrderQty);
        assertThat(entity.getMinNotionalValue()).isEqualByComparingTo(minNotionalValue);
    }

    @Test
    void updatesFromSpecIgnoringNullOptionalFieldsAndProtectedFields() {
        InstrumentPairEntity entity = Instancio.create(InstrumentPairEntity.class);
        Long originalId = entity.getId();
        String originalSymbol = entity.getSymbol();
        BigDecimal originalMinOrderQty = entity.getMinOrderQty();
        Integer originalMaxLeverage = entity.getMaxLeverage();
        InstrumentSpecView spec = Instancio.of(InstrumentSpecView.class)
                .set(Select.field(InstrumentSpecView.class, "tickSize"), new BigDecimal("0.0005"))
                .set(Select.field(InstrumentSpecView.class, "stepSize"), new BigDecimal("0.01"))
                .set(Select.field(InstrumentSpecView.class, "minOrderQty"), null)
                .set(Select.field(InstrumentSpecView.class, "maxLeverage"), null)
                .create();

        mapper.updateFromSpec(spec, entity);

        assertThat(entity.getId()).isEqualTo(originalId);
        assertThat(entity.getSymbol()).isEqualTo(originalSymbol);
        assertThat(entity.getTickSize()).isEqualByComparingTo(spec.tickSize());
        assertThat(entity.getStepSize()).isEqualByComparingTo(spec.stepSize());
        assertThat(entity.getMinOrderQty()).isEqualByComparingTo(originalMinOrderQty);
        assertThat(entity.getMaxLeverage()).isEqualTo(originalMaxLeverage);
        assertThat(entity.getMaxOrderQty()).isEqualByComparingTo(spec.maxOrderQty());
        assertThat(entity.getMinNotionalValue()).isEqualByComparingTo(spec.minNotionalValue());
    }
}
