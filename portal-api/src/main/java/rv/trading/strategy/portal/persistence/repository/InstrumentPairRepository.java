package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;

public interface InstrumentPairRepository extends PortalRepository<InstrumentPairEntity, Long> {

    @Override
    default String resourceName() {
        return "Instrument pair";
    }
}
