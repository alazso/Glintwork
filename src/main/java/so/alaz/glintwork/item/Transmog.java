package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.Nullable;

/**
 * What a transmog scroll makes an item show: the lines Glintwork wrote, in the order in effect and in their place
 * among the lore of other plugins, and the count suffix after the name of the item.
 *
 * <p>The suffix is the second of two children of a custom name whose text is empty. Glintwork keeps its plain text
 * on the item, and whether it follows the item's own name. A name with that shape and that text, whose first child
 * reads as the own name when the suffix follows it, is read as the name before the suffix plus the suffix.
 */
public final class Transmog {

    private Transmog() {
    }

    /**
     * The suffix Glintwork appended to the name of an item.
     *
     * @param text the plain text of the suffix
     * @param own whether the name before the suffix is the item's own name, not a custom name
     */
    public record Suffix(String text, boolean own) {

        /** Checks the text. */
        public Suffix {
            Objects.requireNonNull(text, "text");
        }
    }

    /**
     * What an item shows.
     *
     * @param lore every lore line
     * @param marker where the lines of Glintwork sit in the lore, or {@code null} when it wrote none
     * @param name the custom name, or {@code null} for none
     * @param suffix the suffix Glintwork appended to the name, or {@code null} for none
     */
    public record Shown(List<Component> lore, LoreBlock.@Nullable Marker marker, @Nullable Component name,
                        @Nullable Suffix suffix) {

        /** Copies the lore. */
        public Shown {
            lore = List.copyOf(lore);
        }
    }

    /**
     * What {@code shown} becomes after a transmog, or {@code null} when it is {@link #edited}. The lines Glintwork
     * wrote are replaced by {@code lines} in their place, and every other lore line keeps its place. The name is
     * the one {@link #recount} gives.
     *
     * @param lines the lines of Glintwork in the order in effect
     * @param top where the lines go when the item shows none of them yet
     * @param own the item's own name, shown before the suffix of an item without a custom name
     * @param suffix the count suffix, or {@code null} for none
     * @param count matches the plain text of a count suffix with any number
     */
    public static @Nullable Shown arrange(Shown shown, List<Component> lines, boolean top, Component own,
                                          @Nullable Component suffix, Pattern count) {
        if (edited(shown)) {
            return null;
        }
        LoreBlock.Placed placed = LoreBlock.place(shown.lore(), shown.marker(), lines, top);
        return recount(new Shown(placed.lore(), placed.marker(), shown.name(), shown.suffix()), own, suffix, count);
    }

    /**
     * Whether another plugin changed the lines of Glintwork: {@code shown} has a marker and no run of its lore
     * lines has the text the marker stands for.
     */
    public static boolean edited(Shown shown) {
        LoreBlock.Marker marker = shown.marker();
        return marker != null && !LoreBlock.found(shown.lore(), marker);
    }

    /**
     * {@code shown} with {@code suffix} after the name before its suffix (see {@link #base}), or with the name
     * before the suffix alone when {@code suffix} is {@code null}. A name without a suffix of Glintwork stays as it
     * is when {@code suffix} is {@code null}. The lore stays as it is.
     *
     * <p>When the name before the suffix is the item's own name, that name less a count suffix at its end, as
     * {@link #base} cuts it, comes before {@code suffix}. With {@code suffix} {@code null}, an own name that ends
     * in a count becomes the custom name without that count, and any other own name leaves no custom name.
     *
     * @param own the item's own name, shown before the suffix of an item without a custom name
     * @param suffix the count suffix, or {@code null} for none
     * @param count matches the plain text of a count suffix with any number
     */
    public static Shown recount(Shown shown, Component own, @Nullable Component suffix, Pattern count) {
        if (suffix == null && shown.suffix() == null) {
            return shown;
        }
        Component base = base(shown.name(), shown.suffix(), own, count);
        Component bare = uncounted(own, count);
        if (suffix == null) {
            return new Shown(shown.lore(), shown.marker(), base != null || bare == own ? base : bare, null);
        }
        Component named = Component.textOfChildren(base == null ? bare : base, suffix);
        return new Shown(shown.lore(), shown.marker(), named, new Suffix(plain(suffix), base == null));
    }

    /**
     * What a change of the enchantments leaves {@code shown} showing: what {@link #recount} gives, unless the name
     * no longer shows the suffix Glintwork keeps. Then the name stays as it is and the suffix is no longer kept.
     * A name shows the suffix when it has the shape of the suffix with its text, or ends in a count suffix with
     * some text before it. An item without a custom name shows no suffix. {@code shown} without a suffix of
     * Glintwork stays as it is.
     *
     * @param own the item's own name, shown before the suffix of an item without a custom name
     * @param suffix the count suffix, or {@code null} for none
     * @param count matches the plain text of a count suffix with any number
     */
    public static Shown follow(Shown shown, Component own, @Nullable Component suffix, Pattern count) {
        Suffix kept = shown.suffix();
        Component name = shown.name();
        if (kept == null) {
            return shown;
        }
        if (name == null || !shaped(name, kept) && end(plain(name), count) < 0) {
            return new Shown(shown.lore(), shown.marker(), name, null);
        }
        return recount(shown, own, suffix, count);
    }

    /**
     * The custom name before the count suffix, or {@code null} when that is the item's own name.
     *
     * <p>A name of two children under an empty text whose second child reads as the text of {@code suffix} is the
     * suffix Glintwork appended: the name before it is the first child, or the item's own name when
     * {@code suffix} follows the own name and the first child reads as {@code own} less a count suffix at its
     * end. Any other name is all base, less a count suffix at its end: the longest end of its plain text that
     * {@code count} matches in full, when some text is left before it. That end is cut from the components that
     * hold it, or the name becomes its plain text before the end, in its own style, when a component that is not
     * text holds part of it.
     *
     * @param suffix the suffix Glintwork keeps for the item, or {@code null} when it keeps none
     * @param count matches the plain text of a count suffix with any number
     */
    public static @Nullable Component base(@Nullable Component name, @Nullable Suffix suffix, Component own,
                                           Pattern count) {
        if (name == null) {
            return null;
        }
        if (suffix != null && shaped(name, suffix)) {
            Component first = name.children().getFirst();
            if (!suffix.own()) {
                return first;
            }
            if (plain(first).equals(plain(uncounted(own, count)))) {
                return null;
            }
        }
        return uncounted(name, count);
    }

    /** Whether {@code name} is two children under an empty text, the second of which reads as {@code suffix}. */
    private static boolean shaped(Component name, Suffix suffix) {
        return name instanceof TextComponent text && text.content().isEmpty() && name.children().size() == 2
            && plain(name.children().get(1)).equals(suffix.text());
    }

    /** {@code name} less a count suffix at its end as {@link #base} cuts it, or {@code name} when it ends in none. */
    private static Component uncounted(Component name, Pattern count) {
        String whole = plain(name);
        int start = end(whole, count);
        if (start < 0) {
            return name;
        }
        Component cut = cut(name, whole.length() - start);
        return cut != null ? cut : Component.text(whole.substring(0, start)).style(name.style());
    }

    /**
     * The start of the longest end of {@code whole} that {@code count} matches in full with some text before it,
     * or -1 when there is none.
     */
    private static int end(String whole, Pattern count) {
        for (int start = 1; start < whole.length(); start++) {
            if (count.matcher(whole).region(start, whole.length()).matches()) {
                return start;
            }
        }
        return -1;
    }

    /**
     * {@code component} without the last {@code length} characters of its plain text, or {@code null} when they
     * do not all lie in text components.
     */
    private static @Nullable Component cut(Component component, int length) {
        List<Component> children = new ArrayList<>(component.children());
        int left = length;
        while (left > 0 && !children.isEmpty()) {
            Component last = children.getLast();
            int size = plain(last).length();
            if (size <= left) {
                children.removeLast();
                left -= size;
            } else {
                Component shorter = cut(last, left);
                if (shorter == null) {
                    return null;
                }
                children.set(children.size() - 1, shorter);
                left = 0;
            }
        }
        if (left == 0) {
            return component.children(children);
        }
        if (!(component instanceof TextComponent text) || text.content().length() < left) {
            return null;
        }
        return text.content(text.content().substring(0, text.content().length() - left)).children(children);
    }

    /**
     * Whether two states show the same text: the same lore lines and the same name, read as plain text.
     *
     * @param own the item's own name, the name of an item without a custom name
     */
    public static boolean same(Shown first, Shown second, Component own) {
        return lines(first.lore()).equals(lines(second.lore()))
            && plain(first.name() == null ? own : first.name()).equals(plain(second.name() == null ? own
                : second.name()));
    }

    /**
     * Whether a transmog that makes {@code before} show {@code after} leaves the item as it is: both show the same
     * text (see {@link #same}), and {@code before} keeps a suffix whenever {@code after} has one.
     *
     * @param own the item's own name, the name of an item without a custom name
     */
    public static boolean arranged(Shown before, Shown after, Component own) {
        return same(before, after, own) && (before.suffix() != null || after.suffix() == null);
    }

    private static List<String> lines(List<Component> lore) {
        return lore.stream().map(Transmog::plain).toList();
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
}
