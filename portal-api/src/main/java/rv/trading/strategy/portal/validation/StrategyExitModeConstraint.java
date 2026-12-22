package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.SizingMode;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;

import java.util.Optional;

public class StrategyExitModeConstraint implements BusinessConstraint<StrategyExitModeUpdateContext> {

    private final AlgotradingRepository algotradingRepository;

    public StrategyExitModeConstraint(AlgotradingRepository algotradingRepository) {
        this.algotradingRepository = algotradingRepository;
    }

    @Override
    public Optional<BusinessViolation> validate(StrategyExitModeUpdateContext context) {
        if (context.requestedExitMode() == ExitMode.SIGNAL_MARKET
                && algotradingRepository.existsByStrategyIdAndStatusNotAndLeverageGreaterThan(
                        context.strategyId(), AlgotradingStatus.ARCHIVED, 1)) {
            return BusinessValidationChain.violation(
                    PortalBusinessError.STRATEGY_SIGNAL_MARKET_BLOCKED_BY_LEVERAGED_BOT);
        }
        if ((context.requestedExitMode() == ExitMode.SIGNAL_MARKET || !context.hasTrailingStopIndicator())
                && algotradingRepository.existsByStrategyIdAndStatusNotAndSizingMode(
                        context.strategyId(), AlgotradingStatus.ARCHIVED, SizingMode.RISK_PERCENT)) {
            return BusinessValidationChain.violation(
                    PortalBusinessError.STRATEGY_TRAILING_STOP_REQUIRED_BY_RISK_PERCENT_BOT);
        }
        return Optional.empty();
    }
}
