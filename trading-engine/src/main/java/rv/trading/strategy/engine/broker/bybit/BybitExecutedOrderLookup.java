package rv.trading.strategy.engine.broker.bybit;

import rv.trading.strategy.engine.broker.DecryptedBrokerCredentials;
import tools.jackson.databind.JsonNode;

import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.CATEGORY_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_ID_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.ORDER_LINK_ID_PARAM;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.QUERY_EQUALS;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.QUERY_SEPARATOR;
import static rv.trading.strategy.engine.broker.bybit.BybitProtocolConstants.SYMBOL_PARAM;

final class BybitExecutedOrderLookup {

    private final BybitSignedHttpClient httpClient;
    private final BybitResponseHandler responseHandler;

    BybitExecutedOrderLookup(BybitSignedHttpClient httpClient, BybitResponseHandler responseHandler) {
        this.httpClient = httpClient;
        this.responseHandler = responseHandler;
    }

    JsonNode find(DecryptedBrokerCredentials credentials, String category, String symbol, String orderId) {
        return findByQueryParam(credentials, category, symbol, ORDER_ID_PARAM, orderId);
    }

    JsonNode findByOrderLinkId(DecryptedBrokerCredentials credentials,
                               String category,
                               String symbol,
                               String orderLinkId) {
        return findByQueryParam(credentials, category, symbol, ORDER_LINK_ID_PARAM, orderLinkId);
    }

    private JsonNode findByQueryParam(DecryptedBrokerCredentials credentials,
                                      String category,
                                      String symbol,
                                      String paramName,
                                      String paramValue) {
        String queryString = CATEGORY_PARAM + QUERY_EQUALS + category + QUERY_SEPARATOR
                + SYMBOL_PARAM + QUERY_EQUALS + symbol + QUERY_SEPARATOR
                + paramName + QUERY_EQUALS + paramValue;
        JsonNode realtimeResponse = httpClient.get(credentials, BybitV5Endpoint.REALTIME_ORDER, queryString);
        JsonNode realtimeOrder = responseHandler.firstListRow(realtimeResponse);
        if (realtimeOrder != null) {
            return realtimeOrder;
        }
        JsonNode historyResponse = httpClient.get(credentials, BybitV5Endpoint.HISTORY_ORDER, queryString);
        return responseHandler.firstListRow(historyResponse);
    }
}
