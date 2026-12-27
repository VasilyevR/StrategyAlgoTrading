package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;
import rv.trading.strategy.contracts.dto.internal.BacktestJobView;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestJobStatus;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.dto.backtest.BacktestDefaultParameter;
import rv.trading.strategy.portal.dto.backtest.BacktestErrorMessage;
import rv.trading.strategy.portal.dto.backtest.BotBacktestContext;
import rv.trading.strategy.portal.dto.backtest.BotBacktestForm;
import rv.trading.strategy.portal.dto.backtest.BotBacktestResult;
import rv.trading.strategy.portal.dto.backtest.BrokerBacktestFee;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BotBacktestServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-06-15T14:37:52Z");

    private static final Instant EXPECTED_HOUR = Instant.parse("2026-06-15T14:00:00Z");

    private static final LocalDate DEFAULT_FROM_DATE = LocalDate.of(2026, 5, 16);

    private static final LocalDate DEFAULT_TO_DATE = LocalDate.of(2026, 6, 15);

    @Mock
    private AlgotradingRepository algotradingRepository;

    @Mock
    private BrokerClientRepository brokerClientRepository;

    @Mock
    private BrokerRepository brokerRepository;

    @Mock
    private InstrumentPairRepository instrumentPairRepository;

    @Mock
    private StrategyRepository strategyRepository;

    @Mock
    private TimeframeRepository timeframeRepository;

    @Mock
    private BotOrchestratorService botOrchestratorService;

    @Mock
    private TradingEngineClient tradingEngineClient;

    private BotBacktestService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        JsonMapper jsonMapper = JsonMapper.builder().build();
        service = new BotBacktestService(
                algotradingRepository,
                brokerClientRepository,
                brokerRepository,
                instrumentPairRepository,
                strategyRepository,
                timeframeRepository,
                botOrchestratorService,
                tradingEngineClient,
                clock,
                jsonMapper
        );
    }

    @Test
    void loadContextThrowsWhenBotNotOwnedByUser() {
        long userId = Instancio.create(Long.class);
        long botId = Instancio.create(Long.class);
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadContext(userId, botId))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(tradingEngineClient);
    }

    @Test
    void runBacktestThrowsWhenBotNotOwnedByUser() {
        long userId = Instancio.create(Long.class);
        long botId = Instancio.create(Long.class);
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.runBacktest(userId, botId, form))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(tradingEngineClient);
    }

    @Test
    void loadContextUsesBitfinexDefaultFeeRate() {
        long userId = 7L;
        long botId = 42L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        InstrumentPairEntity pair = Instancio.create(InstrumentPairEntity.class);
        StrategyEntity strategy = Instancio.create(StrategyEntity.class);
        BrokerEntity broker = Instancio.create(BrokerEntity.class);
        broker.setCode(BrokerCode.BITFINEX);
        TimeframeEntity timeframe = Instancio.create(TimeframeEntity.class);
        timeframe.setCode(TimeframeCode.M15);

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        when(instrumentPairRepository.getRequiredById(bot.getInstrumentPairId())).thenReturn(pair);
        when(strategyRepository.getRequiredById(bot.getStrategyId())).thenReturn(strategy);
        when(brokerRepository.getRequiredById(pair.getBrokerId())).thenReturn(broker);
        when(timeframeRepository.getRequiredById(bot.getTimeframeId())).thenReturn(timeframe);
        when(botOrchestratorService.findEnabledBotIds(List.of(botId))).thenReturn(Set.of(botId));

        BotBacktestContext context = service.loadContext(userId, botId);

        assertThat(context.botId()).isEqualTo(botId);
        assertThat(context.symbol()).isEqualTo(pair.getSymbol());
        assertThat(context.strategyName()).isEqualTo(strategy.getName());
        assertThat(context.brokerName()).isEqualTo(broker.getName());
        assertThat(context.timeframeCode()).isEqualTo(TimeframeCode.M15);
        assertThat(context.orchestrated()).isTrue();
        assertThat(context.defaultForm().fromDate()).isEqualTo(DEFAULT_FROM_DATE);
        assertThat(context.defaultForm().toDate()).isEqualTo(DEFAULT_TO_DATE);
        assertThat(context.defaultForm().initialBalance())
                .isEqualByComparingTo(BacktestDefaultParameter.INITIAL_BALANCE.value());
        assertThat(context.defaultForm().feeRatePercent())
                .isEqualByComparingTo(BrokerBacktestFee.BITFINEX.feeRatePercent());
        assertThat(context.defaultForm().slippagePercent())
                .isEqualByComparingTo(BacktestDefaultParameter.SLIPPAGE_PERCENT.value());
    }

    @Test
    void runBacktestConvertsDatesToUtcRangeAndClampsEndToNow() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("2500"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        BacktestReport report = Instancio.create(BacktestReport.class);

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        ArgumentCaptor<BacktestRequest> captor = ArgumentCaptor.forClass(BacktestRequest.class);
        BacktestJobView completedJob = new BacktestJobView(
                "job-cache-hit",
                botId,
                BacktestJobStatus.COMPLETED,
                report,
                null,
                FIXED_NOW,
                FIXED_NOW,
                100,
                "Completed"
        );
        when(tradingEngineClient.submitBacktest(captor.capture())).thenReturn(completedJob);

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        BacktestRequest sent = captor.getValue();
        assertThat(sent.algotradingId()).isEqualTo(botId);
        assertThat(sent.from()).isEqualTo(Instant.parse("2026-05-16T00:00:00Z"));
        assertThat(sent.to()).isEqualTo(EXPECTED_HOUR);
        assertThat(sent.initialBalance()).isEqualByComparingTo(form.initialBalance());
        assertThat(sent.feeRatePercent()).isEqualByComparingTo(form.feeRatePercent());
        assertThat(sent.slippagePercent()).isEqualByComparingTo(form.slippagePercent());
        assertThat(sent.tickMode()).isEqualTo(BacktestTickMode.M1_STREAM);
        assertThat(result.hasError()).isFalse();
        assertThat(result.isRunning()).isFalse();
        assertThat(result.report()).isEqualTo(report);
    }

    @Test
    void runBacktestReturnsRunningResultOnAsyncSubmission() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("2500"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        BacktestJobView runningJob = new BacktestJobView(
                "job-async-1",
                botId,
                BacktestJobStatus.RUNNING,
                null,
                null,
                FIXED_NOW,
                null,
                37,
                "Loading market data"
        );

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        ArgumentCaptor<BacktestRequest> captor = ArgumentCaptor.forClass(BacktestRequest.class);
        when(tradingEngineClient.submitBacktest(captor.capture())).thenReturn(runningJob);

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        assertThat(result.isRunning()).isTrue();
        assertThat(result.hasError()).isFalse();
        assertThat(result.report()).isNull();
        assertThat(result.pendingJobId()).isEqualTo("job-async-1");
        assertThat(result.progressPercent()).isEqualTo(37);
        assertThat(result.progressStage()).isEqualTo("Loading market data");
    }

    @Test
    void runBacktestReturnsErrorWhenSubmittedJobAlreadyFailed() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("2500"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        BacktestJobView failedJob = new BacktestJobView(
                "job-failed-1",
                botId,
                BacktestJobStatus.FAILED,
                null,
                "Insufficient history",
                FIXED_NOW,
                FIXED_NOW,
                40,
                "Loading market data"
        );

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        ArgumentCaptor<BacktestRequest> captor = ArgumentCaptor.forClass(BacktestRequest.class);
        when(tradingEngineClient.submitBacktest(captor.capture())).thenReturn(failedJob);

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        assertThat(result.hasError()).isTrue();
        assertThat(result.isRunning()).isFalse();
        assertThat(result.errorMessage()).isEqualTo("Insufficient history");
    }

    @Test
    void runBacktestAccepts180DaysAndRejects181Days() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                LocalDate.of(2025, 12, 18),
                LocalDate.of(2026, 6, 15),
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));

        when(tradingEngineClient.submitBacktest(org.mockito.ArgumentMatchers.any(BacktestRequest.class)))
                .thenReturn(new BacktestJobView("job-180-days", botId, BacktestJobStatus.RUNNING,
                        null, null, FIXED_NOW, null, 0, "Starting"));

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        assertThat(result.isRunning()).isTrue();

        BotBacktestForm tooLongForm = new BotBacktestForm(
                LocalDate.of(2025, 12, 17),
                LocalDate.of(2026, 6, 15),
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        BotBacktestResult tooLongResult = service.runBacktest(userId, botId, tooLongForm);

        assertThat(tooLongResult.hasError()).isTrue();
        assertThat(tooLongResult.errorMessage()).contains("180");
        verify(tradingEngineClient).submitBacktest(org.mockito.ArgumentMatchers.any(BacktestRequest.class));
    }

    @Test
    void runBacktestReturnsErrorWhenFromDateIsAfterToDate() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 5),
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        assertThat(result.hasError()).isTrue();
        assertThat(result.errorMessage()).contains("fromDate must not be after toDate");
        verifyNoInteractions(tradingEngineClient);
    }

    @Test
    void runBacktestReturnsErrorWhenToDateIsInFuture() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 16),
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        assertThat(result.hasError()).isTrue();
        assertThat(result.errorMessage()).contains("future");
        verifyNoInteractions(tradingEngineClient);
    }

    @Test
    void runBacktestMapsProblemDetailResponseExceptionToErrorResult() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );
        String body = "{\"status\":400,\"title\":\"Bad Request\",\"detail\":\"Not enough candle history\"}";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        RestClientResponseException exception = new RestClientResponseException(
                "400 Bad Request",
                HttpStatus.BAD_REQUEST.value(),
                "Bad Request",
                headers,
                body.getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8
        );

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        ArgumentCaptor<BacktestRequest> captor = ArgumentCaptor.forClass(BacktestRequest.class);
        when(tradingEngineClient.submitBacktest(captor.capture())).thenThrow(exception);

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        verify(tradingEngineClient).submitBacktest(captor.getValue());
        assertThat(result.hasError()).isTrue();
        assertThat(result.report()).isNull();
        assertThat(result.errorMessage()).isEqualTo("Not enough candle history");
    }

    @Test
    void runBacktestMapsRestClientExceptionToUnavailableErrorResult() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BotBacktestForm form = new BotBacktestForm(
                DEFAULT_FROM_DATE,
                DEFAULT_TO_DATE,
                new BigDecimal("1000"),
                new BigDecimal("0.055"),
                new BigDecimal("0.02")
        );

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        ArgumentCaptor<BacktestRequest> captor = ArgumentCaptor.forClass(BacktestRequest.class);
        when(tradingEngineClient.submitBacktest(captor.capture()))
                .thenThrow(new RestClientException("Connection refused"));

        BotBacktestResult result = service.runBacktest(userId, botId, form);

        assertThat(result.hasError()).isTrue();
        assertThat(result.report()).isNull();
        assertThat(result.errorMessage())
                .isEqualTo(BacktestErrorMessage.ENGINE_UNAVAILABLE.text());
    }

    @Test
    void pollBacktestJobMapsCompletedRunningAndFailedStates() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        BacktestReport report = Instancio.create(BacktestReport.class);

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));

        when(tradingEngineClient.getBacktestJob("job-run"))
                .thenReturn(new BacktestJobView("job-run", botId, BacktestJobStatus.RUNNING, null, null, FIXED_NOW, null,
                        63, "Simulating trades"));
        BotBacktestResult running = service.pollBacktestJob(userId, botId, "job-run");
        assertThat(running.isRunning()).isTrue();
        assertThat(running.pendingJobId()).isEqualTo("job-run");
        assertThat(running.progressPercent()).isEqualTo(63);
        assertThat(running.progressStage()).isEqualTo("Simulating trades");

        when(tradingEngineClient.getBacktestJob("job-ok"))
                .thenReturn(new BacktestJobView("job-ok", botId, BacktestJobStatus.COMPLETED, report, null, FIXED_NOW, FIXED_NOW,
                        100, "Completed"));
        BotBacktestResult completed = service.pollBacktestJob(userId, botId, "job-ok");
        assertThat(completed.isRunning()).isFalse();
        assertThat(completed.hasError()).isFalse();
        assertThat(completed.report()).isEqualTo(report);

        when(tradingEngineClient.getBacktestJob("job-fail"))
                .thenReturn(new BacktestJobView("job-fail", botId, BacktestJobStatus.FAILED, null, "Engine boom", FIXED_NOW, FIXED_NOW,
                        55, "Simulating trades"));
        BotBacktestResult failed = service.pollBacktestJob(userId, botId, "job-fail");
        assertThat(failed.hasError()).isTrue();
        assertThat(failed.errorMessage()).isEqualTo("Engine boom");
    }

    @Test
    void pollBacktestJobThrowsWhenJobBelongsToDifferentBot() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        when(tradingEngineClient.getBacktestJob("job-other-bot"))
                .thenReturn(new BacktestJobView("job-other-bot", 123L, BacktestJobStatus.RUNNING, null, null, FIXED_NOW, null,
                        0, "Starting"));

        assertThatThrownBy(() -> service.pollBacktestJob(userId, botId, "job-other-bot"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void pollBacktestJobMapsRestClientExceptionToUnavailableError() {
        long userId = 11L;
        long botId = 99L;
        AlgotradingEntity bot = Instancio.create(AlgotradingEntity.class);
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);

        when(algotradingRepository.getRequiredById(botId)).thenReturn(bot);
        when(brokerClientRepository.findByIdAndUserId(bot.getBrokerClientId(), userId))
                .thenReturn(Optional.of(client));
        when(tradingEngineClient.getBacktestJob("job-down"))
                .thenThrow(new RestClientException("Connection refused"));

        BotBacktestResult result = service.pollBacktestJob(userId, botId, "job-down");

        assertThat(result.hasError()).isTrue();
        assertThat(result.errorMessage()).isEqualTo(BacktestErrorMessage.ENGINE_UNAVAILABLE.text());
    }
}
