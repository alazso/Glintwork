package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Verdict;

/**
 * What the blacksmith makes of two items: the result, each change with its price, and each enchantment it leaves
 * out with the reason. Changes nothing itself.
 *
 * @param kind what the two items are to the blacksmith
 * @param message the key of the message that says why the items do not combine, or {@code null} when they do
 * @param details the values that message names, by placeholder
 * @param changes what changes on the first item, in the order of the second item's enchantments
 * @param refused the enchantments of the second item that do not go on the first, with the reason
 * @param book the book that results from two books, else {@code null}
 * @param state the state of the first item afterwards, for two items that combine, else {@code null}
 * @param total the sum of the prices of the changes
 * @param currency the id of the currency of the prices
 * @param lost what the second of two items that combine takes with it besides the enchantments that move, else
 *     {@link Lost#NONE}
 */
public record BlacksmithPlan(Kind kind, @Nullable String message, Map<String, String> details, List<Change> changes,
                             List<Refused> refused, @Nullable Book book, @Nullable ItemState state, long total,
                             String currency, Lost lost) {

    /** How many books of one stack two equal books are. */
    public static final int PAIR = 2;
    /** The key of the message for a selection of a stack of more than one item. */
    public static final String STACKED = "blacksmith.refused.stacked";
    /** The key of the message for an enchantment the first item holds while books may not raise one. */
    public static final String NOT_UPGRADE = "book.not-upgrade";
    /** The key of the message for a dust, a scroll, a lost book, a scrambler or another token that is no book. */
    public static final String TOKEN = "blacksmith.refused.token";
    /** The key of the message for a book and an item, or two items of different kinds. */
    public static final String NOT_A_PAIR = "blacksmith.refused.not-a-pair";
    /** The key of the message for two books that differ in enchantment or level. */
    public static final String DIFFERENT_BOOKS = "blacksmith.refused.different-books";
    /** The key of the message for two books of an enchantment that is unknown or switched off. */
    public static final String UNKNOWN = "blacksmith.refused.unknown-enchantment";
    /** The key of the message for two books at the highest level of their enchantment. */
    public static final String HIGHEST = "blacksmith.refused.highest-level";
    /** The key of the message for an item that holds data of a newer Glintwork. */
    public static final String UNREADABLE = "blacksmith.refused.unreadable";
    /** The key of the message for two items of which the first takes nothing from the second. */
    public static final String NOTHING = "blacksmith.refused.nothing";

    /** What two items are to the blacksmith. */
    public enum Kind {
        /** They do not combine. */
        REFUSED,
        /** Two equal books that make one book of the next level. */
        BOOKS,
        /** Two items of one kind whose enchantments merge on the first. */
        ITEMS
    }

    /**
     * One selected item as the blacksmith reads it.
     *
     * @param book the book the item is, or {@code null} for an item that is no book
     * @param token whether the item is a dust, lost book, scroll, scrambler or other token that is no book
     * @param writable whether Glintwork may write the item: false for data of a newer Glintwork
     * @param state what Glintwork reads on the item
     * @param material the id of the item, such as {@code diamond_sword}
     * @param vanilla the number of vanilla enchantments on the item
     * @param amount the size of the stack
     * @param named whether the item has a custom name
     */
    public record Piece(@Nullable Book book, boolean token, boolean writable, ItemState state, String material,
                        int vanilla, int amount, boolean named) {
    }

    /**
     * What the second item takes with it when two items combine, besides the enchantments that move to the first.
     *
     * @param vanilla the number of its vanilla enchantments
     * @param whiteScroll whether a white scroll protects it
     * @param crystal whether a protection crystal protects it
     * @param slots its slot adjustment, 0 for none
     * @param named whether it has a custom name
     */
    public record Lost(int vanilla, boolean whiteScroll, boolean crystal, int slots, boolean named) {

        /** Nothing is lost. */
        public static final Lost NONE = new Lost(0, false, false, 0, false);

        /** What {@code piece} takes with it when it is used up. */
        public static Lost of(Piece piece) {
            ItemState state = piece.state();
            return new Lost(piece.vanilla(), state.whiteScroll(), state.crystal(), state.slots(), piece.named());
        }

        /** Whether anything is lost. */
        public boolean any() {
            return !equals(NONE);
        }
    }

    /**
     * One change on the first item.
     *
     * @param enchantment the id of the enchantment
     * @param from its level before, 0 when the first item gains it
     * @param to its level afterwards
     * @param cost the price of the change
     */
    public record Change(String enchantment, int from, int to, long cost) {

        /** Whether the first item gains the enchantment. */
        public boolean added() {
            return from == 0;
        }
    }

    /**
     * An enchantment of the second item that does not go on the first.
     *
     * @param enchantment the id of the enchantment
     * @param level the level it would have had
     * @param message the key of the message of the reason
     * @param details the values that message names, by placeholder
     */
    public record Refused(String enchantment, int level, String message, Map<String, String> details) {

        /** Copies the details. */
        public Refused {
            details = Map.copyOf(details);
        }
    }

    /**
     * What a combination is checked against.
     *
     * @param eligibility the policy for putting an enchantment on an item
     * @param enchantments the enchantments in effect
     * @param prices the prices in effect
     * @param applicant who combines
     * @param upgrade whether an enchantment the first item holds may rise, as {@code books.upgrade} says
     */
    public record Rules(Eligibility eligibility, EnchantmentRegistry enchantments, BlacksmithSettings prices,
                        Applicant applicant, boolean upgrade) {
    }

    /** Copies the collections. */
    public BlacksmithPlan {
        details = Map.copyOf(details);
        changes = List.copyOf(changes);
        refused = List.copyOf(refused);
        Objects.requireNonNull(lost, "lost");
    }

    /** Whether the items combine. */
    public boolean combines() {
        return kind != Kind.REFUSED;
    }

    /**
     * What the blacksmith makes of {@code first} and {@code second}. The first item is the one that changes and
     * the second the one that is used up.
     *
     * <p>Each must be a single item and no token. Two books combine when they hold the same enchantment at the same
     * level, the enchantment is known and switched on and that level is under its highest: the result has the
     * next level, the lower success percent of the two and the higher destroy percent of those that can fail. A
     * book and an item do not combine.
     *
     * <p>Two items combine when they are of one kind and Glintwork may write both. Each enchantment of the second
     * item, in its order, goes on the first at the higher of the two levels, or at the next level when both hold
     * it at the same level. A level of the second item above the highest level of its enchantment counts as the
     * highest level. {@link Eligibility} decides each of them against the first item as the changes before it
     * left it, without a bypass: an enchantment it refuses is listed and left out, and one the first item holds
     * at that level or above changes nothing. While {@link Rules#upgrade} is off, an enchantment the first item
     * holds does not rise and is listed with {@link #NOT_UPGRADE}. Two items combine only when at least one change
     * is left. The first item keeps its slot adjustment and its protections, and its vanilla enchantments count as
     * it says. The plan names in {@link #lost} what the second item takes with it.
     *
     * <p>A level raised costs {@link BlacksmithSettings#level} for each level. An enchantment gained costs
     * {@link BlacksmithSettings#enchantment} and {@link BlacksmithSettings#level} for each level above I.
     */
    public static BlacksmithPlan of(Piece first, Piece second, Rules rules) {
        String currency = rules.prices().currency();
        if (first.amount() != 1 || second.amount() != 1) {
            return refusal(STACKED, Map.of(), List.of(), currency);
        }
        if (first.token() || second.token()) {
            return refusal(TOKEN, Map.of(), List.of(), currency);
        }
        Book one = first.book();
        Book two = second.book();
        if (one != null && two != null) {
            return books(one, two, rules);
        }
        if (one != null || two != null || !first.material().equals(second.material())) {
            return refusal(NOT_A_PAIR, Map.of(), List.of(), currency);
        }
        if (!first.writable() || !second.writable()) {
            return refusal(UNREADABLE, Map.of(), List.of(), currency);
        }
        return items(first, second, rules);
    }

    /** Whether {@code piece} is a stack of {@link #PAIR} or more equal books, which can be both items. */
    public static boolean pairs(Piece piece) {
        return piece.book() != null && !piece.token() && piece.amount() >= PAIR;
    }

    /**
     * What the blacksmith makes of two books of the stack {@code stack}, which are the first and the second item
     * at once: what {@link #of} makes of two such books. Any stack that does not {@link #pairs} is refused as
     * {@link #STACKED}.
     */
    public static BlacksmithPlan pair(Piece stack, Rules rules) {
        Book book = stack.book();
        if (book == null || !pairs(stack)) {
            return refusal(STACKED, Map.of(), List.of(), rules.prices().currency());
        }
        return books(book, book, rules);
    }

    private static BlacksmithPlan books(Book first, Book second, Rules rules) {
        String currency = rules.prices().currency();
        Map<String, String> details = new LinkedHashMap<>();
        details.put("enchantment", first.enchantment());
        if (!first.enchantment().equals(second.enchantment()) || first.level() != second.level()) {
            return refusal(DIFFERENT_BOOKS, details, List.of(), currency);
        }
        Optional<EnchantmentDefinition> definition =
            rules.enchantments().find(first.enchantment()).filter(EnchantmentDefinition::enabled);
        if (definition.isEmpty()) {
            return refusal(UNKNOWN, details, List.of(), currency);
        }
        if (first.level() >= definition.get().maxLevel()) {
            details.put("max", Integer.toString(definition.get().maxLevel()));
            return refusal(HIGHEST, details, List.of(), currency);
        }
        Book next = new Book(first.enchantment(), first.level() + 1, Math.min(first.success(), second.success()),
            mergedDestroy(first, second));
        long cost = rules.prices().level();
        return new BlacksmithPlan(Kind.BOOKS, null, Map.of(),
            List.of(new Change(first.enchantment(), first.level(), next.level(), cost)), List.of(), next, null, cost,
            currency, Lost.NONE);
    }

    /**
     * The higher destroy percent of the books that can fail. A book of success 100 never fails, so its destroy
     * percent counts only when both books have success 100.
     */
    private static int mergedDestroy(Book first, Book second) {
        boolean firstFails = first.success() < 100;
        boolean secondFails = second.success() < 100;
        if (firstFails != secondFails) {
            return firstFails ? first.destroy() : second.destroy();
        }
        return Math.max(first.destroy(), second.destroy());
    }

    private static BlacksmithPlan items(Piece first, Piece second, Rules rules) {
        ItemState state = first.state();
        List<Change> changes = new ArrayList<>();
        List<Refused> refused = new ArrayList<>();
        long total = 0;
        for (Map.Entry<String, Integer> entry : second.state().enchants().entrySet()) {
            String id = entry.getKey();
            int offered = entry.getValue();
            int held = state.level(id);
            int max = rules.enchantments().find(id).map(EnchantmentDefinition::maxLevel).orElse(Integer.MAX_VALUE);
            int target = held == offered ? offered + 1 : Math.max(held, offered);
            if (offered > max) {
                target = Math.max(held, max);
            }
            if (target <= held) {
                continue;
            }
            if (held > 0 && !rules.upgrade()) {
                refused.add(new Refused(id, target, NOT_UPGRADE,
                    Map.of("enchantment", id, "held", Integer.toString(held))));
                continue;
            }
            Verdict verdict = rules.eligibility().check(new Eligibility.Request(id, target, state,
                first.material(), first.vanilla(), rules.applicant()));
            if (!verdict.allowed()) {
                refused.add(new Refused(id, target, verdict.messageKey(), verdict.details()));
                continue;
            }
            long cost = held == 0 ? rules.prices().enchantment() + (long) (target - 1) * rules.prices().level()
                : (long) (target - held) * rules.prices().level();
            state = state.with(id, target);
            changes.add(new Change(id, held, target, cost));
            total += cost;
        }
        if (changes.isEmpty()) {
            return refusal(NOTHING, Map.of(), refused, rules.prices().currency());
        }
        return new BlacksmithPlan(Kind.ITEMS, null, Map.of(), changes, refused, null, state, total,
            rules.prices().currency(), Lost.of(second));
    }

    private static BlacksmithPlan refusal(String message, Map<String, String> details, List<Refused> refused,
                                          String currency) {
        return new BlacksmithPlan(Kind.REFUSED, Objects.requireNonNull(message, "message"), details, List.of(),
            refused, null, null, 0, currency, Lost.NONE);
    }
}
