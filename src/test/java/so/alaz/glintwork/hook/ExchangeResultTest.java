package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.Map;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.Refusal.Reason;

class ExchangeResultTest {

    @Test
    void onlyTheTwoUnsettledOutcomesAreListed() {
        assertThat(ExchangeOutcome.values()).filteredOn(ExchangeOutcome::listed)
            .containsExactly(ExchangeOutcome.PAYMENT_UNKNOWN, ExchangeOutcome.NEEDS_REVIEW);
    }

    @Test
    void aRefusalNamesTheMessageOfItsReasonOrOfTheCaller() {
        assertThat(Refusal.of(Reason.CURRENCY_UNAVAILABLE).messageKey())
            .isEqualTo("exchange.refused.currency-unavailable");
        assertThat(Refusal.of(Reason.BALANCE, Map.of("amount", "4")).tags()).containsEntry("amount", "4");
        assertThat(Refusal.policy("policy.limit", Map.of("limit", "10")))
            .isEqualTo(new Refusal(Reason.POLICY, "policy.limit", Map.of("limit", "10")));
    }

    @Test
    void aResultNamesTheMessageOfItsOutcome() {
        Refusal slots = Refusal.of(Reason.SLOTS);

        assertThat(new ExchangeResult(ExchangeOutcome.REFUSED, slots, "", null, Map.of()).messageKey())
            .isEqualTo("exchange.refused.slots");
        assertThat(new ExchangeResult(ExchangeOutcome.REVERTED, slots, "", null, Map.of()).messageKey())
            .isEqualTo("exchange.reverted");
        assertThat(new ExchangeResult(ExchangeOutcome.PAYMENT_UNKNOWN, null, "", "ABC234", Map.of()).messageKey())
            .isEqualTo("exchange.payment-unknown");
        ExchangeResult success = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());
        assertThat(success.success()).isTrue();
        assertThatIllegalStateException().isThrownBy(success::messageKey);
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new ExchangeResult(ExchangeOutcome.REFUSED, null, "", null, Map.of()));
    }
}
