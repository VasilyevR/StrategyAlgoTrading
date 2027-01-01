package rv.trading.strategy.portal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.crypto.AesGcmCipher;
import rv.trading.strategy.contracts.dto.internal.EncryptedBrokerCredentialsView;
import rv.trading.strategy.contracts.enums.AlgotradingStatus;
import rv.trading.strategy.contracts.enums.BotControlCommand;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.portal.dto.request.BrokerClientRequest;
import rv.trading.strategy.portal.dto.request.BrokerClientUpdateRequest;
import rv.trading.strategy.portal.dto.view.BrokerClientView;
import rv.trading.strategy.portal.event.AlgotradingControlRequestedEvent;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.mapper.BrokerClientMapper;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Service
@Transactional
public class BrokerClientService {
    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final AlgotradingRepository algotradingRepository;

    private final ApplicationEventPublisher eventPublisher;

    private final BrokerClientMapper mapper;

    private final byte[] masterEncryptionKey;

    public BrokerClientService(BrokerClientRepository brokerClientRepository,
                               BrokerRepository brokerRepository,
                               AlgotradingRepository algotradingRepository,
                               ApplicationEventPublisher eventPublisher,
                               BrokerClientMapper mapper,
                               @Value("${security.crypto.master-key:}") String masterEncryptionKey) {
        this.brokerClientRepository = brokerClientRepository;
        this.brokerRepository = brokerRepository;
        this.algotradingRepository = algotradingRepository;
        this.eventPublisher = eventPublisher;
        this.mapper = mapper;
        this.masterEncryptionKey = AesGcmCipher.decodeBase64Key(masterEncryptionKey);
    }

    @Transactional(readOnly = true)
    public List<BrokerClientView> list(long userId) {
        List<BrokerClientEntity> clients = brokerClientRepository.findByUserId(userId);
        if (clients.isEmpty()) {
            return List.of();
        }
        Set<Long> brokerIds = clients.stream()
                .map(BrokerClientEntity::getBrokerId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (brokerIds.isEmpty()) {
            return clients.stream().map(client -> toView(client, null, null)).toList();
        }
        List<BrokerEntity> brokers = StreamSupport.stream(brokerRepository.findAllById(brokerIds).spliterator(), false)
                .toList();
        Map<Long, BrokerCode> brokerCodesById = mapper.toBrokerCodesById(brokers);
        Map<Long, String> brokerNamesById = mapper.toBrokerNamesById(brokers);
        return clients.stream()
                .map(client -> toView(client, brokerCodesById.get(client.getBrokerId()),
                        brokerNamesById.get(client.getBrokerId())))
                .toList();
    }

    public BrokerClientView create(long userId, BrokerClientRequest request) {
        long brokerId = resolveBrokerId(request.brokerCode());
        String encryptedApiKey = AesGcmCipher.encrypt(request.apiKey(), masterEncryptionKey);
        String encryptedApiSecret = AesGcmCipher.encrypt(request.apiSecret(), masterEncryptionKey);
        BrokerClientEntity entity = mapper.toEntity(
                userId, brokerId, request, encryptedApiKey, encryptedApiSecret, Instant.now());
        return toView(brokerClientRepository.save(entity));
    }

    public BrokerClientView update(long userId, long id, BrokerClientRequest request) {
        BrokerClientEntity entity = findOwned(userId, id);
        BigDecimal previousMaxMarginUtilizationPct = entity.getMaxMarginUtilizationPct();
        mapper.updateEntity(request, entity);
        applyResolvedAndEncryptedFields(entity, request.brokerCode(), request.apiKey(), request.apiSecret());
        entity.setUpdatedAt(Instant.now());
        BrokerClientEntity saved = brokerClientRepository.save(entity);
        reloadActiveBotsIfMarginChanged(previousMaxMarginUtilizationPct, saved);
        return toView(saved);
    }

    public BrokerClientView update(long userId, long id, BrokerClientUpdateRequest request) {
        BrokerClientEntity entity = findOwned(userId, id);
        BigDecimal previousMaxMarginUtilizationPct = entity.getMaxMarginUtilizationPct();
        mapper.updateEntity(request, entity);
        applyResolvedAndEncryptedFields(entity, request.brokerCode(), request.apiKey(), request.apiSecret());
        entity.setUpdatedAt(Instant.now());
        BrokerClientEntity saved = brokerClientRepository.save(entity);
        reloadActiveBotsIfMarginChanged(previousMaxMarginUtilizationPct, saved);
        return toView(saved);
    }

    public void delete(long userId, long id) {
        brokerClientRepository.delete(findOwned(userId, id));
    }

    @Transactional(readOnly = true)
    public EncryptedBrokerCredentialsView encryptedCredentials(long id) {
        BrokerClientEntity entity = brokerClientRepository.getRequiredById(id);
        BrokerCode code = brokerRepository.getRequiredById(entity.getBrokerId()).getCode();
        return mapper.toEncryptedCredentials(entity, code);
    }

    @Transactional(readOnly = true)
    public BrokerClientEntity findOwned(long userId, long id) {
        return brokerClientRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Broker client not found"));
    }

    private void applyResolvedAndEncryptedFields(BrokerClientEntity entity,
                                                 BrokerCode brokerCode,
                                                 String apiKey,
                                                 String apiSecret) {
        entity.setBrokerId(resolveBrokerId(brokerCode));
        if (apiKey != null && !apiKey.isBlank()) {
            entity.setEncryptedApiKey(AesGcmCipher.encrypt(apiKey, masterEncryptionKey));
        }
        if (apiSecret != null && !apiSecret.isBlank()) {
            entity.setEncryptedApiSecret(AesGcmCipher.encrypt(apiSecret, masterEncryptionKey));
        }
    }

    private void reloadActiveBotsIfMarginChanged(BigDecimal previous, BrokerClientEntity saved) {
        if (!hasMarginUtilizationChanged(previous, saved.getMaxMarginUtilizationPct())) {
            return;
        }
        for (AlgotradingEntity bot : algotradingRepository.findByBrokerClientIdAndStatus(
                saved.getId(), AlgotradingStatus.ACTIVE)) {
            eventPublisher.publishEvent(
                    new AlgotradingControlRequestedEvent(bot.getId(), BotControlCommand.RELOAD_PARAMS));
        }
    }

    private long resolveBrokerId(BrokerCode brokerCode) {
        return brokerRepository.findByCode(brokerCode)
                .orElseThrow(() -> new ResourceNotFoundException("Broker not found"))
                .getId();
    }

    private BrokerClientView toView(BrokerClientEntity entity) {
        BrokerEntity broker = brokerRepository.getRequiredById(entity.getBrokerId());
        return toView(entity, broker.getCode(), broker.getName());
    }

    private BrokerClientView toView(BrokerClientEntity entity, BrokerCode brokerCode, String brokerName) {
        return mapper.toView(entity, brokerCode, brokerName,
                suffix(AesGcmCipher.decrypt(entity.getEncryptedApiKey(), masterEncryptionKey)),
                suffix(AesGcmCipher.decrypt(entity.getEncryptedApiSecret(), masterEncryptionKey)));
    }

    private static String suffix(String value) {
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }

    private static boolean hasMarginUtilizationChanged(BigDecimal previous, BigDecimal current) {
        if (previous == null && current == null) {
            return false;
        }
        if (previous == null || current == null) {
            return true;
        }
        return previous.compareTo(current) != 0;
    }
}
