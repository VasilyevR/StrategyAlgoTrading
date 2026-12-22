package rv.trading.strategy.engine.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import rv.trading.strategy.contracts.dto.internal.BotKellyRiskView;
import rv.trading.strategy.contracts.enums.PositionStatus;
import rv.trading.strategy.engine.persistence.entity.PositionEntity;
import rv.trading.strategy.engine.persistence.repository.PositionRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class KellyRiskService {

    private static final BigDecimal DEFAULT_RISK_PERCENT = new BigDecimal("1.0");

    private static final BigDecimal MIN_RISK_PERCENT = new BigDecimal("1.0");

    private static final BigDecimal MAX_RISK_PERCENT = new BigDecimal("4.0");

    private static final BigDecimal RISK_STEP = new BigDecimal("0.5");

    private static final BigDecimal KELLY_FRACTION = new BigDecimal("0.25");

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private static final BigDecimal ALL_WIN_RAW_KELLY = new BigDecimal("100.00");

    private static final int CALC_SCALE = 12;

    private final PositionRepository positionRepository;

    public KellyRiskService(PositionRepository positionRepository) {
        this.positionRepository = positionRepository;
    }

    public BotKellyRiskView calculateForBot(long algotradingId) {
        List<PositionEntity> closed = positionRepository.findByAlgotradingIdAndStatus(
                algotradingId, PositionStatus.CLOSED);

        int wins = 0;
        int losses = 0;
        BigDecimal totalWin = BigDecimal.ZERO;
        BigDecimal totalLoss = BigDecimal.ZERO;

        int totalClosed = 0;
        for (PositionEntity position : closed) {
            if (position.getQuantity() == null || position.getQuantity().signum() <= 0) {
                continue;
            }
            totalClosed++;
            BigDecimal netPnl = nonNullOrZero(position.getRealizedPnl());
            if (netPnl.signum() > 0) {
                wins++;
                totalWin = totalWin.add(netPnl);
            } else if (netPnl.signum() < 0) {
                losses++;
                totalLoss = totalLoss.add(netPnl.abs());
            }
        }

        if (totalClosed == 0) {
            return new BotKellyRiskView(
                    algotradingId,
                    0,
                    0,
                    BigDecimal.ZERO,
                    null,
                    BigDecimal.ZERO,
                    DEFAULT_RISK_PERCENT,
                    false,
                    false
            );
        }

        BigDecimal winRatePercent = BigDecimal.valueOf(wins)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(totalClosed), 2, RoundingMode.HALF_UP);

        if (wins == 0) {
            return new BotKellyRiskView(
                    algotradingId,
                    totalClosed,
                    0,
                    winRatePercent,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    DEFAULT_RISK_PERCENT,
                    true,
                    false
            );
        }

        if (losses == 0) {
            return new BotKellyRiskView(
                    algotradingId,
                    totalClosed,
                    wins,
                    winRatePercent,
                    null,
                    ALL_WIN_RAW_KELLY,
                    DEFAULT_RISK_PERCENT,
                    true,
                    true
            );
        }

        BigDecimal avgWin = totalWin.divide(BigDecimal.valueOf(wins), CALC_SCALE, RoundingMode.HALF_UP);
        BigDecimal avgLoss = totalLoss.divide(BigDecimal.valueOf(losses), CALC_SCALE, RoundingMode.HALF_UP);
        BigDecimal payoffRatio = avgWin.divide(avgLoss, CALC_SCALE, RoundingMode.HALF_UP);

        BigDecimal p = BigDecimal.valueOf(wins).divide(BigDecimal.valueOf(totalClosed), CALC_SCALE, RoundingMode.HALF_UP);
        BigDecimal q = BigDecimal.ONE.subtract(p);
        BigDecimal fullKelly = p.subtract(q.divide(payoffRatio, CALC_SCALE, RoundingMode.HALF_UP));
        BigDecimal rawKellyPercent = fullKelly.multiply(HUNDRED).setScale(2, RoundingMode.HALF_UP);

        if (fullKelly.signum() <= 0) {
            return new BotKellyRiskView(
                    algotradingId,
                    totalClosed,
                    wins,
                    winRatePercent,
                    payoffRatio.setScale(2, RoundingMode.HALF_UP),
                    rawKellyPercent,
                    DEFAULT_RISK_PERCENT,
                    true,
                    false
            );
        }

        BigDecimal recommended = snapAndClamp(fullKelly.multiply(HUNDRED).multiply(KELLY_FRACTION));
        return new BotKellyRiskView(
                algotradingId,
                totalClosed,
                wins,
                winRatePercent,
                payoffRatio.setScale(2, RoundingMode.HALF_UP),
                rawKellyPercent,
                recommended,
                true,
                true
        );
    }

    public List<Long> findBotIdsWithClosedPositions(Collection<Long> algotradingIds) {
        if (algotradingIds == null || algotradingIds.isEmpty()) {
            return List.of();
        }
        return positionRepository.findDistinctAlgotradingIdsByStatus(algotradingIds, PositionStatus.CLOSED);
    }

    private static BigDecimal snapAndClamp(BigDecimal fractionalPercent) {
        BigDecimal snapped = fractionalPercent
                .divide(RISK_STEP, 0, RoundingMode.HALF_UP)
                .multiply(RISK_STEP)
                .setScale(1, RoundingMode.HALF_UP);
        if (snapped.compareTo(MIN_RISK_PERCENT) < 0) {
            return MIN_RISK_PERCENT;
        }
        if (snapped.compareTo(MAX_RISK_PERCENT) > 0) {
            return MAX_RISK_PERCENT;
        }
        return snapped;
    }

    private static BigDecimal nonNullOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
