package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** A stack in a few words on one line, for the log and the exchanges an admin has to look at. */
public final class StackText {

    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");

    private StackText() {
    }

    /**
     * The stack as its amount and material, then its custom name in quotes, its enchantments with their levels in
     * brackets and what its plugin data holds in parentheses, each left out when there is none, such as
     * {@code 1x netherite_sword "Blade" [minecraft:sharpness 5, viper 3]}. A control character in a text, such as
     * a line break, is written as a space.
     *
     * @param amount the size of the stack
     * @param material the key of the material, such as {@code diamond_sword}
     * @param name the custom name as plain text, or {@code null} without one
     * @param enchantments the level of each enchantment by the id of a Glintwork enchantment or the key of a vanilla
     *     one, in order
     * @param data what the plugin data holds, each in a few words, such as {@code 500 points}, in order
     */
    public static String of(int amount, String material, @Nullable String name, Map<String, Integer> enchantments,
                            List<String> data) {
        StringBuilder text = new StringBuilder().append(amount).append("x ").append(material);
        if (name != null && !name.isEmpty()) {
            text.append(" \"").append(name).append('"');
        }
        if (!enchantments.isEmpty()) {
            List<String> levels = new ArrayList<>();
            enchantments.forEach((id, level) -> levels.add(id + " " + level));
            text.append(" [").append(String.join(", ", levels)).append(']');
        }
        if (!data.isEmpty()) {
            text.append(" (").append(String.join(", ", data)).append(')');
        }
        return CONTROL.matcher(text).replaceAll(" ");
    }

    /** The rates of a book for {@link #of}, such as {@code success 80%, destroy 10% if it fails}. */
    public static String rates(int success, int destroy) {
        return "success " + success + "%, destroy " + destroy + "% if it fails";
    }
}
