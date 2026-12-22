package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.repository.StrategyIndicatorRepository;

import java.util.Optional;

public class RiskPercentRequiresTrailingStopConstraint implements BusinessConstraint<StrategyEntity> {

    private final StrategyIndicatorRepository strategyIndicatorRepository;

    public RiskPercentRequiresTrailingStopConstraint(StrategyIndicatorRepository strategyIndicatorRepository) {
        this.strategyIndicatorRepository = strategyIndicatorRepository;
    }

    @Override
    public Optional<BusinessViolation> validate(StrategyEntity strategy) {
        if (strategy == null
                || strategy.getExitMode() == ExitMode.SIGNAL_MARKET
                || !strategyIndicatorRepository.existsByStrategyIdAndRole(
                        strategy.getId(), IndicatorRole.TRAILING_STOP)) {
            return BusinessValidationChain.violation(PortalBusinessError.RISK_PERCENT_REQUIRES_TRAILING_STOP);
        }
        return Optional.empty();
    }
}
