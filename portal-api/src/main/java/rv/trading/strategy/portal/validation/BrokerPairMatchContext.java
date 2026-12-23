package rv.trading.strategy.portal.validation;

public record BrokerPairMatchContext(
        Long clientBrokerId,
        Long pairBrokerId
) {
}
