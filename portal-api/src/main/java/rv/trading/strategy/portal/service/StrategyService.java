package rv.trading.strategy.portal.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.validation.BusinessValidationChain;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.contracts.validation.BusinessViolation;
import rv.trading.strategy.portal.dto.request.StrategyFormRequest;
import rv.trading.strategy.portal.persistence.entity.IndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.IndicatorParameterEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyIndicatorEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyShareEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorParameterRepository;
import rv.trading.strategy.portal.persistence.repository.IndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyIndicatorRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyShareRepository;
import rv.trading.strategy.portal.dto.request.StrategyRequest;
import rv.trading.strategy.portal.dto.view.StrategyView;
import rv.trading.strategy.portal.mapper.PortalFormConstants;
import rv.trading.strategy.portal.mapper.StrategyMapper;
import rv.trading.strategy.portal.validation.PortalBusinessError;
import rv.trading.strategy.portal.validation.StrategyExitModeConstraint;
import rv.trading.strategy.portal.validation.StrategyExitModeUpdateContext;
import rv.trading.strategy.portal.validation.StrategyFormRowCountsConstraint;
import rv.trading.strategy.portal.validator.IndicatorParameterValidator;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@Transactional
public class StrategyService {
    private static final String NOT_FOUND = "Strategy not found";

    private final StrategyRepository strategyRepository;

    private final StrategyIndicatorRepository strategyIndicatorRepository;

    private final StrategyShareRepository strategyShareRepository;

    private final IndicatorRepository indicatorRepository;

    private final AlgotradingRepository algotradingRepository;

    private final IndicatorParameterRepository indicatorParameterRepository;

    private final IndicatorParameterValidator indicatorParameterValidator;

    private final StrategyMapper mapper;

    public StrategyService(StrategyRepository strategyRepository,
                           StrategyIndicatorRepository strategyIndicatorRepository,
                           StrategyShareRepository strategyShareRepository,
                           IndicatorRepository indicatorRepository,
                           AlgotradingRepository algotradingRepository,
                           IndicatorParameterRepository indicatorParameterRepository,
                           IndicatorParameterValidator indicatorParameterValidator,
                           StrategyMapper mapper) {
        this.strategyRepository = strategyRepository;
        this.strategyIndicatorRepository = strategyIndicatorRepository;
        this.strategyShareRepository = strategyShareRepository;
        this.indicatorRepository = indicatorRepository;
        this.algotradingRepository = algotradingRepository;
        this.indicatorParameterRepository = indicatorParameterRepository;
        this.indicatorParameterValidator = indicatorParameterValidator;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<StrategyView> list(long userId) {
        List<StrategyEntity> visible = new ArrayList<>(strategyRepository.findByUserId(userId));
        visible.addAll(strategyRepository.findByUserIdIsNull());
        Set<Long> visibleIds = new HashSet<>();
        visible.stream().map(StrategyEntity::getId).forEach(visibleIds::add);
        List<Long> sharedIds = strategyShareRepository.findByUserId(userId).stream()
                .map(StrategyShareEntity::getStrategyId)
                .filter(visibleIds::add)
                .toList();
        visible.addAll(strategyRepository.findAllById(sharedIds));
        return visible.stream().map(strategy -> view(strategy, userId,
                Objects.equals(strategy.getUserId(), userId))).toList();
    }

    public StrategyView createFromForm(long userId, StrategyFormRequest formRequest) {
        return create(userId, toStrategyRequest(formRequest));
    }

    public StrategyView updateFromForm(long userId, long strategyId, StrategyFormRequest formRequest) {
        return update(userId, strategyId, toStrategyRequest(formRequest));
    }

    public StrategyView create(long userId, StrategyRequest request) {
        StrategyEntity entity = mapper.toEntity(request);
        entity.setUserId(userId);
        entity.setCreatedAt(Instant.now());
        entity.setUpdatedAt(entity.getCreatedAt());
        StrategyEntity saved = strategyRepository.save(entity);
        saveIndicators(saved.getId(), request.indicators());
        return view(saved, userId, true);
    }

    public StrategyView update(long userId, long strategyId, StrategyRequest request) {
        StrategyEntity entity = findOwned(userId, strategyId);
        BusinessValidationChain.validate(
                new StrategyExitModeUpdateContext(strategyId, request.exitMode()),
                new StrategyExitModeConstraint(algotradingRepository)
        );
        mapper.updateEntity(request, entity);
        entity.setUpdatedAt(Instant.now());
        StrategyEntity saved = strategyRepository.save(entity);
        strategyIndicatorRepository.deleteAll(strategyIndicatorRepository.findByStrategyId(strategyId));
        strategyIndicatorRepository.flush();
        saveIndicators(saved.getId(), request.indicators());
        return view(saved, userId, true);
    }

    public void delete(long userId, long strategyId) {
        strategyRepository.delete(findOwned(userId, strategyId));
    }

    public StrategyView clone(long userId, long templateId, String name) {
        StrategyEntity template = findVisible(userId, templateId);
        boolean copyAllowed = isPublic(template) || strategyShareRepository
                .findByStrategyIdAndUserId(templateId, userId).map(StrategyShareEntity::isAllowCopy).orElse(false);
        if (!copyAllowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Strategy copy is not allowed");
        }
        StrategyEntity clone = new StrategyEntity();
        clone.setUserId(userId);
        clone.setName(name);
        clone.setDescription(template.getDescription());
        clone.setExitMode(template.getExitMode());
        clone.setCreatedAt(Instant.now());
        clone.setUpdatedAt(clone.getCreatedAt());
        clone = strategyRepository.save(clone);
        for (StrategyIndicatorEntity source : strategyIndicatorRepository.findByStrategyId(templateId)) {
            strategyIndicatorRepository.save(mapper.copyIndicatorEntity(clone.getId(), source));
        }
        return view(clone, userId, true);
    }

    public void share(long ownerId, long strategyId, long recipientId, boolean allowCopy) {
        findOwned(ownerId, strategyId);
        StrategyShareEntity share = strategyShareRepository.findByStrategyIdAndUserId(strategyId, recipientId)
                .orElseGet(StrategyShareEntity::new);
        share.setStrategyId(strategyId);
        share.setUserId(recipientId);
        share.setAllowCopy(allowCopy);
        share.setGrantedBy(ownerId);
        if (share.getCreatedAt() == null) {
            share.setCreatedAt(Instant.now());
        }
        strategyShareRepository.save(share);
    }

    public void unshare(long ownerId, long strategyId, long recipientId) {
        findOwned(ownerId, strategyId);
        strategyShareRepository.findByStrategyIdAndUserId(strategyId, recipientId)
                .ifPresent(strategyShareRepository::delete);
    }

    @Transactional(readOnly = true)
    public boolean canExecute(long userId, long strategyId) {
        StrategyEntity strategy = strategyRepository.findById(strategyId).orElse(null);
        return strategy != null && (isPublic(strategy) || Objects.equals(strategy.getUserId(), userId)
                || strategyShareRepository.findByStrategyIdAndUserId(strategyId, userId).isPresent());
    }

    @Transactional(readOnly = true)
    public StrategyEntity findVisibleByIdForRuntime(long strategyId) {
        return strategyRepository.findById(strategyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public StrategyEntity findVisible(long userId, long strategyId) {
        StrategyEntity strategy = strategyRepository.findById(strategyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
        if (!canExecute(userId, strategyId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND);
        }
        return strategy;
    }

    private StrategyRequest toStrategyRequest(StrategyFormRequest formRequest) {
        BusinessValidationChain.validate(formRequest, new StrategyFormRowCountsConstraint());
        List<Long> ids = formRequest.indicatorIds() == null ? List.of() : formRequest.indicatorIds();
        List<String> aliases = formRequest.aliases() == null ? List.of() : formRequest.aliases();
        List<IndicatorRole> roles = formRequest.roles() == null ? List.of() : formRequest.roles();
        List<Integer> groups = formRequest.conditionGroups() == null ? List.of() : formRequest.conditionGroups();
        Map<Long, Map<String, IndicatorParameterEntity>> parametersByIndicator = loadParametersByIndicator(ids);
        List<Map<String, Object>> validatedRowParams = new ArrayList<>(ids.size());
        for (int row = 0; row < ids.size(); row++) {
            Map<String, IndicatorParameterEntity> indicatorParameters =
                    parametersByIndicator.getOrDefault(ids.get(row), Map.of());
            validatedRowParams.add(parseAndValidateRowParameters(row, indicatorParameters, formRequest.form()));
        }
        List<StrategyRequest.IndicatorRequest> definitions = new ArrayList<>(ids.size());
        for (int row = 0; row < ids.size(); row++) {
            definitions.add(mapper.toIndicatorDefinition(
                    ids.get(row), aliases.get(row), roles.get(row), groups.get(row), validatedRowParams.get(row)));
        }
        return mapper.toStrategyRequest(
                formRequest.name(), formRequest.description(), formRequest.exitMode(), definitions);
    }

    private Map<Long, Map<String, IndicatorParameterEntity>> loadParametersByIndicator(List<Long> indicatorIds) {
        if (indicatorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<String, IndicatorParameterEntity>> byIndicator = new LinkedHashMap<>();
        for (IndicatorParameterEntity parameter : indicatorParameterRepository.findByIndicatorIdIn(indicatorIds)) {
            byIndicator.computeIfAbsent(parameter.getIndicatorId(), ignored -> new LinkedHashMap<>())
                    .put(parameter.getParamKey(), parameter);
        }
        return byIndicator;
    }

    private Map<String, Object> parseAndValidateRowParameters(
            int row,
            Map<String, IndicatorParameterEntity> parameters,
            MultiValueMap<String, String> form) {
        if (form == null || form.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> values = new LinkedHashMap<>();
        String prefix = PortalFormConstants.PARAMETER_PREFIX + row + PortalFormConstants.PARAMETER_ROW_DELIMITER;
        form.forEach((key, entries) -> {
            if (key.startsWith(prefix) && !entries.isEmpty()) {
                String parameterName = key.substring(prefix.length());
                IndicatorParameterEntity parameter = parameters.get(parameterName);
                if (parameter == null) {
                    throw new BusinessValidationException(new BusinessViolation(
                            PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER,
                            PortalBusinessError.UNKNOWN_INDICATOR_PARAMETER.messageTemplate().formatted(parameterName)
                    ));
                }
                values.put(parameterName, indicatorParameterValidator.validateAndParse(parameter, entries.getFirst()));
            }
        });
        return values;
    }

    private StrategyEntity findOwned(long userId, long strategyId) {
        StrategyEntity entity = strategyRepository.findById(strategyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, NOT_FOUND));
        if (!Objects.equals(entity.getUserId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "System and foreign strategies are read-only");
        }
        return entity;
    }

    private void saveIndicators(long strategyId, List<StrategyRequest.IndicatorRequest> definitions) {
        for (StrategyRequest.IndicatorRequest definition : definitions) {
            if (!indicatorRepository.existsById(definition.indicatorId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indicator not found");
            }
            StrategyIndicatorEntity entity = mapper.toIndicatorEntity(strategyId, definition);
            strategyIndicatorRepository.save(entity);
        }
    }

    private StrategyView view(StrategyEntity entity, long userId, boolean editable) {
        boolean copyAllowed = isPublic(entity) || Objects.equals(entity.getUserId(), userId)
                || strategyShareRepository.findByStrategyIdAndUserId(entity.getId(), userId)
                .map(StrategyShareEntity::isAllowCopy).orElse(false);
        List<StrategyView.IndicatorView> indicators = editable || isPublic(entity) || copyAllowed
                ? strategyIndicatorRepository.findByStrategyId(entity.getId()).stream()
                .map(this::toIndicatorView)
                .toList()
                : List.of();
        return mapper.toView(entity, editable, copyAllowed, indicators);
    }

    private StrategyView.IndicatorView toIndicatorView(StrategyIndicatorEntity indicator) {
        IndicatorEntity indicatorEntity = indicatorRepository.findById(indicator.getIndicatorId())
                .orElseThrow(() -> new IllegalStateException("Strategy indicator references an unknown indicator"));
        return mapper.toIndicatorView(indicator, indicatorEntity);
    }

    private static boolean isPublic(StrategyEntity strategy) {
        return strategy.getUserId() == null;
    }
}
