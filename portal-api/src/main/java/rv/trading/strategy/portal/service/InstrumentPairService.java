package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.dto.internal.InstrumentSpecView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.InstrumentPairRequest;
import rv.trading.strategy.portal.dto.view.InstrumentPairView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class InstrumentPairService {
    private final InstrumentPairRepository repository;

    private final BrokerRepository brokerRepository;

    private final InstrumentMetadataService metadataService;

    private final PortalViewMapper mapper;

    public InstrumentPairService(InstrumentPairRepository repository, BrokerRepository brokerRepository,
                                 InstrumentMetadataService metadataService, PortalViewMapper mapper) {
        this.repository = repository;
        this.brokerRepository = brokerRepository;
        this.metadataService = metadataService;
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
        InstrumentPairRequest resolvedRequest = resolveMissingMetadata(request);
        return mapper.toInstrumentPairView(repository.save(mapper.toInstrumentPairEntity(resolvedRequest)));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public InstrumentPairView update(long id, InstrumentPairRequest request) {
        InstrumentPairEntity entity = repository.findById(id).orElseThrow(InstrumentPairService::notFound);
        InstrumentPairRequest resolvedRequest = resolveMissingMetadata(request);
        mapper.updateInstrumentPair(preserveExistingOptionalMetadata(resolvedRequest, entity), entity);
        return mapper.toInstrumentPairView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public InstrumentPairView refreshFromExchange(long id) {
        InstrumentPairEntity entity = repository.findById(id).orElseThrow(InstrumentPairService::notFound);
        BrokerCode brokerCode = findBroker(entity.getBrokerId()).getCode();
        InstrumentSpecView metadata = metadataService.find(brokerCode, entity.getSymbol(), entity.getMarketType())
                .orElseThrow(InstrumentPairService::metadataGatewayFailure);

        entity.setTickSize(metadata.tickSize());
        entity.setStepSize(metadata.stepSize());
        if (metadata.minOrderQty() != null) {
            entity.setMinOrderQty(metadata.minOrderQty());
        }
        if (metadata.maxOrderQty() != null) {
            entity.setMaxOrderQty(metadata.maxOrderQty());
        }
        if (metadata.minNotionalValue() != null) {
            entity.setMinNotionalValue(metadata.minNotionalValue());
        }
        if (metadata.maxLeverage() != null) {
            entity.setMaxLeverage(metadata.maxLeverage());
        }
        return mapper.toInstrumentPairView(repository.save(entity));
    }

    @Transactional
    @PreAuthorize("hasAuthority(T(rv.trading.strategy.portal.security.PortalSecurityAuthorities).ROLE_ADMIN)")
    public void delete(long id) {
        repository.delete(repository.findById(id).orElseThrow(InstrumentPairService::notFound));
    }

    private InstrumentPairRequest resolveMissingMetadata(InstrumentPairRequest request) {
        if (hasAllMetadata(request)) {
            return request;
        }

        BrokerCode brokerCode = findBroker(request.brokerId()).getCode();
        InstrumentSpecView metadata = metadataService.find(brokerCode, request.symbol(), request.marketType())
                .orElse(null);
        if (metadata == null) {
            if (request.tickSize() == null || request.stepSize() == null) {
                throw metadataNotFound();
            }
            return request;
        }

        BigDecimal tickSize = request.tickSize() == null ? metadata.tickSize() : request.tickSize();
        BigDecimal stepSize = request.stepSize() == null ? metadata.stepSize() : request.stepSize();
        if (tickSize == null || stepSize == null) {
            throw metadataNotFound();
        }

        return new InstrumentPairRequest(
                request.brokerId(),
                request.baseInstrumentId(),
                request.quoteInstrumentId(),
                request.symbol(),
                request.marketType(),
                request.externalContractId(),
                request.primaryExchange(),
                tickSize,
                stepSize,
                request.minOrderQty() == null ? metadata.minOrderQty() : request.minOrderQty(),
                request.maxOrderQty() == null ? metadata.maxOrderQty() : request.maxOrderQty(),
                request.minNotionalValue() == null ? metadata.minNotionalValue() : request.minNotionalValue(),
                request.maxLeverage() == null ? metadata.maxLeverage() : request.maxLeverage(),
                request.active()
        );
    }

    private boolean hasAllMetadata(InstrumentPairRequest request) {
        return request.tickSize() != null
                && request.stepSize() != null
                && request.minOrderQty() != null
                && request.maxOrderQty() != null
                && request.minNotionalValue() != null
                && request.maxLeverage() != null;
    }

    private InstrumentPairRequest preserveExistingOptionalMetadata(InstrumentPairRequest request,
                                                                   InstrumentPairEntity entity) {
        return new InstrumentPairRequest(
                request.brokerId(),
                request.baseInstrumentId(),
                request.quoteInstrumentId(),
                request.symbol(),
                request.marketType(),
                request.externalContractId(),
                request.primaryExchange(),
                request.tickSize(),
                request.stepSize(),
                request.minOrderQty() == null ? entity.getMinOrderQty() : request.minOrderQty(),
                request.maxOrderQty() == null ? entity.getMaxOrderQty() : request.maxOrderQty(),
                request.minNotionalValue() == null ? entity.getMinNotionalValue() : request.minNotionalValue(),
                request.maxLeverage() == null ? entity.getMaxLeverage() : request.maxLeverage(),
                request.active()
        );
    }

    private BrokerEntity findBroker(long brokerId) {
        return brokerRepository.findById(brokerId).orElseThrow(InstrumentPairService::brokerNotFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Instrument pair not found");
    }

    private static ResponseStatusException brokerNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Broker not found");
    }

    private static ResponseStatusException metadataGatewayFailure() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Failed to fetch instrument metadata from exchange");
    }

    private static ResponseStatusException metadataNotFound() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Could not resolve tickSize/stepSize from exchange; please specify them manually");
    }
}
