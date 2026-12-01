package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.dto.request.BrokerRequest;
import rv.trading.strategy.portal.dto.view.BrokerView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class BrokerService {
    private final BrokerRepository repository;

    private final PortalViewMapper mapper;

    public BrokerService(BrokerRepository repository, PortalViewMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public List<BrokerView> list() {
        return repository.findAll().stream().map(mapper::toBrokerView).toList();
    }

    public BrokerView get(long id) {
        return mapper.toBrokerView(repository.findById(id).orElseThrow(BrokerService::notFound));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public BrokerView create(BrokerRequest request) {
        return mapper.toBrokerView(repository.save(mapper.toBrokerEntity(request)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public BrokerView update(long id, BrokerRequest request) {
        BrokerEntity entity = repository.findById(id).orElseThrow(BrokerService::notFound);
        mapper.updateBroker(request, entity);
        return mapper.toBrokerView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(BrokerService::notFound));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Broker not found");
    }
}
