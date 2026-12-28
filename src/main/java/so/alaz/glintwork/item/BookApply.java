package so.alaz.glintwork.item;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.item.Verdict.Reason;

/** Decides what dropping one book on one item does. Changes nothing itself. */
public final class BookApply {

    private BookApply() {
    }

    /** What an application does. */
    public enum Kind {
        /** The book does not concern the item, and the click stays an ordinary click. */
        PASS,
        /** Nothing changes and nothing is used up. */
        REFUSED,
        /** The item gained the enchantment. */
        ADDED,
        /** The enchantment on the item rose to the level of the book. */
        UPGRADED,
        /** The book is used up and the item keeps what it has, less one place when the settings say so. */
        FAILED,
        /**
         * The item lost its white-scroll protection in place of being destroyed, or of losing the enchantment a
         * raise was for.
         */
        PROTECTED,
        /** The item kept everything but the enchantment the book was to raise. */
        ENCHANT_LOST,
        /** The item is gone. */
        DESTROYED,
        /** A plugin cancelled the change: nothing changes, nothing is used up and nothing is told. */
        CANCELLED
    }

    /**
     * The decision.
     *
     * @param kind what happens
     * @param next the state of the item afterwards; {@code null} when the item is gone, and the state it had for
     *     {@link Kind#PASS} and {@link Kind#REFUSED}
     * @param message the key of the message for the player, or {@code null} for {@link Kind#PASS} and
     *     {@link Kind#CANCELLED}
     * @param details the values the message names
     */
    public record Plan(Kind kind, @Nullable ItemState next, @Nullable String message, Map<String, String> details) {

        /** Whether the book is used up. */
        public boolean consumesBook() {
            return kind != Kind.PASS && kind != Kind.REFUSED && kind != Kind.CANCELLED;
        }
    }

    /**
     * What one application does.
     *
     * @param book the book
     * @param bookAmount the size of the stack of the book
     * @param state what the item holds
     * @param itemAmount the size of the stack of the item
     * @param verdict what the policy says about the enchantment of the book at its level on the item
     * @param creative whether the player is in creative mode
     * @param settings the book rules. While their chances are off, a book that nothing refuses succeeds
     * @param roll gives a number from 0 inclusive to 100 exclusive; asked once, and only when nothing refuses and
     *     the chances of {@code settings} are on
     * @param free gives the places of the limit the item of a state has free for the applicant; asked only when a
     *     fail takes a place, with the state after it
     */
    public static Plan plan(Book book, int bookAmount, ItemState state, int itemAmount, Verdict verdict,
                            boolean creative, BookSettings settings, DoubleSupplier roll,
                            ToIntFunction<ItemState> free) {
        Map<String, String> details = new LinkedHashMap<>(verdict.details());
        details.put("enchantment", book.enchantment());
        details.put("level", Integer.toString(book.level()));
        Reason reason = verdict.reason();
        if (reason == Reason.UNKNOWN || reason == Reason.DISABLED || reason == Reason.ITEM) {
            return new Plan(Kind.PASS, state, null, details);
        }
        if (bookAmount != 1) {
            return new Plan(Kind.REFUSED, state, "book.stacked-book", details);
        }
        if (itemAmount != 1) {
            return new Plan(Kind.REFUSED, state, "book.stacked-item", details);
        }
        if (creative && !settings.creative()) {
            return new Plan(Kind.REFUSED, state, "book.creative", details);
        }
        int held = state.level(book.enchantment());
        boolean upgrade = held > 0;
        if (upgrade && (!settings.upgrade() || held >= book.level())) {
            details.put("held", Integer.toString(held));
            return new Plan(Kind.REFUSED, state, "book.not-upgrade", details);
        }
        if (!verdict.allowed()) {
            return new Plan(Kind.REFUSED, state, verdict.messageKey(), details);
        }
        Book.Band band = settings.chances() ? book.band(roll.getAsDouble()) : Book.Band.SUCCESS;
        return switch (band) {
            case SUCCESS -> new Plan(upgrade ? Kind.UPGRADED : Kind.ADDED,
                state.with(book.enchantment(), book.level()), upgrade ? "book.upgraded" : "book.added", details);
            case FAIL -> {
                ItemState next = !upgrade && settings.failTakesSlot() ? state.withSlots(oneLess(state.slots())) : state;
                if (next.slots() >= state.slots()) {
                    yield new Plan(Kind.FAILED, next, "book.failed", details);
                }
                details.put("free", Integer.toString(free.applyAsInt(next)));
                yield new Plan(Kind.FAILED, next, "book.failed-slot", details);
            }
            case DESTROY -> {
                boolean enchantmentOnly = upgrade && settings.upgradeBreaksEnchantment();
                if (state.whiteScroll()) {
                    yield new Plan(Kind.PROTECTED, state.withWhiteScroll(false),
                        enchantmentOnly ? "book.protected-enchant" : "book.protected", details);
                }
                if (enchantmentOnly) {
                    yield new Plan(Kind.ENCHANT_LOST, state.without(book.enchantment()), "book.enchant-lost", details);
                }
                yield new Plan(Kind.DESTROYED, null, "book.destroyed", details);
            }
        };
    }

    /**
     * {@code plan} once the plugins on the server had their say; {@code stands} answers whether they let it stand.
     * A refused ADDED or UPGRADED becomes CANCELLED, which keeps the book and the item. A refused DESTROYED,
     * ENCHANT_LOST or PROTECTED, or a refused FAILED plan that takes a place of the limit ({@code next} holds fewer
     * places than {@code held}), becomes a FAILED plan that keeps {@code held}, with the message
     * {@code book.failed} and without the detail {@code free}: the book is used up and the item loses nothing. Every
     * other plan, a FAILED plan that keeps every place among them, is asked nothing.
     *
     * @param held the state of the item before the book
     * @return {@code plan} itself when it is not asked or {@code stands} lets it stand
     */
    static Plan heard(Plan plan, ItemState held, Predicate<Plan> stands) {
        boolean asked = switch (plan.kind()) {
            case ADDED, UPGRADED, DESTROYED, ENCHANT_LOST, PROTECTED -> true;
            case FAILED -> plan.next() != null && plan.next().slots() < held.slots();
            case PASS, REFUSED, CANCELLED -> false;
        };
        if (!asked || stands.test(plan)) {
            return plan;
        }
        Map<String, String> details = new LinkedHashMap<>(plan.details());
        if (plan.kind() == Kind.ADDED || plan.kind() == Kind.UPGRADED) {
            return new Plan(Kind.CANCELLED, held, null, details);
        }
        details.remove("free");
        return new Plan(Kind.FAILED, held, "book.failed", details);
    }

    /** {@code slots} less one, and never below the lowest value both item formats store. */
    private static int oneLess(int slots) {
        return (int) Math.max(-Integer.MAX_VALUE, slots - 1L);
    }
}
