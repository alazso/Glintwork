package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.STEVE;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;

/** The failures around the exchange of the blacksmith, with an exchange that a test answers. */
class BlacksmithForgeTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final String FIRST = "first*1";
    private static final String SECOND = "second*1";

    private final MemorySlots slots = new MemorySlots(36);
    private final List<String> errors = new ArrayList<>();
    private final List<BlacksmithNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private CompletableFuture<ExchangeResult> ending = new CompletableFuture<>();
    private @Nullable RuntimeException tellFailure;
    private final Map<String, BlacksmithPlan.Piece> pieces = Map.of(
        FIRST, BlacksmithFixtures.sword(state("viper", 1)), SECOND, BlacksmithFixtures.sword(state("rekt", 1)));
    private final BlacksmithForge<String> forge = new BlacksmithForge<>(pieces::get, (first, plan) -> "made*1",
        BlacksmithFixtures.eligibility(() -> new EnchantSettings(10, 10, false, false, false)),
        () -> BlacksmithFixtures.ENCHANTMENTS, () -> BlacksmithFixtures.PRICES, () -> true, exchange -> ending, guard,
        (player, notice) -> {
            notices.add(notice);
            if (tellFailure != null) {
                throw tellFailure;
            }
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private boolean confirm() {
        slots.set(3, FIRST);
        slots.set(4, SECOND);
        BlacksmithSelection<String> selection = BlacksmithSelection.<String>empty().click(3, FIRST).click(4, SECOND);
        return forge.confirm(new BlacksmithForge.Smith<>(PLAYER, "Steve", STEVE, slots), selection,
            forge.plan(FIRST, SECOND, STEVE));
    }

    @Test
    void theHoldLastsUntilTheExchangeEnds() {
        assertThat(confirm()).isTrue();
        assertThat(guard.held(PLAYER)).isTrue();
        assertThat(confirm()).isFalse();

        ending.completeExceptionally(new IllegalStateException("lost"));

        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).containsExactly("blacksmith:exchange");
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly("exchange.refused.error");
    }

    @Test
    void aResultTheNoticeCannotReadEndsWithAnError() {
        ending = CompletableFuture.completedFuture(null);

        assertThat(confirm()).isTrue();

        assertThat(errors).containsExactly("blacksmith:notice");
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly("exchange.refused.error");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aNoticeThatCannotBeHandedOverStillReleasesThePlayer() {
        tellFailure = new IllegalStateException("no thread");
        slots.set(3, FIRST);

        assertThat(forge.confirm(new BlacksmithForge.Smith<>(PLAYER, "Steve", STEVE, slots),
            BlacksmithSelection.empty(), null)).isTrue();

        assertThat(errors).containsExactly("blacksmith:tell");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void theResultOfAPlanIsMadeFromTheFirstItem() {
        BlacksmithPlan plan = forge.plan(FIRST, SECOND, STEVE);

        assertThat(plan.state()).isEqualTo(state("viper", 1, "rekt", 1));
        assertThat(forge.result(FIRST, plan)).isEqualTo("made*1");
    }
}
