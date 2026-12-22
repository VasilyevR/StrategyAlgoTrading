package rv.trading.strategy.portal.persistence.repository;

import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;

public interface InstrumentRepository extends PortalRepository<InstrumentEntity, Long> {

    @Override
    default String resourceName() {
        return "Instrument";
    }
}
