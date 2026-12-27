package rv.trading.strategy.contracts.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BacktestTickModeTest {

    @Test
    void m1StreamSupports180DayRanges() {
        assertThat(BacktestTickMode.M1_STREAM.maxRangeDays()).isEqualTo(180);
    }
}
