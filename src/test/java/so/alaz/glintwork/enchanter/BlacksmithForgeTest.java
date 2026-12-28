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
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemState;

/** The failures around the exchange of the blacksmith, with an exchange that a test answers. */
class BlacksmithForgeTest {

    private static final UUID PLAYER = new UUID(1, 2);
    private static final String FIRST = "first*1";
    private static final String SECOND = "second*1";
    private static final String BOOKS = "books*2";
    private static final String DIRT = "dirt*1";

    private final MemorySlots slots = new MemorySlots(36);
    private final List<String> errors = new ArrayList<>();
    private final List<BlacksmithNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private CompletableFuture<ExchangeResult> ending = new CompletableFuture<>();
    private @Nullable RuntimeException tellFailure;
    private final List<Exchange> exchanges = new ArrayList<>();
    private final Map<String, BlacksmithPlan.Piece> pieces = Map.of(
        FIRST, BlacksmithFixtures.sword(state("viper", 1)), SECOND, BlacksmithFixtures.sword(state("rekt", 1)),
        BOOKS, BlacksmithFixtures.books(new Book("viper", 1, 90, 5), 2),
        DIRT, new BlacksmithPlan.Piece(null, false, true, ItemState.EMPTY, "dirt", 0, 1, false));
    private final BlacksmithForge<String> forge = new BlacksmithForge<>(pieces::get, (first, plan) -> "made*1",
        BlacksmithFixtures.eligibility(() -> new EnchantSettings(10, 10, false, false, false)),
        () -> BlacksmithFixtures.ENCHANTMENTS, () -> BlacksmithFixtures.PRICES, () -> true, exchange -> {
            exchanges.add(exchange);
            return ending;
        }, guard,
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

    /** An approval that writes down what it is asked and answers {@code allows}. */
    private record Asked(List<String> questions, boolean allows) implements BlacksmithForge.Approval<String> {

        @Override
        public boolean allows(BlacksmithForge.Smith<String> smith, String first, BlacksmithPlan plan) {
            questions.add(smith.name() + " " + first + " " + plan.kind() + " " + plan.changes().size());
            return allows;
        }
    }

    @Test
    void aCancelledCombinationTakesNothingAndSaysSo() {
        Asked approval = new Asked(new ArrayList<>(), false);
        forge.approval(approval);

        assertThat(confirm()).isTrue();

        assertThat(approval.questions()).containsExactly("Steve first*1 ITEMS 1");
        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly(BlacksmithNotice.CANCELLED);
        assertThat(notices.getFirst().done()).isFalse();
        assertThat(notices.getFirst().selection()).isNotNull();
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(slots.get(3)).isEqualTo(FIRST);
        assertThat(slots.get(4)).isEqualTo(SECOND);
        assertThat(errors).isEmpty();

        forge.approval(new Asked(approval.questions(), true));

        assertThat(confirm()).isTrue();

        assertThat(exchanges).hasSize(1);
        assertThat(approval.questions()).hasSize(2);
    }

    @Test
    void theApprovalIsAskedOnlyForTwoItemsAndOnlyOnceThePlanIsTheOneShown() {
        Asked approval = new Asked(new ArrayList<>(), false);
        forge.approval(approval);
        BlacksmithForge.Smith<String> smith = new BlacksmithForge.Smith<>(PLAYER, "Steve", STEVE, slots);
        slots.set(3, FIRST);
        slots.set(4, DIRT);
        BlacksmithSelection<String> refused = BlacksmithSelection.<String>empty().click(3, FIRST).click(4, DIRT);

        assertThat(forge.confirm(smith, refused, forge.plan(refused, STEVE))).isTrue();

        slots.set(4, SECOND);
        BlacksmithSelection<String> changed = BlacksmithSelection.<String>empty().click(3, FIRST).click(4, SECOND);

        assertThat(forge.confirm(smith, changed, forge.plan(SECOND, FIRST, STEVE))).isTrue();

        slots.set(5, BOOKS);
        BlacksmithSelection<String> pair = BlacksmithSelection.<String>empty().click(5, BOOKS, forge.pairs(BOOKS));
        assertThat(pair.pair()).isTrue();

        assertThat(forge.confirm(smith, pair, forge.plan(pair, STEVE))).isTrue();

        assertThat(approval.questions()).isEmpty();
        assertThat(notices).extracting(BlacksmithNotice::key).hasSize(2).doesNotContain(BlacksmithNotice.CANCELLED)
            .contains(BlacksmithNotice.CHANGED);
        assertThat(exchanges).hasSize(1);
    }
}
