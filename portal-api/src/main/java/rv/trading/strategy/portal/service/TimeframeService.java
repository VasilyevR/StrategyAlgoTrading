package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;
import rv.trading.strategy.portal.dto.request.TimeframeRequest;
import rv.trading.strategy.portal.dto.view.TimeframeView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TimeframeService {
    private final TimeframeRepository repository;

    private final PortalViewMapper mapper;

    public TimeframeService(TimeframeRepository repository, PortalViewMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<TimeframeView> list() {
        return repository.findAll().stream().map(mapper::toTimeframeView).toList();
    }

    public TimeframeView get(long id) {
        return mapper.toTimeframeView(repository.findById(id).orElseThrow(TimeframeService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public TimeframeView create(TimeframeRequest request) {
        return mapper.toTimeframeView(repository.save(mapper.toTimeframeEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public TimeframeView update(long id, TimeframeRequest request) {
        TimeframeEntity entity = repository.findById(id).orElseThrow(TimeframeService::notFound);
        mapper.updateTimeframe(request, entity);
        return mapper.toTimeframeView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(TimeframeService::notFound));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Timeframe not found");
    }
}
