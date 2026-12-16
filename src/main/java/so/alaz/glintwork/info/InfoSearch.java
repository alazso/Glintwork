package so.alaz.glintwork.info;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;

/** Finds enchantments by a part of their name and puts them in the order of their names. */
public final class InfoSearch {

    private InfoSearch() {
    }

    /**
     * The definitions of {@code among} whose name or id holds {@code query}, ignoring case and the whitespace
     * around the query, in the order {@link #sorted} gives. A blank query finds every one.
     *
     * @param name gives the shown name of an enchantment by its id, such as its name in the language of a player
     */
    public static List<EnchantmentDefinition> find(Collection<EnchantmentDefinition> among, String query,
                                                   Function<String, String> name) {
        String part = fold(query.strip());
        Map<String, String> names = among.stream()
            .collect(Collectors.toMap(EnchantmentDefinition::id, definition -> name.apply(definition.id()),
                (first, second) -> first));
        return among.stream().filter(definition -> fold(names.get(definition.id())).contains(part)
            || fold(definition.id()).contains(part))
            .sorted(order(names::get)).toList();
    }

    /**
     * The enchantments {@code view} lists, as {@link #shown(InfoView, InfoIndex, Function)} lists them with the names
     * {@code text} gives in {@code locale}.
     */
    public static List<EnchantmentDefinition> shown(InfoView view, InfoIndex index, InfoText text,
                                                    @Nullable Locale locale) {
        return shown(view, index, id -> text.plainName(locale, id));
    }

    /**
     * The enchantments {@code view} lists: those {@code index} lists under its group, in the order {@link #sorted}
     * gives, or those its query finds among every enabled one, as {@link #find} finds them. None for a view of the
     * item groups.
     *
     * @param name gives the shown name of an enchantment by its id, such as its name in the language of a player
     */
    public static List<EnchantmentDefinition> shown(InfoView view, InfoIndex index, Function<String, String> name) {
        String group = view.group();
        if (group != null) {
            return sorted(index.under(group), name);
        }
        String query = view.query();
        return query == null ? List.of() : find(index.enabled(), query, name);
    }

    /** {@code among} in the order of their names, ignoring case, and of their ids where two names are equal. */
    public static List<EnchantmentDefinition> sorted(Collection<EnchantmentDefinition> among,
                                                     Function<String, String> name) {
        Map<String, String> names = among.stream()
            .collect(Collectors.toMap(EnchantmentDefinition::id, definition -> name.apply(definition.id()),
                (first, second) -> first));
        return among.stream().sorted(order(names::get)).toList();
    }

    private static Comparator<EnchantmentDefinition> order(Function<String, String> names) {
        return Comparator.<EnchantmentDefinition, String>comparing(definition -> names.apply(definition.id()),
            String.CASE_INSENSITIVE_ORDER).thenComparing(EnchantmentDefinition::id);
    }

    private static String fold(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
