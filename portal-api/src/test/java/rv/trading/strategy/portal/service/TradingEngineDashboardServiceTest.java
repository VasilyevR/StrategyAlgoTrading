package rv.trading.strategy.portal.service;

import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClientException;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.portal.client.TradingEngineClient;
import rv.trading.strategy.portal.persistence.entity.AlgotradingEntity;
import rv.trading.strategy.portal.persistence.entity.BrokerClientEntity;
import rv.trading.strategy.portal.persistence.repository.AlgotradingRepository;
import rv.trading.strategy.portal.persistence.repository.BrokerClientRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradingEngineDashboardServiceTest {
    private static final long USER_ID = 17L;

    private static final long CLIENT_ID = 29L;

    private static final long ALGOTRADING_ID = 41L;

    private static final int PAGE = 2;

    private static final int SIZE = 20;

    @Mock
    private TradingEngineClient tradingEngineClient;

    @Mock
    private BrokerClientRepository brokerClientRepository;

    @Mock
    private AlgotradingRepository algotradingRepository;

    private TradingEngineDashboardService service;

    @BeforeEach
    void setUp() {
        service = new TradingEngineDashboardService(tradingEngineClient, brokerClientRepository,
                algotradingRepository);
    }

    @Test
    void returnsEmptyDashboardDataWhenTradingEngineIsOffline() {
        BrokerClientEntity client = Instancio.create(BrokerClientEntity.class);
        client.setId(CLIENT_ID);
        client.setUserId(USER_ID);
        AlgotradingEntity algotrading = Instancio.create(AlgotradingEntity.class);
        algotrading.setBrokerClientId(CLIENT_ID);
        when(brokerClientRepository.findByUserId(USER_ID)).thenReturn(List.of(client));
        when(algotradingRepository.findById(ALGOTRADING_ID)).thenReturn(Optional.of(algotrading));
        when(tradingEngineClient.positions(List.of(CLIENT_ID), PositionStatus.OPEN))
                .thenThrow(new RestClientException("Trading engine is offline"));
        when(tradingEngineClient.positions(List.of(CLIENT_ID), PositionStatus.CLOSED))
                .thenThrow(new RestClientException("Trading engine is offline"));
        when(tradingEngineClient.orders(List.of(CLIENT_ID), PAGE, SIZE))
                .thenThrow(new RestClientException("Trading engine is offline"));
        when(tradingEngineClient.signals(ALGOTRADING_ID, PAGE, SIZE))
                .thenThrow(new RestClientException("Trading engine is offline"));

        TradingEngineDashboardService.DashboardData result =
                service.dashboard(USER_ID, ALGOTRADING_ID, PAGE, SIZE);

        assertThat(result.openPositions()).isEmpty();
        assertThat(result.closedPositions()).isEmpty();
        assertThat(result.orders().content()).isEmpty();
        assertThat(result.orders().page()).isEqualTo(PAGE);
        assertThat(result.orders().size()).isEqualTo(SIZE);
        assertThat(result.signals().content()).isEmpty();
        assertThat(result.signals().page()).isEqualTo(PAGE);
        assertThat(result.signals().size()).isEqualTo(SIZE);
        assertThat(result.engineOffline()).isTrue();
    }
}
