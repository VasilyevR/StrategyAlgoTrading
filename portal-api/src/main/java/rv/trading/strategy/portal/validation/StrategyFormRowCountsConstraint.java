package rv.trading.strategy.portal.validation;

import rv.trading.strategy.contracts.validation.BusinessConstraint;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.request.StrategyFormRequest;

import java.util.List;
import java.util.Optional;

public class StrategyFormRowCountsConstraint implements BusinessConstraint<StrategyFormRequest> {

    @Override
    public Optional<BusinessViolation> validate(StrategyFormRequest request) {
        int idsSize = sizeOf(request.indicatorIds());
        int aliasesSize = sizeOf(request.aliases());
        int rolesSize = sizeOf(request.roles());
        int groupsSize = sizeOf(request.conditionGroups());
        if (idsSize != aliasesSize || idsSize != rolesSize || idsSize != groupsSize) {
            return BusinessValidationChain.violation(PortalBusinessError.STRATEGY_FORM_ROW_MISMATCH);
        }
        return Optional.empty();
    }

    private static int sizeOf(List<?> list) {
        return list == null ? 0 : list.size();
    }
}
