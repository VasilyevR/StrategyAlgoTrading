package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstrumentPairServiceTest {

    private static final long BROKER_ID = 17L;

    private static final long PAIR_ID = 29L;

    private static final String SYMBOL = "BTCUSDT";

    @Mock
    private InstrumentPairRepository instrumentPairRepository;

    @Mock
    private BrokerRepository brokerRepository;

    @Mock
    private InstrumentMetadataService metadataService;

    @Mock
    private PortalViewMapper mapper;

    private InstrumentPairService service;

    @BeforeEach
    void setUp() {
        service = new InstrumentPairService(instrumentPairRepository, brokerRepository, metadataService, mapper);
        when(instrumentPairRepository.save(any(InstrumentPairEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toInstrumentPairView(any(InstrumentPairEntity.class)))
                .thenReturn(Instancio.create(InstrumentPairView.class));
    }

    @Test
    void createFillsAllMissingMetadataFieldsFromExchange() {
        InstrumentPairRequest request = request(null, null);
        InstrumentSpecView spec = instrumentSpec(InstrumentMarketType.LINEAR_PERPETUAL,
                new BigDecimal("0.01"), new BigDecimal("0.001"),
                new BigDecimal("0.001"), new BigDecimal("100"), new BigDecimal("5"), 50);
        stubEntityMapping();
        when(brokerRepository.findById(BROKER_ID)).thenReturn(Optional.of(broker()));
        when(metadataService.find(BrokerCode.BYBIT, SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL))
                .thenReturn(Optional.of(spec));

        service.create(request);

        ArgumentCaptor<InstrumentPairEntity> savedPair = ArgumentCaptor.forClass(InstrumentPairEntity.class);
        verify(instrumentPairRepository).save(savedPair.capture());
        assertThat(savedPair.getValue().getTickSize()).isEqualByComparingTo(spec.tickSize());
        assertThat(savedPair.getValue().getStepSize()).isEqualByComparingTo(spec.stepSize());
        assertThat(savedPair.getValue().getMinOrderQty()).isEqualByComparingTo(spec.minOrderQty());
        assertThat(savedPair.getValue().getMaxOrderQty()).isEqualByComparingTo(spec.maxOrderQty());
        assertThat(savedPair.getValue().getMinNotionalValue()).isEqualByComparingTo(spec.minNotionalValue());
        assertThat(savedPair.getValue().getMaxLeverage()).isEqualTo(50);
        verify(metadataService).find(BrokerCode.BYBIT, SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL);
    }

    @Test
    void createUsesExplicitTickAndStepSizesWithoutCallingExchange() {
        InstrumentPairRequest request = request(new BigDecimal("0.5"), new BigDecimal("0.05"),
                new BigDecimal("1"), new BigDecimal("20"), new BigDecimal("2"), 25);
        stubEntityMapping();

        service.create(request);

        ArgumentCaptor<InstrumentPairEntity> savedPair = ArgumentCaptor.forClass(InstrumentPairEntity.class);
        verify(instrumentPairRepository).save(savedPair.capture());
        assertThat(savedPair.getValue().getTickSize()).isEqualByComparingTo(request.tickSize());
        assertThat(savedPair.getValue().getStepSize()).isEqualByComparingTo(request.stepSize());
        verify(metadataService, never()).find(any(), any(), any());
        verify(brokerRepository, never()).findById(BROKER_ID);
    }

    @Test
    void createKeepsExplicitRequiredSizesWhenMetadataLookupFails() {
        InstrumentPairRequest request = request(new BigDecimal("0.5"), new BigDecimal("0.05"));
        stubEntityMapping();
        when(brokerRepository.findById(BROKER_ID)).thenReturn(Optional.of(broker()));
        when(metadataService.find(BrokerCode.BYBIT, SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL))
                .thenReturn(Optional.empty());

        service.create(request);

        ArgumentCaptor<InstrumentPairEntity> savedPair = ArgumentCaptor.forClass(InstrumentPairEntity.class);
        verify(instrumentPairRepository).save(savedPair.capture());
        assertThat(savedPair.getValue().getTickSize()).isEqualByComparingTo(request.tickSize());
        assertThat(savedPair.getValue().getStepSize()).isEqualByComparingTo(request.stepSize());
        assertThat(savedPair.getValue().getMinOrderQty()).isNull();
        assertThat(savedPair.getValue().getMaxOrderQty()).isNull();
        assertThat(savedPair.getValue().getMinNotionalValue()).isNull();
    }

    @Test
    void updateFillsOnlyTheMissingSizeFromExchangeMetadata() {
        InstrumentPairRequest request = request(new BigDecimal("0.5"), null);
        InstrumentPairEntity existing = Instancio.create(InstrumentPairEntity.class);
        existing.setId(PAIR_ID);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(existing));
        when(brokerRepository.findById(BROKER_ID)).thenReturn(Optional.of(broker()));
        InstrumentSpecView spec = instrumentSpec(InstrumentMarketType.LINEAR_PERPETUAL,
                new BigDecimal("0.01"), new BigDecimal("0.001"),
                new BigDecimal("0.01"), new BigDecimal("100"), new BigDecimal("5"), 50);
        when(metadataService.find(BrokerCode.BYBIT, SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL))
                .thenReturn(Optional.of(spec));

        service.update(PAIR_ID, request);

        ArgumentCaptor<InstrumentPairRequest> mappedRequest = ArgumentCaptor.forClass(InstrumentPairRequest.class);
        verify(mapper).updateInstrumentPair(mappedRequest.capture(), any(InstrumentPairEntity.class));
        assertThat(mappedRequest.getValue().tickSize()).isEqualByComparingTo(request.tickSize());
        assertThat(mappedRequest.getValue().stepSize()).isEqualByComparingTo(spec.stepSize());
        assertThat(mappedRequest.getValue().minOrderQty()).isEqualByComparingTo(spec.minOrderQty());
        assertThat(mappedRequest.getValue().maxOrderQty()).isEqualByComparingTo(spec.maxOrderQty());
        assertThat(mappedRequest.getValue().minNotionalValue()).isEqualByComparingTo(spec.minNotionalValue());
        assertThat(mappedRequest.getValue().maxLeverage()).isEqualTo(50);
    }

    @Test
    void updateKeepsExistingOptionalMetadataWhenExchangeLookupFails() {
        InstrumentPairRequest request = request(new BigDecimal("0.5"), new BigDecimal("0.05"));
        InstrumentPairEntity existing = Instancio.create(InstrumentPairEntity.class);
        existing.setMinOrderQty(new BigDecimal("0.02"));
        existing.setMaxOrderQty(new BigDecimal("80"));
        existing.setMinNotionalValue(new BigDecimal("3"));
        existing.setMaxLeverage(25);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(existing));
        when(brokerRepository.findById(BROKER_ID)).thenReturn(Optional.of(broker()));
        when(metadataService.find(BrokerCode.BYBIT, SYMBOL, InstrumentMarketType.LINEAR_PERPETUAL))
                .thenReturn(Optional.empty());

        service.update(PAIR_ID, request);

        ArgumentCaptor<InstrumentPairRequest> mappedRequest = ArgumentCaptor.forClass(InstrumentPairRequest.class);
        verify(mapper).updateInstrumentPair(mappedRequest.capture(), any(InstrumentPairEntity.class));
        assertThat(mappedRequest.getValue().tickSize()).isEqualByComparingTo(request.tickSize());
        assertThat(mappedRequest.getValue().stepSize()).isEqualByComparingTo(request.stepSize());
        assertThat(mappedRequest.getValue().minOrderQty()).isEqualByComparingTo(existing.getMinOrderQty());
        assertThat(mappedRequest.getValue().maxOrderQty()).isEqualByComparingTo(existing.getMaxOrderQty());
        assertThat(mappedRequest.getValue().minNotionalValue()).isEqualByComparingTo(existing.getMinNotionalValue());
        assertThat(mappedRequest.getValue().maxLeverage()).isEqualTo(25);
    }

    @Test
    void refreshFromExchangeUpdatesTickAndStepSizes() {
        InstrumentPairEntity existing = Instancio.create(InstrumentPairEntity.class);
        existing.setId(PAIR_ID);
        existing.setBrokerId(BROKER_ID);
        existing.setSymbol(SYMBOL);
        existing.setMarketType(InstrumentMarketType.SPOT);
        BrokerEntity broker = broker();
        InstrumentSpecView spec = instrumentSpec(InstrumentMarketType.SPOT,
                new BigDecimal("0.0001"), new BigDecimal("0.01"),
                new BigDecimal("0.01"), new BigDecimal("50"), new BigDecimal("10"), 100);
        when(instrumentPairRepository.findById(PAIR_ID)).thenReturn(Optional.of(existing));
        when(brokerRepository.findById(BROKER_ID)).thenReturn(Optional.of(broker));
        when(metadataService.find(BrokerCode.BYBIT, SYMBOL, InstrumentMarketType.SPOT))
                .thenReturn(Optional.of(spec));

        service.refreshFromExchange(PAIR_ID);

        verify(instrumentPairRepository).save(existing);
        assertThat(existing.getTickSize()).isEqualByComparingTo(spec.tickSize());
        assertThat(existing.getStepSize()).isEqualByComparingTo(spec.stepSize());
        assertThat(existing.getMinOrderQty()).isEqualByComparingTo(spec.minOrderQty());
        assertThat(existing.getMaxOrderQty()).isEqualByComparingTo(spec.maxOrderQty());
        assertThat(existing.getMinNotionalValue()).isEqualByComparingTo(spec.minNotionalValue());
        assertThat(existing.getMaxLeverage()).isEqualTo(100);
    }

    private static InstrumentPairRequest request(BigDecimal tickSize, BigDecimal stepSize) {
        return request(tickSize, stepSize, null, null, null, null);
    }

    private static InstrumentPairRequest request(BigDecimal tickSize, BigDecimal stepSize, BigDecimal minOrderQty,
                                                 BigDecimal maxOrderQty, BigDecimal minNotionalValue, Integer maxLeverage) {
        return Instancio.of(InstrumentPairRequest.class)
                .set(Select.field(InstrumentPairRequest.class, "brokerId"), BROKER_ID)
                .set(Select.field(InstrumentPairRequest.class, "symbol"), SYMBOL)
                .set(Select.field(InstrumentPairRequest.class, "marketType"), InstrumentMarketType.LINEAR_PERPETUAL)
                .set(Select.field(InstrumentPairRequest.class, "tickSize"), tickSize)
                .set(Select.field(InstrumentPairRequest.class, "stepSize"), stepSize)
                .set(Select.field(InstrumentPairRequest.class, "minOrderQty"), minOrderQty)
                .set(Select.field(InstrumentPairRequest.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(InstrumentPairRequest.class, "minNotionalValue"), minNotionalValue)
                .set(Select.field(InstrumentPairRequest.class, "maxLeverage"), maxLeverage)
                .create();
    }

    private static InstrumentSpecView instrumentSpec(InstrumentMarketType marketType, BigDecimal tickSize,
                                                     BigDecimal stepSize, BigDecimal minOrderQty,
                                                     BigDecimal maxOrderQty, BigDecimal minNotionalValue, Integer maxLeverage) {
        return Instancio.of(InstrumentSpecView.class)
                .set(Select.field(InstrumentSpecView.class, "brokerCode"), BrokerCode.BYBIT)
                .set(Select.field(InstrumentSpecView.class, "symbol"), SYMBOL)
                .set(Select.field(InstrumentSpecView.class, "marketType"), marketType)
                .set(Select.field(InstrumentSpecView.class, "tickSize"), tickSize)
                .set(Select.field(InstrumentSpecView.class, "stepSize"), stepSize)
                .set(Select.field(InstrumentSpecView.class, "minOrderQty"), minOrderQty)
                .set(Select.field(InstrumentSpecView.class, "maxOrderQty"), maxOrderQty)
                .set(Select.field(InstrumentSpecView.class, "minNotionalValue"), minNotionalValue)
                .set(Select.field(InstrumentSpecView.class, "maxLeverage"), maxLeverage)
                .create();
    }

    private static BrokerEntity broker() {
        BrokerEntity broker = Instancio.create(BrokerEntity.class);
        broker.setId(BROKER_ID);
        broker.setCode(BrokerCode.BYBIT);
        return broker;
    }

    private static InstrumentPairEntity entityFrom(InstrumentPairRequest request) {
        InstrumentPairEntity entity = Instancio.create(InstrumentPairEntity.class);
        entity.setBrokerId(request.brokerId());
        entity.setSymbol(request.symbol());
        entity.setMarketType(request.marketType());
        entity.setTickSize(request.tickSize());
        entity.setStepSize(request.stepSize());
        entity.setMinOrderQty(request.minOrderQty());
        entity.setMaxOrderQty(request.maxOrderQty());
        entity.setMinNotionalValue(request.minNotionalValue());
        entity.setMaxLeverage(request.maxLeverage());
        return entity;
    }

    private void stubEntityMapping() {
        when(mapper.toInstrumentPairEntity(any(InstrumentPairRequest.class)))
                .thenAnswer(invocation -> entityFrom(invocation.getArgument(0)));
    }
}
