package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.dto.request.StrategyFormRequest;
import rv.trading.strategy.portal.dto.request.StrategyRequest;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.mapper.StrategyMapper;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyShareEntity;
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyIndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyShareRepository;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.validator.IndicatorParameterValidator;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StrategyServiceTest {
    private static final long OWNER_ID = 17L;

    private static final long STRATEGY_ID = 29L;

    @Mock
    private StrategyRepository strategyRepository;

    @Mock
    private StrategyIndicatorRepository strategyIndicatorRepository;

    @Mock
    private StrategyShareRepository strategyShareRepository;

    @Mock
    private IndicatorRepository indicatorRepository;

    @Mock
    private AlgotradingRepository algotradingRepository;

    @Mock
    private IndicatorParameterRepository indicatorParameterRepository;

    private StrategyService service;

    @BeforeEach
    void setUp() {
        service = new StrategyService(strategyRepository, strategyIndicatorRepository, strategyShareRepository,
                indicatorRepository, algotradingRepository, indicatorParameterRepository,
                new IndicatorParameterValidator(), Mappers.getMapper(StrategyMapper.class));
        lenient().when(strategyRepository.save(any(StrategyEntity.class))).thenAnswer(invocation -> {
            StrategyEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(STRATEGY_ID);
            }
            return entity;
        });
    }

    @Test
    void createsOwnedStrategyAndPersistsIndicatorComposition() {
        StrategyRequest request = request(List.of(indicator(5L, "entry")));
        when(indicatorRepository.existsById(5L)).thenReturn(true);
        when(strategyIndicatorRepository.findByStrategyId(STRATEGY_ID)).thenReturn(List.of());

        StrategyView result = service.create(OWNER_ID, request);

        ArgumentCaptor<StrategyEntity> strategyCaptor = ArgumentCaptor.forClass(StrategyEntity.class);
        verify(strategyRepository).save(strategyCaptor.capture());
        assertThat(strategyCaptor.getValue().getUserId()).isEqualTo(OWNER_ID);
        assertThat(result.editable()).isTrue();
        ArgumentCaptor<StrategyIndicatorEntity> indicatorCaptor = ArgumentCaptor.forClass(StrategyIndicatorEntity.class);
        verify(strategyIndicatorRepository).save(indicatorCaptor.capture());
        assertThat(indicatorCaptor.getValue().getAlias()).isEqualTo("entry");
        assertThat(indicatorCaptor.getValue().getParams()).containsEntry("period", 9);
    }

    @Test
    void replacesIndicatorsAfterFlushAndAllowsRepeatedAliases() {
        StrategyEntity owned = ownedStrategy();
        StrategyIndicatorEntity prior = new StrategyIndicatorEntity();
        prior.setAlias("prior");
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(owned);
        when(strategyIndicatorRepository.findByStrategyId(STRATEGY_ID)).thenReturn(List.of(prior), List.of());
        when(indicatorRepository.existsById(5L)).thenReturn(true);
        when(indicatorRepository.existsById(6L)).thenReturn(true);
        StrategyRequest request = request(List.of(indicator(5L, "shared-alias"), indicator(6L, "shared-alias")));

        service.update(OWNER_ID, STRATEGY_ID, request);

        verify(strategyIndicatorRepository).deleteAll(List.of(prior));
        verify(strategyIndicatorRepository).flush();
        ArgumentCaptor<StrategyIndicatorEntity> captor = ArgumentCaptor.forClass(StrategyIndicatorEntity.class);
        verify(strategyIndicatorRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(StrategyIndicatorEntity::getAlias)
                .containsExactly("shared-alias", "shared-alias");
    }

    @Test
    void rejectsSwitchingToSignalMarketWhenNonArchivedLeveragedBotUsesStrategy() {
        StrategyEntity owned = ownedStrategy();
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(owned);
        when(algotradingRepository.existsByStrategyIdAndStatusNotAndLeverageGreaterThan(
                STRATEGY_ID, AlgotradingStatus.ARCHIVED, 1)).thenReturn(true);
        StrategyRequest signalMarketRequest = new StrategyRequest(
                "Strat", "desc", ExitMode.SIGNAL_MARKET, List.of(indicator(5L, "entry")));

        assertThatThrownBy(() -> service.update(OWNER_ID, STRATEGY_ID, signalMarketRequest))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_SIGNAL_MARKET_BLOCKED_BY_LEVERAGED_BOT.code());
        verify(strategyRepository, never()).save(any(StrategyEntity.class));
    }

    @Test
    void rejectsRemovingTrailingStopOrSwitchingToSignalMarketWhenRiskPercentBotUsesStrategy() {
        StrategyEntity owned = ownedStrategy();
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(owned);
        when(algotradingRepository.existsByStrategyIdAndStatusNotAndSizingMode(
                STRATEGY_ID, AlgotradingStatus.ARCHIVED, SizingMode.RISK_PERCENT)).thenReturn(true);

        StrategyRequest withoutTrailingStop = new StrategyRequest(
                "Strat", "desc", ExitMode.TRAILING_STOP, List.of(indicator(5L, "entry")));
        assertThatThrownBy(() -> service.update(OWNER_ID, STRATEGY_ID, withoutTrailingStop))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_TRAILING_STOP_REQUIRED_BY_RISK_PERCENT_BOT.code());

        StrategyRequest.IndicatorRequest trailing = new StrategyRequest.IndicatorRequest(
                6L, "stop", IndicatorRole.TRAILING_STOP, 1, Map.of());
        StrategyRequest signalMarketWithTrailing = new StrategyRequest(
                "Strat", "desc", ExitMode.SIGNAL_MARKET, List.of(indicator(5L, "entry"), trailing));
        assertThatThrownBy(() -> service.update(OWNER_ID, STRATEGY_ID, signalMarketWithTrailing))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_TRAILING_STOP_REQUIRED_BY_RISK_PERCENT_BOT.code());
        verify(strategyRepository, never()).save(any(StrategyEntity.class));
    }

    @Test
    void deletesOwnedStrategy() {
        StrategyEntity owned = ownedStrategy();
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(owned);

        service.delete(OWNER_ID, STRATEGY_ID);

        verify(strategyRepository).delete(owned);
    }

    @Test
    void rejectsMutationOfSystemAndForeignStrategies() {
        StrategyEntity foreign = Instancio.create(StrategyEntity.class);
        foreign.setId(STRATEGY_ID);
        foreign.setUserId(OWNER_ID + 1);
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(foreign);

        assertThatThrownBy(() -> service.delete(OWNER_ID, STRATEGY_ID))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_READ_ONLY.code());
        verify(strategyRepository, never()).delete(any(StrategyEntity.class));

        foreign.setUserId(null);
        assertThatThrownBy(() -> service.update(OWNER_ID, STRATEGY_ID, request(List.of(indicator(5L, "entry")))))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_READ_ONLY.code());
    }

    @Test
    void clonesSharedTemplatesOnlyWhenCopyPermissionIsGranted() {
        StrategyEntity template = Instancio.create(StrategyEntity.class);
        template.setId(STRATEGY_ID);
        template.setUserId(OWNER_ID + 1);
        StrategyShareEntity share = new StrategyShareEntity();
        share.setAllowCopy(true);
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(template);
        when(strategyRepository.findById(STRATEGY_ID)).thenReturn(Optional.of(template));
        when(strategyShareRepository.findByStrategyIdAndUserId(STRATEGY_ID, OWNER_ID))
                .thenReturn(Optional.of(share));
        when(strategyIndicatorRepository.findByStrategyId(STRATEGY_ID)).thenReturn(List.of());

        StrategyView clone = service.clone(OWNER_ID, STRATEGY_ID, "My clone");

        assertThat(clone.editable()).isTrue();
        ArgumentCaptor<StrategyEntity> captor = ArgumentCaptor.forClass(StrategyEntity.class);
        verify(strategyRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(OWNER_ID);
        assertThat(captor.getValue().getName()).isEqualTo("My clone");

        share.setAllowCopy(false);
        assertThatThrownBy(() -> service.clone(OWNER_ID, STRATEGY_ID, "Denied clone"))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_COPY_NOT_ALLOWED.code());
    }

    @Test
    void sharesAndUnsharesOwnedStrategy() {
        StrategyEntity owned = ownedStrategy();
        StrategyShareEntity share = Instancio.create(StrategyShareEntity.class);
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(owned);
        when(strategyShareRepository.findByStrategyIdAndUserId(STRATEGY_ID, OWNER_ID + 1))
                .thenReturn(Optional.empty(), Optional.of(share));

        service.share(OWNER_ID, STRATEGY_ID, OWNER_ID + 1, true);
        service.unshare(OWNER_ID, STRATEGY_ID, OWNER_ID + 1);

        ArgumentCaptor<StrategyShareEntity> captor = ArgumentCaptor.forClass(StrategyShareEntity.class);
        verify(strategyShareRepository).save(captor.capture());
        assertThat(captor.getValue().isAllowCopy()).isTrue();
        assertThat(captor.getValue().getGrantedBy()).isEqualTo(OWNER_ID);
        verify(strategyShareRepository).delete(share);
    }

    @Test
    void createsAndUpdatesFromFormWithTypedParameterConversion() {
        when(indicatorRepository.existsById(5L)).thenReturn(true);
        when(indicatorParameterRepository.findByIndicatorIdIn(any(Collection.class))).thenReturn(List.of(
                parameter(5L, "period", IndicatorParameterDataType.INT, null),
                parameter(5L, "multiplier", IndicatorParameterDataType.DECIMAL, null),
                parameter(5L, "smooth", IndicatorParameterDataType.BOOLEAN, null),
                parameter(5L, "mode", IndicatorParameterDataType.STRING, List.of("EMA", "SMA"))
        ));
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("params.0.period", "14");
        form.add("params.0.multiplier", "2.5");
        form.add("params.0.smooth", "true");
        form.add("params.0.mode", "EMA");
        StrategyFormRequest formRequest = new StrategyFormRequest(
                "Form strat", "Desc", ExitMode.TRAILING_STOP,
                List.of(5L), List.of("fast"), List.of(IndicatorRole.TRIGGER), List.of(1), form);

        service.createFromForm(OWNER_ID, formRequest);

        ArgumentCaptor<StrategyIndicatorEntity> indicatorCaptor = ArgumentCaptor.forClass(StrategyIndicatorEntity.class);
        verify(strategyIndicatorRepository).save(indicatorCaptor.capture());
        assertThat(indicatorCaptor.getValue().getParams())
                .containsEntry("period", 14)
                .containsEntry("multiplier", new BigDecimal("2.5"))
                .containsEntry("smooth", true)
                .containsEntry("mode", "EMA");

        StrategyEntity owned = ownedStrategy();
        when(strategyRepository.getRequiredById(STRATEGY_ID)).thenReturn(owned);
        when(strategyIndicatorRepository.findByStrategyId(STRATEGY_ID)).thenReturn(List.of());
        service.updateFromForm(OWNER_ID, STRATEGY_ID, formRequest);
        verify(strategyRepository, org.mockito.Mockito.times(2)).save(any(StrategyEntity.class));
    }

    @Test
    void rejectsFormWithMismatchedRowCountsBeforeMapping() {
        StrategyFormRequest mismatched = new StrategyFormRequest(
                "Broken", null, ExitMode.SIGNAL_MARKET,
                List.of(5L, 6L), List.of("only-one"), List.of(IndicatorRole.TRIGGER), List.of(1),
                new LinkedMultiValueMap<>());

        assertThatThrownBy(() -> service.createFromForm(OWNER_ID, mismatched))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_FORM_ROW_MISMATCH.code());
        verify(strategyRepository, never()).save(any(StrategyEntity.class));
    }

    @Test
    void rejectsUnknownOrInvalidFormParameterBeforeMapping() {
        when(indicatorParameterRepository.findByIndicatorIdIn(any(Collection.class))).thenReturn(List.of(
                parameter(5L, "mode", IndicatorParameterDataType.STRING, List.of("EMA", "SMA"))
        ));
        MultiValueMap<String, String> unknownForm = new LinkedMultiValueMap<>();
        unknownForm.add("params.0.missing", "10");
        StrategyFormRequest unknownRequest = new StrategyFormRequest(
                "Unknown param", null, ExitMode.SIGNAL_MARKET,
                List.of(5L), List.of("fast"), List.of(IndicatorRole.TRIGGER), List.of(1), unknownForm);

        assertThatThrownBy(() -> service.createFromForm(OWNER_ID, unknownRequest))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER.code());

        MultiValueMap<String, String> invalidForm = new LinkedMultiValueMap<>();
        invalidForm.add("params.0.mode", "WMA");
        StrategyFormRequest invalidRequest = new StrategyFormRequest(
                "Invalid param", null, ExitMode.SIGNAL_MARKET,
                List.of(5L), List.of("fast"), List.of(IndicatorRole.TRIGGER), List.of(1), invalidForm);

        assertThatThrownBy(() -> service.createFromForm(OWNER_ID, invalidRequest))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(exception -> ((BusinessValidationException) exception).getErrorCode())
                .isEqualTo(PortalBusinessError.INVALID_INDICATOR_PARAMETER_VALUE.code());
        verify(strategyRepository, never()).save(any(StrategyEntity.class));
    }

    private static IndicatorParameterEntity parameter(long indicatorId, String key,
                                                      IndicatorParameterDataType dataType, List<String> allowed) {
        return Instancio.of(IndicatorParameterEntity.class)
                .set(Select.field(IndicatorParameterEntity.class, "indicatorId"), indicatorId)
                .set(Select.field(IndicatorParameterEntity.class, "paramKey"), key)
                .set(Select.field(IndicatorParameterEntity.class, "dataType"), dataType)
                .set(Select.field(IndicatorParameterEntity.class, "allowedValues"), allowed)
                .create();
    }

    private static StrategyEntity ownedStrategy() {
        StrategyEntity entity = Instancio.create(StrategyEntity.class);
        entity.setId(STRATEGY_ID);
        entity.setUserId(OWNER_ID);
        return entity;
    }

    private static StrategyRequest request(List<StrategyRequest.IndicatorRequest> indicators) {
        return Instancio.of(StrategyRequest.class)
                .set(Select.field(StrategyRequest.class, "name"), "Test strategy")
                .set(Select.field(StrategyRequest.class, "exitMode"), ExitMode.SIGNAL_MARKET)
                .set(Select.field(StrategyRequest.class, "indicators"), indicators)
                .create();
    }

    private static StrategyRequest.IndicatorRequest indicator(long indicatorId, String alias) {
        return Instancio.of(StrategyRequest.IndicatorRequest.class)
                .set(Select.field(StrategyRequest.IndicatorRequest.class, "indicatorId"), indicatorId)
                .set(Select.field(StrategyRequest.IndicatorRequest.class, "alias"), alias)
                .set(Select.field(StrategyRequest.IndicatorRequest.class, "role"), IndicatorRole.TRIGGER)
                .set(Select.field(StrategyRequest.IndicatorRequest.class, "conditionGroup"), 1)
                .set(Select.field(StrategyRequest.IndicatorRequest.class, "params"), Map.of("period", 9))
                .create();
    }
}
