package rv.trading.strategy.engine.broker.bitfinex;

import org.junit.jupiter.api.Test;
import rv.trading.strategy.contracts.enums.OrderSide;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class BitfinexPriceFormatterTest {

    @Test
    void formatsPricesToFiveSignificantDigits() {
        assertThat(BitfinexPriceFormatter.format(new BigDecimal("47278.45"))).isEqualTo("47278");
        assertThat(BitfinexPriceFormatter.format(new BigDecimal("2456.789"))).isEqualTo("2456.8");
        assertThat(BitfinexPriceFormatter.format(new BigDecimal("0.123456"))).isEqualTo("0.12346");
    }

    @Test
    void appliesDirectionalRoundingForStopOrdersAndCapsScaleAtEight() {
        assertThat(BitfinexPriceFormatter.formatStopPrice(new BigDecimal("2456.79"), OrderSide.SELL))
                .isEqualTo("2456.7");
        assertThat(BitfinexPriceFormatter.formatStopPrice(new BigDecimal("2456.71"), OrderSide.BUY))
                .isEqualTo("2456.8");
        assertThat(BitfinexPriceFormatter.format(new BigDecimal("0.000001234567")))
                .isEqualTo("0.00000123");
    }
}
