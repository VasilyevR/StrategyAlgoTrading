package rv.trading.strategy.engine.broker.bitfinex;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BitfinexClientOrderIdMapperTest {

    @Test
    void mapsClientOrderIdDeterministicallyToPositive45BitLong() {
        long first = BitfinexClientOrderIdMapper.toCid("ord-abc-123");
        long second = BitfinexClientOrderIdMapper.toCid("ord-abc-123");
        long different = BitfinexClientOrderIdMapper.toCid("ord-xyz-999");

        assertThat(first)
                .isEqualTo(second)
                .isBetween(1L, BitfinexClientOrderIdMapper.MAX_CID_MASK);
        assertThat(different)
                .isNotEqualTo(first)
                .isBetween(1L, BitfinexClientOrderIdMapper.MAX_CID_MASK);
    }
}
