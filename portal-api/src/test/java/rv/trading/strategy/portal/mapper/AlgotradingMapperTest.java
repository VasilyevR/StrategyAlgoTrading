package rv.trading.strategy.portal.mapper;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.MarketSubscription;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.dto.request.AlgotradingParametersRequest;
import rv.trading.strategy.portal.dto.request.AlgotradingRequest;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AlgotradingMapperTest {
    private final AlgotradingMapper mapper = Mappers.getMapper(AlgotradingMapper.class);

    @Test
    void toEntityDefaultsNullLeverageToOneAndIgnoresLifecycleFields() {
        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "leverage"), null)
                .set(Select.field(AlgotradingRequest.class, "maxMarginSharePct"), null)
                .create();

        AlgotradingEntity entity = mapper.toEntity(request);

        assertThat(entity.getId()).isNull();
        assertThat(entity.getStatus()).isNull();
        assertThat(entity.getBrokerClientId()).isEqualTo(request.brokerClientId());
        assertThat(entity.getStrategyId()).isEqualTo(request.strategyId());
        assertThat(entity.getInstrumentPairId()).isEqualTo(request.instrumentPairId());
        assertThat(entity.getTimeframeId()).isEqualTo(request.timeframeId());
        assertThat(entity.getDirectionMode()).isEqualTo(request.directionMode());
        assertThat(entity.getSizingMode()).isEqualTo(request.sizingMode());
        assertThat(entity.getOrderVolume()).isEqualByComparingTo(request.orderVolume());
        assertThat(entity.getLeverage()).isEqualTo(1);
        assertThat(entity.getMaxMarginSharePct()).isEqualByComparingTo("100.00");
    }

    @Test
    void updateEntityDefaultsNullLeverageToOneAndPreservesLifecycleFields() {
        AlgotradingEntity entity = Instancio.create(AlgotradingEntity.class);
        Long originalId = entity.getId();
        AlgotradingRequest request = Instancio.of(AlgotradingRequest.class)
                .set(Select.field(AlgotradingRequest.class, "leverage"), null)
                .create();

        mapper.updateEntity(request, entity);

        assertThat(entity.getId()).isEqualTo(originalId);
        assertThat(entity.getBrokerClientId()).isEqualTo(request.brokerClientId());
        assertThat(entity.getLeverage()).isEqualTo(1);
    }

    @Test
    void updateParametersDefaultsNullLeverageToOne() {
        AlgotradingEntity entity = Instancio.of(AlgotradingEntity.class)
                .set(Select.field(AlgotradingEntity.class, "leverage"), 5)
                .set(Select.field(AlgotradingEntity.class, "timeframeId"), 3L)
                .create();
        BigDecimal originalMaxMarginSharePct = entity.getMaxMarginSharePct();
        AlgotradingParametersRequest request = Instancio.of(AlgotradingParametersRequest.class)
                .set(Select.field(AlgotradingParametersRequest.class, "leverage"), null)
                .set(Select.field(AlgotradingParametersRequest.class, "timeframeId"), null)
                .set(Select.field(AlgotradingParametersRequest.class, "maxMarginSharePct"), null)
                .create();

        mapper.updateParameters(request, entity);

        assertThat(entity.getLeverage()).isEqualTo(1);
        assertThat(entity.getTimeframeId()).isEqualTo(3L);
        assertThat(entity.getOrderVolume()).isEqualByComparingTo(request.orderVolume());
        assertThat(entity.getMaxMarginSharePct()).isEqualByComparingTo(originalMaxMarginSharePct);
    }

    @Test
    void updateParametersUpdatesTimeframeIdWhenProvided() {
        AlgotradingEntity entity = Instancio.of(AlgotradingEntity.class)
                .set(Select.field(AlgotradingEntity.class, "timeframeId"), 3L)
                .create();
        AlgotradingParametersRequest request = Instancio.of(AlgotradingParametersRequest.class)
                .set(Select.field(AlgotradingParametersRequest.class, "timeframeId"), 9L)
                .create();

        mapper.updateParameters(request, entity);

        assertThat(entity.getTimeframeId()).isEqualTo(9L);
    }

    @Test
    void mapsInstrumentPairOrderLimitsIntoRuntimeConfig() {
        BigDecimal minOrderQty = new BigDecimal("0.03");
        BigDecimal maxOrderQty = new BigDecimal("30.00");
        BigDecimal minNotionalValue = new BigDecimal("15.00");
        BigDecimal maxMarginUtilizationPct = new BigDecimal("75.00");
        BigDecimal maxMarginSharePct = new BigDecimal("40.00");
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "minOrderQty"), minOrderQty)
                .set(Select.field(InstrumentPairEntity.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(InstrumentPairEntity.class, "minNotionalValue"), minNotionalValue)
                .create();
        AlgotradingEntity bot = Instancio.of(AlgotradingEntity.class)
                .set(Select.field(AlgotradingEntity.class, "maxMarginSharePct"), maxMarginSharePct)
                .create();
        BrokerClientEntity brokerClient = Instancio.of(BrokerClientEntity.class)
                .set(Select.field(BrokerClientEntity.class, "maxMarginUtilizationPct"), maxMarginUtilizationPct)
                .create();

        AlgotradingRuntimeConfig config = mapper.toRuntimeConfig(
                bot, pair,
                Instancio.create(TimeframeEntity.class), Instancio.create(StrategyEntity.class),
                List.of(), null, brokerClient);

        assertThat(config.minOrderQty()).isEqualByComparingTo(minOrderQty);
        assertThat(config.maxOrderQty()).isEqualByComparingTo(maxOrderQty);
        assertThat(config.minNotionalValue()).isEqualByComparingTo(minNotionalValue);
        assertThat(config.maxMarginUtilizationPct()).isEqualByComparingTo(maxMarginUtilizationPct);
        assertThat(config.maxMarginSharePct()).isEqualByComparingTo(maxMarginSharePct);
    }

    @Test
    void mapsMarketSubscriptionFromPairBrokerAndTimeframes() {
        InstrumentPairEntity pair = Instancio.of(InstrumentPairEntity.class)
                .set(Select.field(InstrumentPairEntity.class, "marketType"), InstrumentMarketType.LINEAR_PERPETUAL)
                .create();
        BrokerEntity broker = Instancio.create(BrokerEntity.class);
        List<TimeframeCode> timeframes = List.of(TimeframeCode.M1, TimeframeCode.H1);

        MarketSubscription subscription = mapper.toMarketSubscription(pair, broker, timeframes);

        assertThat(subscription.instrumentPairId()).isEqualTo(pair.getId());
        assertThat(subscription.brokerCode()).isEqualTo(broker.getCode());
        assertThat(subscription.symbol()).isEqualTo(pair.getSymbol());
        assertThat(subscription.marketCategory()).isEqualTo(pair.getMarketType().marketCategory());
        assertThat(subscription.timeframes()).isEqualTo(timeframes);
    }
}
