package rv.trading.strategy.portal.validation;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.dto.internal.BotExecutionSummaryView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PortalValidationConstraintsTest {

    private static final List<BusinessConstraint<AlgotradingLeverageContext>> LEVERAGE_CHAIN = List.of(
            new MinimumLeverageConstraint(),
            new LeveragedMarketTypeConstraint(),
            new MaxPairLeverageConstraint(),
            new LeveragedExitModeConstraint()
    );

    @Test
    void leverageChainAcceptsValidLinearPerpetualWithProtectiveStop() {
        InstrumentPairEntity pair = Instancio.create(InstrumentPairEntity.class);
        pair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        pair.setMaxLeverage(10);
        StrategyEntity strategy = Instancio.create(StrategyEntity.class);
        strategy.setExitMode(ExitMode.HYBRID);

        assertThatCode(() -> BusinessValidationChain.validate(
                new AlgotradingLeverageContext(5, pair, strategy), LEVERAGE_CHAIN))
                .doesNotThrowAnyException();
    }

    @Test
    void leverageChainShortCircuitsInExpectedOrder() {
        InstrumentPairEntity spotPair = Instancio.create(InstrumentPairEntity.class);
        spotPair.setMarketType(InstrumentMarketType.SPOT);
        spotPair.setMaxLeverage(2);
        StrategyEntity signalMarket = Instancio.create(StrategyEntity.class);
        signalMarket.setExitMode(ExitMode.SIGNAL_MARKET);

        assertThatThrownBy(() -> BusinessValidationChain.validate(
                new AlgotradingLeverageContext(0, spotPair, signalMarket), LEVERAGE_CHAIN))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_MINIMUM_REQUIRED.code());

        assertThatThrownBy(() -> BusinessValidationChain.validate(
                new AlgotradingLeverageContext(5, spotPair, signalMarket), LEVERAGE_CHAIN))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_UNSUPPORTED_MARKET.code());

        spotPair.setMarketType(InstrumentMarketType.LINEAR_PERPETUAL);
        assertThatThrownBy(() -> BusinessValidationChain.validate(
                new AlgotradingLeverageContext(5, spotPair, signalMarket), LEVERAGE_CHAIN))
                .isInstanceOf(BusinessValidationException.class)
                .hasMessage("Leverage 5x exceeds pair max leverage 2x")
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.LEVERAGE_EXCEEDS_PAIR_MAX.code());
    }

    @Test
    void botLifecycleConstraintsReportExactErrorCodes() {
        AlgotradingEntity archived = Instancio.create(AlgotradingEntity.class);
        archived.setStatus(AlgotradingStatus.ARCHIVED);

        assertThatThrownBy(() -> BusinessValidationChain.validate(archived, new BotNotArchivedConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_ARCHIVED_READ_ONLY.code());

        AlgotradingEntity active = Instancio.create(AlgotradingEntity.class);
        active.setStatus(AlgotradingStatus.ACTIVE);

        assertThatThrownBy(() -> BusinessValidationChain.validate(active, new BotNotActiveConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_STOP_REQUIRED.code());

        BotExecutionSummaryView openSummary = new BotExecutionSummaryView(1L, true, true, false);
        assertThatThrownBy(() -> BusinessValidationChain.validate(openSummary, new BotNoOpenExecutionConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.BOT_HAS_ACTIVE_EXECUTION.code());
    }

    @Test
    void serviceLevelConstraintsReportExactErrorCodes() {
        assertThatCode(() -> BusinessValidationChain.validate(true, new StrategyExecutableConstraint()))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> BusinessValidationChain.validate(false, new StrategyExecutableConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_EXECUTION_NOT_ALLOWED.code());

        assertThatCode(() -> BusinessValidationChain.validate(false, new AdminCannotDisableSelfConstraint()))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> BusinessValidationChain.validate(true, new AdminCannotDisableSelfConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.ADMIN_SELF_DISABLE_FORBIDDEN.code());

        assertThatCode(() -> BusinessValidationChain.validate(true, new StrategyCopyAllowedConstraint()))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> BusinessValidationChain.validate(false, new StrategyCopyAllowedConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_COPY_NOT_ALLOWED.code());

        assertThatCode(() -> BusinessValidationChain.validate(true, new StrategyOwnerEditableConstraint()))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> BusinessValidationChain.validate(false, new StrategyOwnerEditableConstraint()))
                .isInstanceOf(BusinessValidationException.class)
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo(PortalBusinessError.STRATEGY_READ_ONLY.code());
    }
}
