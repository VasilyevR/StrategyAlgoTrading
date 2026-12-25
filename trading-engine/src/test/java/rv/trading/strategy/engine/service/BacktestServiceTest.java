package rv.trading.strategy.engine.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.BacktestReport;
import rv.trading.strategy.contracts.dto.internal.BacktestRequest;
import rv.trading.strategy.contracts.enums.BacktestTickMode;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import rv.trading.strategy.engine.core.backtest.BacktestReportCacheService;
import rv.trading.strategy.engine.core.backtest.BacktestSimulationRunner;
import rv.trading.strategy.engine.core.port.credentials.BrokerCredentialsPort;
import rv.trading.strategy.engine.core.port.runtime.RuntimeConfigPort;
import rv.trading.strategy.engine.service.exception.ResourceNotFoundException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BacktestServiceTest {

    private static final long ALGOTRADING_ID = 42L;

    private static final long BROKER_CLIENT_ID = 7L;

    private static final String CACHE_KEY = "bt:report:42:deadbeef";

    @Mock
    private RuntimeConfigPort runtimeConfigPort;

    @Mock
    private BrokerCredentialsPort brokerCredentialsPort;

    @Mock
    private BacktestSimulationRunner simulationRunner;

    @Mock
    private BacktestReportCacheService reportCacheService;

    private BacktestService backtestService;

    @BeforeEach
    void setUp() {
        backtestService = new BacktestService(
                runtimeConfigPort,
                brokerCredentialsPort,
                simulationRunner,
                reportCacheService
        );
    }

    @Test
    void returnsCachedReportWithoutRunningSimulationOnCacheHit() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport cachedReport = report(true);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.of(cachedReport));

        BacktestReport result = backtestService.runBacktest(request);

        assertThat(result.cached()).isTrue();
        assertThat(result.algotradingId()).isEqualTo(cachedReport.algotradingId());
        verifyNoInteractions(simulationRunner);
    }

    @Test
    void runsSimulationAndStoresReportOnCacheMiss() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport freshReport = report(false);

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(request, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(request, config, BrokerCode.BYBIT, "linear")).willReturn(freshReport);

        BacktestReport result = backtestService.runBacktest(request);

        assertThat(result.cached()).isFalse();
        assertThat(result).isEqualTo(freshReport);
        verify(reportCacheService).storeReport(CACHE_KEY, freshReport);
    }

    @Test
    void throwsResourceNotFoundWhenAlgotradingConfigMissing() {
        BacktestRequest request = validRequest();
        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> backtestService.runBacktest(request))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(brokerCredentialsPort, simulationRunner, reportCacheService);
    }

    @Test
    void throwsResourceNotFoundWhenBrokerCredentialsMissing() {
        BacktestRequest request = validRequest();
        AlgotradingRuntimeConfig config = runtimeConfig();
        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> backtestService.runBacktest(request))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(simulationRunner, reportCacheService);
    }

    @Test
    void throwsIllegalArgumentWhenRequestFieldsInvalid() {
        Instant from = Instant.parse("2026-01-10T00:00:00Z");
        Instant to = Instant.parse("2026-01-01T00:00:00Z");

        assertThatThrownBy(() -> backtestService.runBacktest(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                0L, to, from, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, from, to, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, to.plusSeconds(86400L * 181), BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.TEN, new BigDecimal("-0.1"), BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.TEN, BigDecimal.ZERO, new BigDecimal("-0.1"), BacktestTickMode.OHLC_4_TICKS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> backtestService.runBacktest(new BacktestRequest(
                ALGOTRADING_ID, to, from, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enforcesPerTickModeMaxRangeDays() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        BacktestRequest minuteStreamTooLong = new BacktestRequest(
                ALGOTRADING_ID, from, from.plusSeconds(86400L * 36), BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.M1_STREAM
        );
        BacktestRequest ohlcAtLimit = new BacktestRequest(
                ALGOTRADING_ID, from, from.plusSeconds(86400L * 180), BigDecimal.TEN,
                BigDecimal.ZERO, BigDecimal.ZERO, BacktestTickMode.OHLC_4_TICKS
        );
        AlgotradingRuntimeConfig config = runtimeConfig();
        DecryptedBrokerCredentials credentials = credentials();
        BacktestReport report = report(false);

        assertThatThrownBy(() -> backtestService.runBacktest(minuteStreamTooLong))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("35");

        given(runtimeConfigPort.loadConfig(ALGOTRADING_ID)).willReturn(Optional.of(config));
        given(brokerCredentialsPort.loadCredentials(BROKER_CLIENT_ID)).willReturn(Optional.of(credentials));
        given(reportCacheService.buildCacheKey(ohlcAtLimit, config)).willReturn(CACHE_KEY);
        given(reportCacheService.findCachedReport(CACHE_KEY)).willReturn(Optional.empty());
        given(simulationRunner.run(ohlcAtLimit, config, BrokerCode.BYBIT, "linear")).willReturn(report);

        assertThat(backtestService.runBacktest(ohlcAtLimit)).isEqualTo(report);
    }

    private static BacktestRequest validRequest() {
        return new BacktestRequest(
                ALGOTRADING_ID,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-10T00:00:00Z"),
                new BigDecimal("10000"),
                new BigDecimal("0.1"),
                new BigDecimal("0.05"),
                BacktestTickMode.OHLC_4_TICKS
        );
    }

    private static AlgotradingRuntimeConfig runtimeConfig() {
        return Instancio.of(AlgotradingRuntimeConfig.class)
                .set(Select.field(AlgotradingRuntimeConfig.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(AlgotradingRuntimeConfig.class, "brokerClientId"), BROKER_CLIENT_ID)
                .create();
    }

    private static DecryptedBrokerCredentials credentials() {
        return new DecryptedBrokerCredentials(
                BROKER_CLIENT_ID,
                BrokerCode.BYBIT,
                "key",
                "secret",
                true,
                null,
                "linear"
        );
    }

    private static BacktestReport report(boolean cached) {
        return Instancio.of(BacktestReport.class)
                .set(Select.field(BacktestReport.class, "algotradingId"), ALGOTRADING_ID)
                .set(Select.field(BacktestReport.class, "cached"), cached)
                .set(Select.field(BacktestReport.class, "trades"), List.of())
                .set(Select.field(BacktestReport.class, "timeframeSummaries"), List.of())
                .set(Select.field(BacktestReport.class, "orchestratorSwitches"), List.of())
                .create();
    }
}
