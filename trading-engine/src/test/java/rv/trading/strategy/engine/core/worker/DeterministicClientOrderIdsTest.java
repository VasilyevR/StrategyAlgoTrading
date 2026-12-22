package rv.trading.strategy.engine.core.worker;

import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.TimeframeCode;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class DeterministicClientOrderIdsTest {

    private static final long ALGOTRADING_ID = 42L;
    private static final long POSITION_ID = 108L;
    private static final Instant BAR_ONE = Instant.parse("2025-01-01T10:00:00Z");
    private static final Instant BAR_TWO = Instant.parse("2025-01-01T10:01:00Z");

    @Test
    void generatesDeterministicOpenClientOrderIdsWithinBybitLengthLimit() {
        String first = DeterministicClientOrderIds.openClientOrderId(
                ALGOTRADING_ID, TimeframeCode.M1, BAR_ONE, OrderSide.BUY);
        String retry = DeterministicClientOrderIds.openClientOrderId(
                ALGOTRADING_ID, TimeframeCode.M1, BAR_ONE, OrderSide.BUY);
        String nextBar = DeterministicClientOrderIds.openClientOrderId(
                ALGOTRADING_ID, TimeframeCode.M1, BAR_TWO, OrderSide.BUY);
        String oppositeSide = DeterministicClientOrderIds.openClientOrderId(
                ALGOTRADING_ID, TimeframeCode.M1, BAR_ONE, OrderSide.SELL);

        assertThat(first)
                .isEqualTo(retry)
                .isNotEqualTo(nextBar)
                .isNotEqualTo(oppositeSide)
                .startsWith(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX)
                .hasSize(34);
    }

    @Test
    void generatesDeterministicCloseAndStopClientOrderIdsWithinBybitLengthLimit() {
        String closeFirst = DeterministicClientOrderIds.closeClientOrderId(
                ALGOTRADING_ID, POSITION_ID, OrderSide.SELL);
        String closeRetry = DeterministicClientOrderIds.closeClientOrderId(
                ALGOTRADING_ID, POSITION_ID, OrderSide.SELL);
        String closeOtherPosition = DeterministicClientOrderIds.closeClientOrderId(
                ALGOTRADING_ID, POSITION_ID + 1, OrderSide.SELL);

        String stopFirst = DeterministicClientOrderIds.stopClientOrderId(ALGOTRADING_ID, POSITION_ID);
        String stopRetry = DeterministicClientOrderIds.stopClientOrderId(ALGOTRADING_ID, POSITION_ID);
        String stopOtherPosition = DeterministicClientOrderIds.stopClientOrderId(ALGOTRADING_ID, POSITION_ID + 1);

        assertThat(closeFirst)
                .isEqualTo(closeRetry)
                .isNotEqualTo(closeOtherPosition)
                .startsWith(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX)
                .hasSize(34);
        assertThat(stopFirst)
                .isEqualTo(stopRetry)
                .isNotEqualTo(stopOtherPosition)
                .startsWith(AlgotradingWorker.STOP_CLIENT_ORDER_PREFIX)
                .hasSize(32);
    }

    @Test
    void fallsBackToUniqueIdsWhenBarBeginTimeOrPositionIdIsMissing() {
        String openFallback = DeterministicClientOrderIds.openClientOrderId(
                ALGOTRADING_ID, TimeframeCode.M1, null, OrderSide.BUY);
        String closeFallback = DeterministicClientOrderIds.closeClientOrderId(
                ALGOTRADING_ID, null, OrderSide.SELL);
        String stopFallback = DeterministicClientOrderIds.stopClientOrderId(ALGOTRADING_ID, null);

        assertThat(openFallback).startsWith(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX).hasSize(34);
        assertThat(closeFallback).startsWith(AlgotradingWorker.MARKET_CLIENT_ORDER_PREFIX).hasSize(34);
        assertThat(stopFallback).startsWith(AlgotradingWorker.STOP_CLIENT_ORDER_PREFIX).hasSize(32);
    }
}
