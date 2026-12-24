package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/** The display name of a kit: the text of its key in the language file, or its id in title case. */
public final class KitNames {

    private final BiFunction<@Nullable Locale, String, Optional<String>> texts;

    /**
     * @param texts the text of a key of the language file in a locale, or empty where the file lacks the key; a
     *     {@code null} locale is the default one
     */
    public KitNames(BiFunction<@Nullable Locale, String, Optional<String>> texts) {
        this.texts = Objects.requireNonNull(texts, "texts");
    }

    /** The name of {@code kit} in {@code locale}, as plain text. */
    public String name(@Nullable Locale locale, Kit kit) {
        return texts.apply(locale, key(kit.id())).orElseGet(() -> titled(kit.id()));
    }

    /** The key of the name of the kit {@code id} in the language file. */
    public static String key(String id) {
        return "kit." + id + ".name";
    }

    /** The key of the description of the kit {@code id} in the language file, a list of lines. */
    public static String descriptionKey(String id) {
        return "kit." + id + ".description";
    }

    /** {@code id} in title case, each underscore a space: {@code night_raid} is {@code Night Raid}. */
    public static String titled(String id) {
        List<String> words = new ArrayList<>();
        for (String word : id.split("_")) {
            if (!word.isEmpty()) {
                words.add(word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1));
            }
        }
        return String.join(" ", words);
    }
}
