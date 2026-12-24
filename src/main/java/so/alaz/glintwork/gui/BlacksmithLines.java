package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Roman;

/** The lines the blacksmith menu shows for a plan, as keys of the language file with their values. */
public final class BlacksmithLines {

    private BlacksmithLines() {
    }

    /**
     * One line.
     *
     * @param key the key of the text in the language file
     * @param tags the plain values the text names, by placeholder. None of them is markup
     * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
     *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
     * @param reason the line shown for the placeholder {@code reason}, or {@code null} when there is none
     * @param parts the lines shown for the placeholder {@code parts}, one after the other with commas between
     */
    public record Line(String key, Map<String, String> tags, Map<String, String> named, @Nullable Line reason,
                       List<Line> parts) {

        /** Copies the maps and the parts. */
        public Line {
            tags = Map.copyOf(tags);
            named = Map.copyOf(named);
            parts = List.copyOf(parts);
        }

        /** A line without parts. */
        public Line(String key, Map<String, String> tags, Map<String, String> named, @Nullable Line reason) {
            this(key, tags, named, reason, List.of());
        }
    }

    /**
     * The lines of {@code plan}: the reason the items do not combine, or one line for each change and, for two
     * books, the rates of the new one; then one line for each enchantment left out with its reason; then, when the
     * second item takes anything with it besides the enchantments that move, one line that names each of those
     * things; then the total price, or that it is free, for a plan that combines.
     */
    public static List<Line> of(BlacksmithPlan plan) {
        List<Line> lines = new ArrayList<>();
        String message = plan.message();
        if (message != null) {
            lines.add(message(message, plan.details()));
        }
        for (BlacksmithPlan.Change change : plan.changes()) {
            Map<String, String> tags = new LinkedHashMap<>();
            tags.put("enchantment", change.enchantment());
            tags.put("cost", Long.toString(change.cost()));
            if (change.added()) {
                tags.put("level", Roman.of(change.to()));
            } else {
                tags.put("from", Roman.of(change.from()));
                tags.put("to", Roman.of(change.to()));
            }
            lines.add(new Line(change.added() ? BlacksmithKind.ADD_LINE : BlacksmithKind.RAISE_LINE, tags,
                named(change.enchantment(), plan.currency()), null));
        }
        Book book = plan.book();
        if (book != null) {
            lines.add(new Line(BlacksmithKind.RATES_LINE, Map.of("success", Integer.toString(book.success()),
                "destroy", Integer.toString(book.destroy())), Map.of(), null));
        }
        for (BlacksmithPlan.Refused refused : plan.refused()) {
            lines.add(new Line(BlacksmithKind.REFUSED_LINE, Map.of("enchantment", refused.enchantment(),
                "level", Roman.of(refused.level())), Map.of("enchantment", name(refused.enchantment())),
                message(refused.message(), refused.details())));
        }
        BlacksmithPlan.Lost lost = plan.lost();
        if (lost.any()) {
            lines.add(lost(lost));
        }
        if (plan.combines()) {
            lines.add(total(plan));
        }
        return lines;
    }

    /**
     * {@link #of(BlacksmithPlan)} while {@code chances} holds. Otherwise the line of the rates of a new book is
     * left out.
     *
     * @param chances whether books have percents
     */
    public static List<Line> of(BlacksmithPlan plan, boolean chances) {
        List<Line> lines = of(plan);
        return chances ? lines
            : lines.stream().filter(line -> !line.key().equals(BlacksmithKind.RATES_LINE)).toList();
    }

    private static Line lost(BlacksmithPlan.Lost lost) {
        List<Line> parts = new ArrayList<>();
        if (lost.vanilla() > 0) {
            parts.add(new Line(BlacksmithKind.LOST_VANILLA, Map.of("count", Integer.toString(lost.vanilla())),
                Map.of(), null));
        }
        if (lost.whiteScroll()) {
            parts.add(new Line(BlacksmithKind.LOST_WHITE_SCROLL, Map.of(), Map.of(), null));
        }
        if (lost.crystal()) {
            parts.add(new Line(BlacksmithKind.LOST_PROTECTION, Map.of(), Map.of(), null));
        }
        if (lost.slots() != 0) {
            String slots = lost.slots() > 0 ? "+" + lost.slots() : Integer.toString(lost.slots());
            parts.add(new Line(BlacksmithKind.LOST_SLOTS, Map.of("slots", slots), Map.of(), null));
        }
        if (lost.named()) {
            parts.add(new Line(BlacksmithKind.LOST_NAME, Map.of(), Map.of(), null));
        }
        return new Line(BlacksmithKind.LOST_LINE, Map.of(), Map.of(), null, parts);
    }

    /** The line of the total price of {@code plan}, or the line that says it is free. */
    public static Line total(BlacksmithPlan plan) {
        return plan.total() == 0 ? new Line(BlacksmithKind.FREE_LINE, Map.of(), Map.of(), null)
            : new Line(BlacksmithKind.TOTAL_LINE, Map.of("amount", Long.toString(plan.total())),
                Map.of("currency", BlacksmithNotice.CURRENCY + plan.currency()), null);
    }

    private static Line message(String key, Map<String, String> details) {
        Map<String, String> named = new LinkedHashMap<>();
        String enchantment = details.get("enchantment");
        if (enchantment != null) {
            named.put("enchantment", name(enchantment));
        }
        String other = details.get("other");
        if (other != null) {
            named.put("other", name(other));
        }
        return new Line(key, details, named, null);
    }

    private static Map<String, String> named(String enchantment, String currency) {
        return Map.of("enchantment", name(enchantment), "currency", BlacksmithNotice.CURRENCY + currency);
    }

    private static String name(String enchantment) {
        return "enchant." + enchantment + ".name";
    }
}
