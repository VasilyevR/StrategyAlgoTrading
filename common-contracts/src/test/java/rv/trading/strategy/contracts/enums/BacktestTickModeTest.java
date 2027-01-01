package rv.trading.strategy.contracts.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BacktestTickModeTest {

    @Test
    void m1StreamSupports366DayRanges() {
        assertThat(BacktestTickMode.M1_STREAM.maxRangeDays()).isEqualTo(366);
    }
}
