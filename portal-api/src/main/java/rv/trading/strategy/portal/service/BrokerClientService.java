package rv.trading.strategy.portal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.BrokerClientStatus;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.mapper.PortalViewMapper;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class BrokerClientService {
    private static final String NOT_FOUND = "Broker client not found";

    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final PortalViewMapper mapper;

    private final byte[] masterEncryptionKey;

    public BrokerClientService(BrokerClientRepository brokerClientRepository,
                               BrokerRepository brokerRepository,
                               PortalViewMapper mapper,
                               @Value("${security.crypto.master-key:}") String masterEncryptionKey) {
        this.brokerClientRepository = brokerClientRepository;
        this.brokerRepository = brokerRepository;
        this.mapper = mapper;
        this.masterEncryptionKey = AesGcmCipher.decodeBase64Key(masterEncryptionKey);
    }

    @Transactional(readOnly = true)
    public List<BrokerClientView> list(long userId) {
        return brokerClientRepository.findByUserId(userId).stream().map(this::toView).toList();
    }

    public BrokerClientView create(long userId, BrokerClientRequest request) {
        BrokerClientEntity entity = new BrokerClientEntity();
        entity.setUserId(userId);
        apply(entity, request);
        entity.setStatus(BrokerClientStatus.ACTIVE);
        entity.setCreatedAt(Instant.now());
        entity.setUpdatedAt(entity.getCreatedAt());
        return toView(brokerClientRepository.save(entity));
    }

    public BrokerClientView update(long userId, long id, BrokerClientRequest request) {
        BrokerClientEntity entity = findOwned(userId, id);
        apply(entity, request);
        entity.setUpdatedAt(Instant.now());
        return toView(brokerClientRepository.save(entity));
    }

    public void delete(long userId, long id) {
        brokerClientRepository.delete(findOwned(userId, id));
    }

    @Transactional(readOnly = true)
    public EncryptedBrokerCredentialsView encryptedCredentials(long id) {
        BrokerClientEntity entity = brokerClientRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
        BrokerCode code = brokerRepository.findById(entity.getBrokerId())
                .map(broker -> broker.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Broker not found"));
        return new EncryptedBrokerCredentialsView(entity.getId(), code, entity.getEncryptedApiKey(),
                entity.getEncryptedApiSecret(), entity.isPaper(), entity.getExternalAccountId());
    }

    @Transactional(readOnly = true)
    public BrokerClientEntity findOwned(long userId, long id) {
        return brokerClientRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    private void apply(BrokerClientEntity entity, BrokerClientRequest request) {
        entity.setBrokerId(brokerRepository.findByCode(request.brokerCode()).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown broker")).getId());
        entity.setLabel(request.label());
        entity.setExternalAccountId(request.externalAccountId());
        entity.setEncryptedApiKey(AesGcmCipher.encrypt(request.apiKey(), masterEncryptionKey));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt(request.apiSecret(), masterEncryptionKey));
        entity.setPaper(request.paper());
    }

    private BrokerClientView toView(BrokerClientEntity entity) {
        BrokerCode brokerCode = brokerRepository.findById(entity.getBrokerId())
                .map(broker -> broker.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Broker not found"));
        return mapper.toBrokerClientView(entity, brokerCode,
                suffix(AesGcmCipher.decrypt(entity.getEncryptedApiKey(), masterEncryptionKey)),
                suffix(AesGcmCipher.decrypt(entity.getEncryptedApiSecret(), masterEncryptionKey)));
    }

    private static String suffix(String value) {
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
