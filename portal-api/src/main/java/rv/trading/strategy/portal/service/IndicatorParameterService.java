package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.dto.request.IndicatorParameterRequest;
import rv.trading.strategy.portal.dto.view.IndicatorParameterView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class IndicatorParameterService {
    private final IndicatorParameterRepository repository;

    private final PortalViewMapper mapper;

    public IndicatorParameterService(IndicatorParameterRepository repository, PortalViewMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<IndicatorParameterView> list() {
        return repository.findAll().stream().map(mapper::toIndicatorParameterView).toList();
    }

    public List<IndicatorParameterView> listForIndicator(long indicatorId) {
        return repository.findByIndicatorId(indicatorId).stream().map(mapper::toIndicatorParameterView).toList();
    }

    public IndicatorParameterView get(long id) {
        return mapper.toIndicatorParameterView(repository.findById(id).orElseThrow(IndicatorParameterService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public IndicatorParameterView create(IndicatorParameterRequest request) {
        return mapper.toIndicatorParameterView(repository.save(mapper.toIndicatorParameterEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public IndicatorParameterView update(long id, IndicatorParameterRequest request) {
        IndicatorParameterEntity entity = repository.findById(id).orElseThrow(IndicatorParameterService::notFound);
        mapper.updateIndicatorParameter(request, entity);
        return mapper.toIndicatorParameterView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(IndicatorParameterService::notFound));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Indicator parameter not found");
    }
}
