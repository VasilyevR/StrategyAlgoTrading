package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;
import rv.trading.strategy.portal.persistence.repository.InstrumentRepository;
import rv.trading.strategy.portal.dto.request.InstrumentRequest;
import rv.trading.strategy.portal.dto.view.InstrumentView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class InstrumentService {
    private final InstrumentRepository repository;

    private final PortalViewMapper mapper;

    public InstrumentService(InstrumentRepository repository, PortalViewMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<InstrumentView> list() {
        return repository.findAll().stream().map(mapper::toInstrumentView).toList();
    }

    public InstrumentView get(long id) {
        return mapper.toInstrumentView(repository.findById(id).orElseThrow(InstrumentService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public InstrumentView create(InstrumentRequest request) {
        return mapper.toInstrumentView(repository.save(mapper.toInstrumentEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public InstrumentView update(long id, InstrumentRequest request) {
        InstrumentEntity entity = repository.findById(id).orElseThrow(InstrumentService::notFound);
        mapper.updateInstrument(request, entity);
        return mapper.toInstrumentView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(InstrumentService::notFound));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Instrument not found");
    }
}
