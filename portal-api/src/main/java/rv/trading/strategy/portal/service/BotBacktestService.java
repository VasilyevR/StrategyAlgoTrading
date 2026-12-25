package rv.trading.strategy.portal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.dto.backtest.BacktestDefaultParameter;
import rv.trading.strategy.portal.dto.backtest.BacktestErrorMessage;
import rv.trading.strategy.portal.dto.backtest.BotBacktestContext;
import rv.trading.strategy.portal.dto.backtest.BotBacktestForm;
import rv.trading.strategy.portal.dto.backtest.BotBacktestResult;
import rv.trading.strategy.portal.dto.backtest.BrokerBacktestFee;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.entity.StrategyEntity;
import rv.trading.strategy.portal.persistence.entity.TimeframeEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.StrategyRepository;
import rv.trading.strategy.portal.persistence.repository.TimeframeRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class BotBacktestService {

    private final AlgotradingRepository algotradingRepository;

    private final BrokerClientRepository brokerClientRepository;

    private final BrokerRepository brokerRepository;

    private final InstrumentPairRepository instrumentPairRepository;

    private final StrategyRepository strategyRepository;

    private final TimeframeRepository timeframeRepository;

    private final BotOrchestratorService botOrchestratorService;

    private final TradingEngineClient tradingEngineClient;

    private final Clock clock;

    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public BotBacktestContext loadContext(long userId, long botId) {
        AlgotradingEntity bot = ensureOwnedBot(userId, botId);
        InstrumentPairEntity pair = instrumentPairRepository.getRequiredById(bot.getInstrumentPairId());
        StrategyEntity strategy = strategyRepository.getRequiredById(bot.getStrategyId());
        BrokerEntity broker = brokerRepository.getRequiredById(pair.getBrokerId());
        TimeframeEntity timeframe = timeframeRepository.getRequiredById(bot.getTimeframeId());
        boolean orchestrated = botOrchestratorService.findEnabledBotIds(List.of(botId)).contains(botId);

        BotBacktestForm defaultForm = new BotBacktestForm(
                BacktestDefaultParameter.PERIOD_DAYS.intValue(),
                BacktestDefaultParameter.INITIAL_BALANCE.value(),
                BrokerBacktestFee.defaultFeeRate(broker.getCode()),
                BacktestDefaultParameter.SLIPPAGE_PERCENT.value(),
                BacktestTickMode.M1_STREAM
        );

        return new BotBacktestContext(
                botId,
                pair.getSymbol(),
                strategy.getName(),
                broker.getName(),
                timeframe.getCode(),
                orchestrated,
                defaultForm
        );
    }

    public BotBacktestResult runBacktest(long userId, long botId, BotBacktestForm form) {
        ensureOwnedBot(userId, botId);
        int maxRangeDays = form.tickMode().maxRangeDays();
        if (form.periodDays() > maxRangeDays) {
            return new BotBacktestResult(
                    null,
                    "Invalid parameters: periodDays exceeds maximum of " + maxRangeDays + " days for " + form.tickMode(),
                    null
            );
        }

        Instant to = Instant.now(clock).truncatedTo(ChronoUnit.HOURS);
        Instant from = to.minus(Duration.ofDays(form.periodDays()));
        BacktestRequest request = new BacktestRequest(
                botId,
                from,
                to,
                form.initialBalance(),
                form.feeRatePercent(),
                form.slippagePercent(),
                form.tickMode()
        );

        try {
            BacktestJobView job = tradingEngineClient.submitBacktest(request);
            return mapJobToResult(job);
        } catch (RestClientResponseException exception) {
            String message = extractErrorDetail(exception);
            log.warn("Backtest request failed for bot {} with status {}: {}",
                    botId, exception.getStatusCode(), message);
            return new BotBacktestResult(null, message, null);
        } catch (RestClientException exception) {
            log.warn("Trading engine unavailable during backtest for bot {}: {}",
                    botId, exception.getMessage());
            return new BotBacktestResult(null, BacktestErrorMessage.ENGINE_UNAVAILABLE.text(), null);
        }
    }

    public BotBacktestResult pollBacktestJob(long userId, long botId, String jobId) {
        ensureOwnedBot(userId, botId);
        BacktestJobView job;
        try {
            job = tradingEngineClient.getBacktestJob(jobId);
        } catch (RestClientResponseException exception) {
            String message = extractErrorDetail(exception);
            log.warn("Backtest job poll failed for bot {} job {} with status {}: {}",
                    botId, jobId, exception.getStatusCode(), message);
            return new BotBacktestResult(null, message, null);
        } catch (RestClientException exception) {
            log.warn("Trading engine unavailable while polling backtest job {} for bot {}: {}",
                    jobId, botId, exception.getMessage());
            return new BotBacktestResult(null, BacktestErrorMessage.ENGINE_UNAVAILABLE.text(), null);
        }
        if (job == null) {
            return new BotBacktestResult(null, BacktestErrorMessage.UNEXPECTED_ENGINE_ERROR.text(), null);
        }
        if (job.algotradingId() != botId) {
            throw new ResourceNotFoundException("Backtest job not found: " + jobId);
        }
        return mapJobToResult(job);
    }

    private static BotBacktestResult mapJobToResult(BacktestJobView job) {
        if (job == null || job.status() == null) {
            return new BotBacktestResult(null, BacktestErrorMessage.UNEXPECTED_ENGINE_ERROR.text(), null);
        }
        if (job.status() == BacktestJobStatus.COMPLETED) {
            return new BotBacktestResult(job.report(), null, null);
        }
        if (job.status() == BacktestJobStatus.FAILED) {
            return new BotBacktestResult(null, nonBlankOrFallback(job.errorMessage()), null);
        }
        return new BotBacktestResult(null, null, job.jobId());
    }

    private static String nonBlankOrFallback(String message) {
        if (message != null && !message.isBlank()) {
            return message;
        }
        return BacktestErrorMessage.UNEXPECTED_ENGINE_ERROR.text();
    }

    private AlgotradingEntity ensureOwnedBot(long userId, long botId) {
        AlgotradingEntity bot = algotradingRepository.getRequiredById(botId);
        brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Algotrading not found: " + botId));
        return bot;
    }

    private String extractErrorDetail(RestClientResponseException exception) {
        try {
            ProblemDetail detail = exception.getResponseBodyAs(ProblemDetail.class);
            if (detail != null && detail.getDetail() != null && !detail.getDetail().isBlank()) {
                return detail.getDetail();
            }
        } catch (RuntimeException parseException) {
            log.debug("Could not parse ProblemDetail from backtest error response: {}", parseException.getMessage());
        }
        String jsonDetail = extractJsonDetail(exception.getResponseBodyAsString());
        if (jsonDetail != null) {
            return jsonDetail;
        }
        String statusText = exception.getStatusText();
        if (statusText != null && !statusText.isBlank()) {
            return statusText;
        }
        return BacktestErrorMessage.UNEXPECTED_ENGINE_ERROR.text();
    }

    private String extractJsonDetail(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode node = jsonMapper.readTree(responseBody);
            JsonNode detailNode = node.get(BacktestErrorMessage.PROBLEM_DETAIL_FIELD.text());
            if (detailNode != null && !detailNode.isNull() && !detailNode.asString().isBlank()) {
                return detailNode.asString();
            }
        } catch (RuntimeException parseException) {
            log.debug("Could not parse JSON error detail from backtest response: {}", parseException.getMessage());
        }
        return null;
    }
}
