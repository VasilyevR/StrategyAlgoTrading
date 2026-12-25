package rv.trading.strategy.portal.dto.backtest;

import rv.trading.strategy.contracts.enums.BrokerCode;

import java.math.BigDecimal;
import java.util.Arrays;

public enum BrokerBacktestFee {
    BYBIT(BrokerCode.BYBIT, new BigDecimal("0.055")),
    BITFINEX(BrokerCode.BITFINEX, new BigDecimal("0.20")),
    IBKR(BrokerCode.IBKR, new BigDecimal("0.05"));

    private final BrokerCode brokerCode;

    private final BigDecimal feeRatePercent;

    BrokerBacktestFee(BrokerCode brokerCode, BigDecimal feeRatePercent) {
        this.brokerCode = brokerCode;
        this.feeRatePercent = feeRatePercent;
    }

    public BrokerCode brokerCode() {
        return brokerCode;
    }

    public BigDecimal feeRatePercent() {
        return feeRatePercent;
    }

    public static BigDecimal defaultFeeRate(BrokerCode brokerCode) {
        return Arrays.stream(values())
                .filter(entry -> entry.brokerCode == brokerCode)
                .map(BrokerBacktestFee::feeRatePercent)
                .findFirst()
                .orElse(BYBIT.feeRatePercent);
    }
}
