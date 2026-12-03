package rv.trading.strategy.engine.core.signal;

import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import rv.trading.strategy.contracts.dto.internal.AlgotradingRuntimeConfig;
import rv.trading.strategy.contracts.dto.internal.StrategyIndicatorConfig;
import rv.trading.strategy.contracts.enums.DirectionMode;
import rv.trading.strategy.contracts.enums.ExitMode;
import rv.trading.strategy.contracts.enums.IndicatorRole;
import rv.trading.strategy.contracts.enums.OrderSide;
import rv.trading.strategy.contracts.enums.PositionSide;
import rv.trading.strategy.contracts.enums.SignalType;
import rv.trading.strategy.engine.core.indicator.DirectionBitMask;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluation;
import rv.trading.strategy.engine.core.indicator.IndicatorEvaluator;
import rv.trading.strategy.engine.core.indicator.IndicatorRegistry;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
public final class SignalBitMaskEvaluator {

    public static final String SNAPSHOT_KEY_SEPARATOR = ".";

    private final IndicatorRegistry indicatorRegistry;

    public SignalBitMaskEvaluator(IndicatorRegistry indicatorRegistry) {
        this.indicatorRegistry = indicatorRegistry;
    }

    public SignalEvaluationResult evaluate(BarSeries series, AlgotradingRuntimeConfig config,
                                           SignalEvaluationContext context) {
        Map<Integer, List<StrategyIndicatorConfig>> groups = config.indicators().stream()
                .filter(indicator -> isDirectional(indicator.role()))
                .collect(Collectors.groupingBy(StrategyIndicatorConfig::conditionGroup));

        BitSet resolvedDirectionMask = DirectionBitMask.empty();
        Map<String, Object> indicatorSnapshot = new HashMap<>();
        for (List<StrategyIndicatorConfig> group : groups.values()) {
            BitSet groupMask = DirectionBitMask.of(true, true);
            for (StrategyIndicatorConfig indicator : group) {
                IndicatorEvaluator evaluator = indicatorRegistry.getEvaluator(indicator.indicatorCode().name());
                IndicatorEvaluation evaluation = evaluator.evaluate(series, indicator.role(), indicator.params());
                if (indicator.role() == IndicatorRole.FILTER && evaluation.directionMask().isEmpty()) {
                    groupMask.clear();
                } else {
                    groupMask.and(evaluation.directionMask());
                }
                evaluation.snapshot().forEach((key, value) ->
                        indicatorSnapshot.put(indicator.alias() + SNAPSHOT_KEY_SEPARATOR + key, value));
            }
            resolvedDirectionMask.or(groupMask);
        }

        if (DirectionBitMask.hasUp(resolvedDirectionMask) && DirectionBitMask.hasDown(resolvedDirectionMask)) {
            resolvedDirectionMask.clear();
        }

        return new SignalEvaluationResult(
                resolveActions(resolvedDirectionMask, config.directionMode(), config.exitMode(), context),
                resolvedDirectionMask,
                indicatorSnapshot
        );
    }

    private static List<SignalType> resolveActions(BitSet mask, DirectionMode directionMode, ExitMode exitMode,
                                                   SignalEvaluationContext context) {
        boolean up = DirectionBitMask.hasUp(mask);
        boolean down = DirectionBitMask.hasDown(mask);
        if (context.openPositionSide().isEmpty()) {
            return resolveFlatActions(up, down, directionMode, exitMode, context);
        }
        return resolvePositionActions(up, down, directionMode, exitMode, context.openPositionSide().orElseThrow());
    }

    private static List<SignalType> resolveFlatActions(boolean up, boolean down, DirectionMode directionMode,
                                                        ExitMode exitMode, SignalEvaluationContext context) {
        List<SignalType> actions = new ArrayList<>(2);
        if (canOpenLong(up, directionMode, exitMode, context.lastSignalDirection())) {
            actions.add(SignalType.BUY_OPEN);
        }
        if (canOpenShort(down, directionMode, exitMode, context.lastSignalDirection())) {
            actions.add(SignalType.SELL_OPEN);
        }
        return actions;
    }

    private static List<SignalType> resolvePositionActions(boolean up, boolean down, DirectionMode directionMode,
                                                            ExitMode exitMode, PositionSide positionSide) {
        if (exitMode == ExitMode.TRAILING_STOP) {
            return List.of();
        }
        if (positionSide == PositionSide.LONG && down) {
            return directionMode == DirectionMode.BOTH
                    ? List.of(SignalType.BUY_CLOSE, SignalType.SELL_OPEN)
                    : List.of(SignalType.BUY_CLOSE);
        }
        if (positionSide == PositionSide.SHORT && up) {
            return directionMode == DirectionMode.BOTH
                    ? List.of(SignalType.SELL_CLOSE, SignalType.BUY_OPEN)
                    : List.of(SignalType.SELL_CLOSE);
        }
        return List.of();
    }

    private static boolean canOpenLong(boolean hasUpSignal, DirectionMode directionMode, ExitMode exitMode,
                                       Optional<OrderSide> lastSignalDirection) {
        return hasUpSignal
                && directionMode != DirectionMode.SHORT_ONLY
                && allowsEntryDespiteDirectionMemory(exitMode, lastSignalDirection, OrderSide.BUY);
    }

    private static boolean canOpenShort(boolean hasDownSignal, DirectionMode directionMode, ExitMode exitMode,
                                        Optional<OrderSide> lastSignalDirection) {
        return hasDownSignal
                && directionMode != DirectionMode.LONG_ONLY
                && allowsEntryDespiteDirectionMemory(exitMode, lastSignalDirection, OrderSide.SELL);
    }

    private static boolean allowsEntryDespiteDirectionMemory(ExitMode exitMode,
                                                               Optional<OrderSide> lastSignalDirection,
                                                               OrderSide entrySide) {
        return exitMode != ExitMode.SIGNAL_MARKET
                || lastSignalDirection.filter(entrySide::equals).isEmpty();
    }

    private static boolean isDirectional(IndicatorRole role) {
        return role == IndicatorRole.TRIGGER || role == IndicatorRole.FILTER;
    }

}
