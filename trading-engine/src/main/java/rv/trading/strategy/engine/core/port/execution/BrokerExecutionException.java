package rv.trading.strategy.engine.core.port.execution;

public class BrokerExecutionException extends IllegalStateException {

    private final BrokerErrorReason reason;

    public BrokerExecutionException(BrokerErrorReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public BrokerErrorReason getReason() {
        return reason;
    }
}
