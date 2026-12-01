package rv.trading.strategy.portal.service;

import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.dto.internal.OrderView;
import rv.trading.strategy.contracts.dto.internal.PageResponse;
import rv.trading.strategy.contracts.dto.internal.PositionView;
import rv.trading.strategy.contracts.dto.internal.SignalView;
import rv.trading.strategy.contracts.enums.PositionStatus;

import java.util.List;

@HttpExchange
public interface TradingEngineClient {
    @GetExchange(InternalApiPaths.POSITIONS)
    List<PositionView> positions(@RequestParam(InternalApiPaths.BROKER_CLIENT_IDS_PARAM) List<Long> brokerClientIds,
                                 @RequestParam(value = InternalApiPaths.STATUS_PARAM, required = false)
                                 PositionStatus status);

    @GetExchange(InternalApiPaths.ORDERS)
    PageResponse<OrderView> orders(@RequestParam(InternalApiPaths.BROKER_CLIENT_IDS_PARAM)
                                   List<Long> brokerClientIds,
                                   @RequestParam(InternalApiPaths.PAGE_PARAM) int page,
                                   @RequestParam(InternalApiPaths.SIZE_PARAM) int size);

    @GetExchange(InternalApiPaths.SIGNALS)
    PageResponse<SignalView> signals(@RequestParam(InternalApiPaths.ALGOTRADING_ID_PARAM) long algotradingId,
                                     @RequestParam(InternalApiPaths.PAGE_PARAM) int page,
                                     @RequestParam(InternalApiPaths.SIZE_PARAM) int size);
}
