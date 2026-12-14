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
import rv.trading.strategy.portal.mapper.TimeframeMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TimeframeService {
    private final TimeframeRepository repository;

    private final TimeframeMapper mapper;

    public TimeframeService(TimeframeRepository repository, TimeframeMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<TimeframeView> list() {
        return repository.findAll().stream().map(mapper::toView).toList();
    }

    public TimeframeView get(long id) {
        return mapper.toView(repository.findById(id).orElseThrow(TimeframeService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public TimeframeView create(TimeframeRequest request) {
        return mapper.toView(repository.save(mapper.toEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public TimeframeView update(long id, TimeframeRequest request) {
        TimeframeEntity entity = repository.findById(id).orElseThrow(TimeframeService::notFound);
        mapper.updateEntity(request, entity);
        return mapper.toView(repository.save(entity));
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
