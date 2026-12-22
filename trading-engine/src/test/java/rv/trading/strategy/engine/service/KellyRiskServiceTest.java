package rv.trading.strategy.engine.service;

import org.instancio.Instancio;
import org.instancio.Select;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.repository.PositionRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KellyRiskServiceTest {

    private static final long BOT_ID = 42L;

    @Mock
    private PositionRepository positionRepository;

    @InjectMocks
    private KellyRiskService service;

    @Test
    void returnsDefaultWhenNoClosedTrades() {
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(List.of());

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.algotradingId()).isEqualTo(BOT_ID);
        assertThat(view.closedTrades()).isZero();
        assertThat(view.winningTrades()).isZero();
        assertThat(view.winRatePercent()).isEqualByComparingTo("0");
        assertThat(view.payoffRatio()).isNull();
        assertThat(view.rawKellyPercent()).isEqualByComparingTo("0");
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("1.0");
        assertThat(view.hasPositions()).isFalse();
        assertThat(view.positiveExpectancy()).isFalse();
    }

    @Test
    void returnsDefaultWhenExpectancyIsNegativeAfterCommission() {
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(List.of(
                        closedPosition("-2", "12"),
                        closedPosition("-7", "1")
                ));

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.closedTrades()).isEqualTo(2);
        assertThat(view.winningTrades()).isZero();
        assertThat(view.winRatePercent()).isEqualByComparingTo("0.00");
        assertThat(view.payoffRatio()).isEqualByComparingTo("0");
        assertThat(view.rawKellyPercent()).isEqualByComparingTo("0");
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("1.0");
        assertThat(view.hasPositions()).isTrue();
        assertThat(view.positiveExpectancy()).isFalse();
    }

    @Test
    void returnsDefaultWhenAllTradesAreWins() {
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(List.of(
                        closedPosition("15", "2"),
                        closedPosition("25", "3")
                ));

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.closedTrades()).isEqualTo(2);
        assertThat(view.winningTrades()).isEqualTo(2);
        assertThat(view.winRatePercent()).isEqualByComparingTo("100.00");
        assertThat(view.payoffRatio()).isNull();
        assertThat(view.rawKellyPercent()).isEqualByComparingTo("100.00");
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("1.0");
        assertThat(view.hasPositions()).isTrue();
        assertThat(view.positiveExpectancy()).isTrue();
    }

    @Test
    void clampsQuarterKellyAtMaximumFourPercent() {
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(List.of(
                        closedPosition("20", "2"),
                        closedPosition("-10", "1")
                ));

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.winRatePercent()).isEqualByComparingTo("50.00");
        assertThat(view.payoffRatio()).isEqualByComparingTo("2.00");
        assertThat(view.rawKellyPercent()).isEqualByComparingTo("25.00");
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("4.0");
        assertThat(view.positiveExpectancy()).isTrue();
    }

    @Test
    void snapsQuarterKellyToNearestHalfPercent() {
        List<PositionEntity> closed = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            closed.add(closedPosition("15", "2"));
        }
        for (int i = 0; i < 11; i++) {
            closed.add(closedPosition("-10", "2"));
        }
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(closed);

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.closedTrades()).isEqualTo(20);
        assertThat(view.winningTrades()).isEqualTo(9);
        assertThat(view.winRatePercent()).isEqualByComparingTo("45.00");
        assertThat(view.payoffRatio()).isEqualByComparingTo("1.50");
        assertThat(view.rawKellyPercent()).isEqualByComparingTo("8.33");
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("2.0");
        assertThat(view.hasPositions()).isTrue();
        assertThat(view.positiveExpectancy()).isTrue();
    }

    @Test
    void returnsDefaultWhenBothWinsAndLossesExistWithNegativeExpectancy() {
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(List.of(
                        closedPosition("10", "0"),
                        closedPosition("-20", "0"),
                        closedPosition("-20", "0")
                ));

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.closedTrades()).isEqualTo(3);
        assertThat(view.winningTrades()).isEqualTo(1);
        assertThat(view.payoffRatio()).isEqualByComparingTo("0.50");
        assertThat(view.rawKellyPercent().signum()).isNegative();
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("1.0");
        assertThat(view.hasPositions()).isTrue();
        assertThat(view.positiveExpectancy()).isFalse();
    }

    @Test
    void clampsLowPositiveQuarterKellyUpToMinimumOnePercent() {
        when(positionRepository.findByAlgotradingIdAndStatus(BOT_ID, PositionStatus.CLOSED))
                .thenReturn(List.of(
                        closedPosition("11", "0"),
                        closedPosition("-10", "0")
                ));

        BotKellyRiskView view = service.calculateForBot(BOT_ID);

        assertThat(view.winRatePercent()).isEqualByComparingTo("50.00");
        assertThat(view.payoffRatio()).isEqualByComparingTo("1.10");
        assertThat(view.rawKellyPercent()).isEqualByComparingTo("4.55");
        assertThat(view.recommendedRiskPercent()).isEqualByComparingTo("1.0");
        assertThat(view.hasPositions()).isTrue();
        assertThat(view.positiveExpectancy()).isTrue();
    }

    private static PositionEntity closedPosition(String realizedPnl, String totalCommission) {
        return Instancio.of(PositionEntity.class)
                .set(Select.field(PositionEntity.class, "algotradingId"), BOT_ID)
                .set(Select.field(PositionEntity.class, "status"), PositionStatus.CLOSED)
                .set(Select.field(PositionEntity.class, "realizedPnl"), new BigDecimal(realizedPnl))
                .set(Select.field(PositionEntity.class, "totalCommission"), new BigDecimal(totalCommission))
                .create();
    }
}
