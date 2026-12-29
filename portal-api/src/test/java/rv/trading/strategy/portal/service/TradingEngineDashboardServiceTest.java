package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.dto.dashboard.AccountMode;
import rv.trading.strategy.portal.dto.dashboard.BrokerOption;
import rv.trading.strategy.portal.dto.dashboard.CurrencyPnlSummary;
import rv.trading.strategy.portal.dto.dashboard.DashboardData;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentEntity;
import rv.trading.strategy.portal.persistence.entity.InstrumentPairEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentPairRepository;
import rv.trading.strategy.portal.persistence.repository.InstrumentRepository;
import rv.trading.strategy.portal.mapper.InstrumentPairMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradingEngineDashboardServiceTest {
    private static final long USER_ID = 17L;

    private static final long REAL_BYBIT_CLIENT_ID = 29L;

    private static final long REAL_IBKR_CLIENT_ID = 31L;

    private static final long DEMO_BITFINEX_CLIENT_ID = 37L;

    private static final long BYBIT_BROKER_ID = 1L;

    private static final long IBKR_BROKER_ID = 2L;

    private static final long BITFINEX_BROKER_ID = 3L;

    private static final long ALGOTRADING_ID = 41L;

    private static final long BTC_USDT_PAIR_ID = 101L;

    private static final long DOGE_USDT_PAIR_ID = 102L;

    private static final long AAPL_USD_PAIR_ID = 103L;

    private static final long USDT_INSTRUMENT_ID = 201L;

    private static final long USD_INSTRUMENT_ID = 202L;

    private static final int PAGE = 2;

    private static final int SIZE = 20;

    @Mock
    private TradingEngineClient tradingEngineClient;

    @Mock
    private BrokerClientRepository brokerClientRepository;

    @Mock
    private BrokerRepository brokerRepository;

    @Mock
    private AlgotradingRepository algotradingRepository;

    @Mock
    private InstrumentPairRepository instrumentPairRepository;

    @Mock
    private InstrumentRepository instrumentRepository;

    private TradingEngineDashboardService service;

    @BeforeEach
    void setUp() {
        service = new TradingEngineDashboardService(tradingEngineClient, brokerClientRepository,
                brokerRepository, algotradingRepository, instrumentPairRepository,
                Mappers.getMapper(InstrumentPairMapper.class), instrumentRepository);
    }

    @Test
    void defaultsToRealWhenRealAccountExistsAndNeverMixesDemoClients() {
        BrokerClientEntity realClient = client(REAL_BYBIT_CLIENT_ID, BYBIT_BROKER_ID, "Live Bybit", false);
        BrokerClientEntity demoClient = client(DEMO_BITFINEX_CLIENT_ID, BITFINEX_BROKER_ID, "Paper Bitfinex", true);
        BrokerEntity bybit = broker(BYBIT_BROKER_ID, BrokerCode.BYBIT, "Bybit");
        BrokerEntity bitfinex = broker(BITFINEX_BROKER_ID, BrokerCode.BITFINEX, "Bitfinex");

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(realClient, demoClient));
        when(brokerRepository.findAllById(Set.of(BYBIT_BROKER_ID, BITFINEX_BROKER_ID)))
                .thenReturn(List.of(bybit, bitfinex));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of());
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of());
        when(tradingEngineClient.orders(List.of(REAL_BYBIT_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<>(List.of(), 0, SIZE, 0, 0));

        DashboardData result =
                service.dashboard(USER_ID, null, 0, SIZE, null, null);

        assertThat(result.activeMode()).isEqualTo(AccountMode.REAL);
        assertThat(result.hasRealAccounts()).isTrue();
        assertThat(result.hasDemoAccounts()).isTrue();
        assertThat(result.clientIds()).containsExactly(REAL_BYBIT_CLIENT_ID);
        assertThat(result.availableBrokers()).containsExactly(new BrokerOption(BrokerCode.BYBIT, "Bybit"));
        assertThat(result.selectedBroker()).isNull();
        assertThat(result.accountLabels().get(REAL_BYBIT_CLIENT_ID).brokerName()).isEqualTo("Bybit");
        assertThat(result.accountLabels().get(REAL_BYBIT_CLIENT_ID).label()).isEqualTo("Live Bybit");
    }

    @Test
    void defaultsToDemoWhenOnlyPaperAccountsExist() {
        BrokerClientEntity demoClient = client(DEMO_BITFINEX_CLIENT_ID, BITFINEX_BROKER_ID, "Paper Bitfinex", true);
        BrokerEntity bitfinex = broker(BITFINEX_BROKER_ID, BrokerCode.BITFINEX, "Bitfinex");

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(demoClient));
        when(brokerRepository.findAllById(Set.of(BITFINEX_BROKER_ID))).thenReturn(List.of(bitfinex));
        when(tradingEngineClient.positions(List.of(DEMO_BITFINEX_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of());
        when(tradingEngineClient.positions(List.of(DEMO_BITFINEX_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of());
        when(tradingEngineClient.orders(List.of(DEMO_BITFINEX_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<>(List.of(), 0, SIZE, 0, 0));

        DashboardData result =
                service.dashboard(USER_ID, null, 0, SIZE, null, null);

        assertThat(result.activeMode()).isEqualTo(AccountMode.DEMO);
        assertThat(result.hasRealAccounts()).isFalse();
        assertThat(result.hasDemoAccounts()).isTrue();
        assertThat(result.clientIds()).containsExactly(DEMO_BITFINEX_CLIENT_ID);
    }

    @Test
    void filtersByBrokerAndResetsUnavailableBrokerOnModeSwitch() {
        BrokerClientEntity realBybit = client(REAL_BYBIT_CLIENT_ID, BYBIT_BROKER_ID, "Live Bybit", false);
        BrokerClientEntity realIbkr = client(REAL_IBKR_CLIENT_ID, IBKR_BROKER_ID, "Live IBKR", false);
        BrokerClientEntity demoBitfinex = client(DEMO_BITFINEX_CLIENT_ID, BITFINEX_BROKER_ID, "Paper Bitfinex", true);
        BrokerEntity bybit = broker(BYBIT_BROKER_ID, BrokerCode.BYBIT, "Bybit");
        BrokerEntity ibkr = broker(IBKR_BROKER_ID, BrokerCode.IBKR, "Interactive Brokers");
        BrokerEntity bitfinex = broker(BITFINEX_BROKER_ID, BrokerCode.BITFINEX, "Bitfinex");

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(realBybit, realIbkr, demoBitfinex));
        when(brokerRepository.findAllById(Set.of(BYBIT_BROKER_ID, IBKR_BROKER_ID, BITFINEX_BROKER_ID)))
                .thenReturn(List.of(bybit, ibkr, bitfinex));
        when(tradingEngineClient.positions(List.of(REAL_IBKR_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of());
        when(tradingEngineClient.positions(List.of(REAL_IBKR_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of());
        when(tradingEngineClient.orders(List.of(REAL_IBKR_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<>(List.of(), 0, SIZE, 0, 0));

        DashboardData filtered =
                service.dashboard(USER_ID, null, 0, SIZE, AccountMode.REAL, BrokerCode.IBKR);

        assertThat(filtered.selectedBroker()).isEqualTo(BrokerCode.IBKR);
        assertThat(filtered.clientIds()).containsExactly(REAL_IBKR_CLIENT_ID);
        assertThat(filtered.availableBrokers()).containsExactly(
                new BrokerOption(BrokerCode.BYBIT, "Bybit"),
                new BrokerOption(BrokerCode.IBKR, "Interactive Brokers"));

        when(tradingEngineClient.positions(List.of(DEMO_BITFINEX_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of());
        when(tradingEngineClient.positions(List.of(DEMO_BITFINEX_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of());
        when(tradingEngineClient.orders(List.of(DEMO_BITFINEX_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<>(List.of(), 0, SIZE, 0, 0));

        DashboardData switched =
                service.dashboard(USER_ID, null, 0, SIZE, AccountMode.DEMO, BrokerCode.IBKR);

        assertThat(switched.activeMode()).isEqualTo(AccountMode.DEMO);
        assertThat(switched.selectedBroker()).isNull();
        assertThat(switched.clientIds()).containsExactly(DEMO_BITFINEX_CLIENT_ID);
    }

    @Test
    void aggregatesDifferentPairsByResolvedQuoteCurrencyWhileKeepingUsdSeparate() {
        BrokerClientEntity realBybit = client(REAL_BYBIT_CLIENT_ID, BYBIT_BROKER_ID, "Live Bybit", false);
        BrokerClientEntity realIbkr = client(REAL_IBKR_CLIENT_ID, IBKR_BROKER_ID, "Live IBKR", false);
        BrokerEntity bybit = broker(BYBIT_BROKER_ID, BrokerCode.BYBIT, "Bybit");
        BrokerEntity ibkr = broker(IBKR_BROKER_ID, BrokerCode.IBKR, "Interactive Brokers");

        PositionView btcUsdt = closedPosition(1L, REAL_BYBIT_CLIENT_ID, BTC_USDT_PAIR_ID, "BTCUSDT", "25.50", "1.25");
        PositionView dogeUsdt = closedPosition(2L, REAL_BYBIT_CLIENT_ID, DOGE_USDT_PAIR_ID, "DOGEUSDT", "-5.00", "0.75");
        PositionView aaplUsd = closedPosition(3L, REAL_IBKR_CLIENT_ID, AAPL_USD_PAIR_ID, "AAPL", "100.00", "2.50");

        InstrumentPairEntity btcUsdtPair = pair(BTC_USDT_PAIR_ID, USDT_INSTRUMENT_ID);
        InstrumentPairEntity dogeUsdtPair = pair(DOGE_USDT_PAIR_ID, USDT_INSTRUMENT_ID);
        InstrumentPairEntity aaplUsdPair = pair(AAPL_USD_PAIR_ID, USD_INSTRUMENT_ID);
        InstrumentEntity usdt = instrument(USDT_INSTRUMENT_ID, "usdt");
        InstrumentEntity usd = instrument(USD_INSTRUMENT_ID, "USD");

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(realBybit, realIbkr));
        when(brokerRepository.findAllById(Set.of(BYBIT_BROKER_ID, IBKR_BROKER_ID)))
                .thenReturn(List.of(bybit, ibkr));
        when(instrumentPairRepository.findAllById(Set.of(BTC_USDT_PAIR_ID, DOGE_USDT_PAIR_ID, AAPL_USD_PAIR_ID)))
                .thenReturn(List.of(btcUsdtPair, dogeUsdtPair, aaplUsdPair));
        when(instrumentRepository.findAllById(Set.of(USDT_INSTRUMENT_ID, USD_INSTRUMENT_ID)))
                .thenReturn(List.of(usdt, usd));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID, REAL_IBKR_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of());
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID, REAL_IBKR_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of(btcUsdt, dogeUsdt, aaplUsd));
        when(tradingEngineClient.orders(List.of(REAL_BYBIT_CLIENT_ID, REAL_IBKR_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<OrderView>(List.of(), 0, SIZE, 0, 0));

        DashboardData result =
                service.dashboard(USER_ID, null, 0, SIZE, AccountMode.REAL, null);

        assertThat(result.pnlSummaries()).containsExactly(
                new CurrencyPnlSummary("USD", 1L, new BigDecimal("100.00"), new BigDecimal("2.50")),
                new CurrencyPnlSummary("USDT", 2L, new BigDecimal("20.50"), new BigDecimal("2.00")));
    }

    @Test
    void returnsEmptyDataWithoutCallingTradingEngineWhenSelectedModeHasNoAccounts() {
        BrokerClientEntity demoClient = client(DEMO_BITFINEX_CLIENT_ID, BITFINEX_BROKER_ID, "Paper Bitfinex", true);
        BrokerEntity bitfinex = broker(BITFINEX_BROKER_ID, BrokerCode.BITFINEX, "Bitfinex");

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(demoClient));
        when(brokerRepository.findAllById(Set.of(BITFINEX_BROKER_ID))).thenReturn(List.of(bitfinex));

        DashboardData result =
                service.dashboard(USER_ID, ALGOTRADING_ID, 0, SIZE, AccountMode.REAL, null);

        assertThat(result.activeMode()).isEqualTo(AccountMode.REAL);
        assertThat(result.hasRealAccounts()).isFalse();
        assertThat(result.hasDemoAccounts()).isTrue();
        assertThat(result.openPositions()).isEmpty();
        assertThat(result.closedPositions()).isEmpty();
        assertThat(result.orders().content()).isEmpty();
        assertThat(result.signals().content()).isEmpty();
        assertThat(result.selectedBotId()).isNull();
        assertThat(result.pnlSummaries()).isEmpty();
        assertThat(result.engineOffline()).isFalse();
        verifyNoInteractions(tradingEngineClient);
    }

    @Test
    void returnsEmptyDashboardDataWhenTradingEngineIsOffline() {
        BrokerClientEntity realClient = client(REAL_BYBIT_CLIENT_ID, BYBIT_BROKER_ID, "Live Bybit", false);
        BrokerEntity bybit = broker(BYBIT_BROKER_ID, BrokerCode.BYBIT, "Bybit");
        AlgotradingEntity algotrading = Instancio.create(AlgotradingEntity.class);
        algotrading.setBrokerClientId(REAL_BYBIT_CLIENT_ID);

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(realClient));
        when(brokerRepository.findAllById(Set.of(BYBIT_BROKER_ID))).thenReturn(List.of(bybit));
        when(algotradingRepository.findById(ALGOTRADING_ID)).thenReturn(Optional.of(algotrading));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.OPEN))
                .thenThrow(new RestClientException("Trading engine is offline"));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.CLOSED))
                .thenThrow(new RestClientException("Trading engine is offline"));
        when(tradingEngineClient.orders(List.of(REAL_BYBIT_CLIENT_ID), PAGE, SIZE))
                .thenThrow(new RestClientException("Trading engine is offline"));
        when(tradingEngineClient.signals(ALGOTRADING_ID, PAGE, SIZE))
                .thenThrow(new RestClientException("Trading engine is offline"));

        DashboardData result =
                service.dashboard(USER_ID, ALGOTRADING_ID, PAGE, SIZE, AccountMode.REAL, null);

        assertThat(result.openPositions()).isEmpty();
        assertThat(result.closedPositions()).isEmpty();
        assertThat(result.orders().content()).isEmpty();
        assertThat(result.orders().page()).isEqualTo(PAGE);
        assertThat(result.orders().size()).isEqualTo(SIZE);
        assertThat(result.signals().content()).isEmpty();
        assertThat(result.signals().page()).isEqualTo(PAGE);
        assertThat(result.signals().size()).isEqualTo(SIZE);
        assertThat(result.selectedBotId()).isEqualTo(ALGOTRADING_ID);
        assertThat(result.engineOffline()).isTrue();
    }

    @Test
    void resolvesDashboardPairLabelsWithOneBatchLookup() {
        BrokerClientEntity client = client(REAL_BYBIT_CLIENT_ID, BYBIT_BROKER_ID, "Live Bybit", false);
        BrokerEntity bybit = broker(BYBIT_BROKER_ID, BrokerCode.BYBIT, "Bybit");
        PositionView position = new PositionView(
                1L, REAL_BYBIT_CLIENT_ID, BTC_USDT_PAIR_ID, null,
                PositionSide.LONG, PositionStatus.OPEN, BigDecimal.ONE, BigDecimal.TEN,
                null, BigDecimal.ZERO, BigDecimal.ZERO, "USDT", 1L,
                Instant.parse("2026-12-15T10:00:00Z"), null);
        InstrumentPairEntity pair = pair(BTC_USDT_PAIR_ID, USDT_INSTRUMENT_ID);
        pair.setSymbol("BTCUSDT");
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(client));
        when(brokerRepository.findAllById(Set.of(BYBIT_BROKER_ID))).thenReturn(List.of(bybit));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of(position));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of());
        when(tradingEngineClient.orders(List.of(REAL_BYBIT_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<>(List.of(), 0, SIZE, 0, 0));
        when(instrumentPairRepository.findAllById(Set.of(BTC_USDT_PAIR_ID))).thenReturn(List.of(pair));

        DashboardData result = service.dashboard(USER_ID, null, 0, SIZE, AccountMode.REAL, null);

        assertThat(result.instrumentPairLabels()).containsEntry(BTC_USDT_PAIR_ID, "BTCUSDT");
        verify(instrumentPairRepository).findAllById(Set.of(BTC_USDT_PAIR_ID));
    }

    @Test
    void treatsBotOutsideFilteredClientIdsAsNullOnDashboard() {
        BrokerClientEntity realClient = client(REAL_BYBIT_CLIENT_ID, BYBIT_BROKER_ID, "Live Bybit", false);
        BrokerEntity bybit = broker(BYBIT_BROKER_ID, BrokerCode.BYBIT, "Bybit");
        AlgotradingEntity demoBot = Instancio.create(AlgotradingEntity.class);
        demoBot.setBrokerClientId(DEMO_BITFINEX_CLIENT_ID);

        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(realClient));
        when(brokerRepository.findAllById(Set.of(BYBIT_BROKER_ID))).thenReturn(List.of(bybit));
        when(algotradingRepository.findById(ALGOTRADING_ID)).thenReturn(Optional.of(demoBot));
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.OPEN))
                .thenReturn(List.of());
        when(tradingEngineClient.positions(List.of(REAL_BYBIT_CLIENT_ID), PositionStatus.CLOSED))
                .thenReturn(List.of());
        when(tradingEngineClient.orders(List.of(REAL_BYBIT_CLIENT_ID), 0, SIZE))
                .thenReturn(new PageResponse<>(List.of(), 0, SIZE, 0, 0));

        DashboardData result =
                service.dashboard(USER_ID, ALGOTRADING_ID, 0, SIZE, AccountMode.REAL, null);

        assertThat(result.selectedBotId()).isNull();
        assertThat(result.signals().content()).isEmpty();
    }

    private static BrokerClientEntity client(long id, long brokerId, String label, boolean paper) {
        BrokerClientEntity entity = Instancio.create(BrokerClientEntity.class);
        entity.setId(id);
        entity.setUserId(USER_ID);
        entity.setBrokerId(brokerId);
        entity.setLabel(label);
        entity.setPaper(paper);
        return entity;
    }

    private static BrokerEntity broker(long id, BrokerCode code, String name) {
        BrokerEntity entity = Instancio.create(BrokerEntity.class);
        entity.setId(id);
        entity.setCode(code);
        entity.setName(name);
        return entity;
    }

    private static InstrumentPairEntity pair(long id, long quoteInstrumentId) {
        InstrumentPairEntity entity = Instancio.create(InstrumentPairEntity.class);
        entity.setId(id);
        entity.setQuoteInstrumentId(quoteInstrumentId);
        return entity;
    }

    private static InstrumentEntity instrument(long id, String symbol) {
        InstrumentEntity entity = Instancio.create(InstrumentEntity.class);
        entity.setId(id);
        entity.setSymbol(symbol);
        return entity;
    }

    private static PositionView closedPosition(long id,
                                               long clientId,
                                               long pairId,
                                               String currency,
                                               String realizedPnl,
                                               String commission) {
        return new PositionView(
                id, clientId, pairId, 4L,
                PositionSide.LONG, PositionStatus.CLOSED,
                BigDecimal.ONE,
                new BigDecimal("100.00"),
                null,
                new BigDecimal(realizedPnl),
                new BigDecimal(commission),
                currency,
                1L,
                Instant.parse("2026-12-15T10:00:00Z"),
                Instant.parse("2026-12-15T11:00:00Z"));
    }
}
