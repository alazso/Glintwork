package so.alaz.glintwork.ce;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;

/** Reads the values of the files of CrazyEnchantments, which may hold a number or a switch as text. */
final class CeValues {

    private static final Pattern WHOLE = Pattern.compile("-?[0-9]{1,10}");

    private CeValues() {
    }

    /**
     * The whole number {@code value} stands for: a whole number, or a text of digits with a minus before them or
     * none, each within the range of an {@code int}.
     */
    static OptionalInt whole(@Nullable Object value) {
        long number;
        if (value instanceof Integer || value instanceof Long) {
            number = ((Number) value).longValue();
        } else if (value instanceof String text && WHOLE.matcher(text.strip()).matches()) {
            number = Long.parseLong(text.strip());
        } else {
            return OptionalInt.empty();
        }
        return number < Integer.MIN_VALUE || number > Integer.MAX_VALUE ? OptionalInt.empty()
            : OptionalInt.of((int) number);
    }

    /** The switch {@code value} stands for: a boolean, or the text {@code true} or {@code false} in any case. */
    static Optional<Boolean> bool(@Nullable Object value) {
        if (value instanceof Boolean on) {
            return Optional.of(on);
        }
        if (value instanceof String text) {
            String lower = text.strip().toLowerCase(Locale.ROOT);
            if (lower.equals("true") || lower.equals("false")) {
                return Optional.of(lower.equals("true"));
            }
        }
        return Optional.empty();
    }

    /**
     * The currency of Glintwork for the currency name {@code value} of CrazyEnchantments in any case:
     * {@code Vault} is money, {@code XP_Level} is experience levels and {@code XP_Total} is experience points.
     */
    static Optional<String> currency(@Nullable Object value) {
        if (!(value instanceof String text)) {
            return Optional.empty();
        }
        return switch (text.strip().toLowerCase(Locale.ROOT)) {
            case "vault" -> Optional.of(Categories.MONEY);
            case "xp_level" -> Optional.of(Categories.XP_LEVELS);
            case "xp_total" -> Optional.of(Categories.XP_POINTS);
            default -> Optional.empty();
        };
    }
}
