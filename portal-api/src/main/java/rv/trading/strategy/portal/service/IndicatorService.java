package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.dto.request.IndicatorRequest;
import rv.trading.strategy.portal.dto.view.IndicatorView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class IndicatorService {
    private final IndicatorRepository repository;

    private final PortalViewMapper mapper;

    public IndicatorService(IndicatorRepository repository, PortalViewMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<IndicatorView> list() {
        return repository.findAllByOrderByIdAsc().stream().map(mapper::toIndicatorView).toList();
    }

    public IndicatorView get(long id) {
        return mapper.toIndicatorView(repository.findById(id).orElseThrow(IndicatorService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public IndicatorView create(IndicatorRequest request) {
        return mapper.toIndicatorView(repository.save(mapper.toIndicatorEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public IndicatorView update(long id, IndicatorRequest request) {
        IndicatorEntity entity = repository.findById(id).orElseThrow(IndicatorService::notFound);
        mapper.updateIndicator(request, entity);
        return mapper.toIndicatorView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(IndicatorService::notFound));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Indicator not found");
    }
}
