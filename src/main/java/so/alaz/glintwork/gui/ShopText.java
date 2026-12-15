package so.alaz.glintwork.gui;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/** Turns the plain and the named values of a shop text into what its placeholders show. */
final class ShopText {

    private ShopText() {
    }

    /**
     * What each placeholder shows in {@code locale}. A plain value is shown as text, never read as markup. A named
     * value is the text of its key; where the language file lacks the key, the plain value of the same placeholder
     * is shown when there is one.
     *
     * @param tags the plain values, by placeholder
     * @param named the keys of the language file, by placeholder
     */
    static Map<String, Component> values(Messages messages, @Nullable Locale locale, Map<String, String> tags,
                                         Map<String, String> named) {
        Map<String, Component> values = new LinkedHashMap<>();
        tags.forEach((tag, value) -> values.put(tag, Component.text(value)));
        named.forEach((tag, key) -> {
            if (messages.has(locale, key) || !tags.containsKey(tag)) {
                values.put(tag, messages.render(locale, key));
            }
        });
        return values;
    }

    /** One resolver for each of {@code values}. */
    static TagResolver[] resolvers(Map<String, Component> values) {
        return values.entrySet().stream().map(entry -> Placeholder.component(entry.getKey(), entry.getValue()))
            .toArray(TagResolver[]::new);
    }
}
