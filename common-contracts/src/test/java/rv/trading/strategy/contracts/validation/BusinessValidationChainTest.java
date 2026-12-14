package rv.trading.strategy.contracts.validation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BusinessValidationChainTest {

    private enum TestError implements BusinessErrorCode {
        FIRST_FAILED("FIRST_FAILED", "First constraint failed"),
        SECOND_FAILED("SECOND_FAILED", "Value %d exceeds limit %d");

        private final String code;
        private final String messageTemplate;

        TestError(String code, String messageTemplate) {
            this.code = code;
            this.messageTemplate = messageTemplate;
        }

        @Override
        public String code() {
            return code;
        }

        @Override
        public String messageTemplate() {
            return messageTemplate;
        }
    }

    @Test
    void passesWhenAllConstraintsReturnEmpty() {
        assertThatCode(() -> BusinessValidationChain.validate(
                "ok",
                List.of(ctx -> Optional.empty(), ctx -> Optional.empty())
        )).doesNotThrowAnyException();
    }

    @Test
    void shortCircuitsOnFirstViolationAndFormatsMessage() {
        AtomicInteger secondCalls = new AtomicInteger();

        BusinessConstraint<Integer> first = value -> value > 10
                ? BusinessValidationChain.violation(TestError.SECOND_FAILED, value, 10)
                : Optional.empty();
        BusinessConstraint<Integer> second = value -> {
            secondCalls.incrementAndGet();
            return BusinessValidationChain.violation(TestError.FIRST_FAILED);
        };

        assertThatThrownBy(() -> BusinessValidationChain.validate(15, first, second))
                .isInstanceOf(IllegalStateException.class)
                .isInstanceOf(BusinessValidationException.class)
                .hasMessage("Value 15 exceeds limit 10")
                .extracting(ex -> ((BusinessValidationException) ex).getErrorCode())
                .isEqualTo("SECOND_FAILED");

        assertThat(secondCalls.get()).isZero();
    }
}
