package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class InstrumentPairService {
    private final InstrumentPairRepository repository;

    private final PortalViewMapper mapper;

    public InstrumentPairService(InstrumentPairRepository repository, PortalViewMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<InstrumentPairView> list() {
        return repository.findAll().stream().map(mapper::toInstrumentPairView).toList();
    }

    public InstrumentPairView get(long id) {
        return mapper.toInstrumentPairView(repository.findById(id).orElseThrow(InstrumentPairService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public InstrumentPairView create(InstrumentPairRequest request) {
        return mapper.toInstrumentPairView(repository.save(mapper.toInstrumentPairEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public InstrumentPairView update(long id, InstrumentPairRequest request) {
        InstrumentPairEntity entity = repository.findById(id).orElseThrow(InstrumentPairService::notFound);
        mapper.updateInstrumentPair(request, entity);
        return mapper.toInstrumentPairView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(InstrumentPairService::notFound));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Instrument pair not found");
    }
}
