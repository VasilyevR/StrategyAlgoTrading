package rv.trading.strategy.portal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.BrokerClientStatus;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.mapper.BrokerClientMapper;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class BrokerClientService {
    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final BrokerClientMapper mapper;

    private final byte[] masterEncryptionKey;

    public BrokerClientService(BrokerClientRepository brokerClientRepository,
                               BrokerRepository brokerRepository,
                               BrokerClientMapper mapper,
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
        BrokerClientEntity entity = mapper.toEntity(request);
        entity.setUserId(userId);
        applyResolvedAndEncryptedFields(entity, request);
        entity.setStatus(BrokerClientStatus.ACTIVE);
        entity.setCreatedAt(Instant.now());
        entity.setUpdatedAt(entity.getCreatedAt());
        return toView(brokerClientRepository.save(entity));
    }

    public BrokerClientView update(long userId, long id, BrokerClientRequest request) {
        BrokerClientEntity entity = findOwned(userId, id);
        mapper.updateEntity(request, entity);
        applyResolvedAndEncryptedFields(entity, request);
        entity.setUpdatedAt(Instant.now());
        return toView(brokerClientRepository.save(entity));
    }

    public void delete(long userId, long id) {
        brokerClientRepository.delete(findOwned(userId, id));
    }

    @Transactional(readOnly = true)
    public EncryptedBrokerCredentialsView encryptedCredentials(long id) {
        BrokerClientEntity entity = brokerClientRepository.getRequiredById(id);
        BrokerCode code = brokerRepository.getRequiredById(entity.getBrokerId()).getCode();
        return new EncryptedBrokerCredentialsView(entity.getId(), code, entity.getEncryptedApiKey(),
                entity.getEncryptedApiSecret(), entity.isPaper(), entity.getExternalAccountId());
    }

    @Transactional(readOnly = true)
    public BrokerClientEntity findOwned(long userId, long id) {
        return brokerClientRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Broker client not found"));
    }

    private void applyResolvedAndEncryptedFields(BrokerClientEntity entity, BrokerClientRequest request) {
        entity.setBrokerId(brokerRepository.findByCode(request.brokerCode()).orElseThrow(
                () -> new ResourceNotFoundException("Broker not found")).getId());
        entity.setEncryptedApiKey(AesGcmCipher.encrypt(request.apiKey(), masterEncryptionKey));
        entity.setEncryptedApiSecret(AesGcmCipher.encrypt(request.apiSecret(), masterEncryptionKey));
    }

    private BrokerClientView toView(BrokerClientEntity entity) {
        BrokerCode brokerCode = brokerRepository.getRequiredById(entity.getBrokerId()).getCode();
        return mapper.toView(entity, brokerCode,
                suffix(AesGcmCipher.decrypt(entity.getEncryptedApiKey(), masterEncryptionKey)),
                suffix(AesGcmCipher.decrypt(entity.getEncryptedApiSecret(), masterEncryptionKey)));
    }

    private static String suffix(String value) {
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
