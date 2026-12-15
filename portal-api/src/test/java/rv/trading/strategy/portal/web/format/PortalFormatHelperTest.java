package rv.trading.strategy.portal.web.format;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PortalFormatHelperTest {

    private final PortalFormatHelper helper = new PortalFormatHelper();

    @Test
    void formatsQuantitiesWithoutTrailingZerosOrScientificNotation() {
        assertThat(helper.qty(null)).isEqualTo("—");
        assertThat(helper.qty(new BigDecimal("0.00000000"))).isEqualTo("0");
        assertThat(helper.qty(new BigDecimal("0.01000000"))).isEqualTo("0.01");
        assertThat(helper.qty(new BigDecimal("200.00000000"))).isEqualTo("200");
    }

    @Test
    void formatsPricesWithoutTrailingZerosOrScientificNotation() {
        assertThat(helper.price(null)).isEqualTo("—");
        assertThat(helper.price(new BigDecimal("0.00000000"))).isEqualTo("0");
        assertThat(helper.price(new BigDecimal("50000.12300000"))).isEqualTo("50000.123");
    }

    @Test
    void formatsPnlToFourDecimalsWithoutTrailingZerosOrScientificNotation() {
        assertThat(helper.pnl(null)).isEqualTo("0");
        assertThat(helper.pnl(new BigDecimal("0.00000000"))).isEqualTo("0");
        assertThat(helper.pnl(new BigDecimal("23.13080000"))).isEqualTo("23.1308");
        assertThat(helper.pnl(new BigDecimal("-4.38740000"))).isEqualTo("-4.3874");
        assertThat(helper.pnl(new BigDecimal("1.91554000"))).isEqualTo("1.9155");
    }

    @Test
    void formatsTimestampsInUtc() {
        assertThat(helper.timestamp(null)).isEqualTo("—");
        assertThat(helper.timestamp(Instant.parse("2026-12-15T13:21:45Z"))).isEqualTo("2026-12-15 13:21");
    }
}
