package rv.trading.strategy.portal.dto.dashboard;

public record EngineFetchResult<T>(
        T value,
        boolean offline
) {
}
