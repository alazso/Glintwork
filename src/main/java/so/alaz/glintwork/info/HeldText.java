package so.alaz.glintwork.info;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.Roman;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.taffy.platform.Messages;

/**
 * Renders the texts of the held item in the language of a locale, from the keys of {@link #KEYS} and those
 * {@link HeldMark#key} gives. A {@code null} locale is the default language. Single lines are cut at
 * {@link InfoText#WIDTH}. May be called from any thread.
 */
public final class HeldText {

    private static final String TITLE = "gui.info.held-title";
    private static final String TITLE_NONE = "gui.info.held-title-none";
    private static final String PLACES = "gui.info.held.places";
    private static final String NUMBERS = "gui.info.held.numbers";
    private static final String VANILLA = "gui.info.held.vanilla";
    private static final String READY = "gui.info.held.ready";
    private static final String RISE = "gui.info.held.rise";
    private static final String OPEN = "gui.info.held.open";
    private static final String AGAIN = "gui.info.held.again";
    private static final String NONE = "gui.info.held.none";
    private static final String TOKEN = "gui.info.held.token";
    private static final String NEWER = "gui.info.held.newer";
    private static final String STACK = "gui.info.held.stack";
    private static final String NOTHING = "gui.info.held.nothing";
    private static final String HINT = "gui.info.held.hint";
    private static final String ON_ITEM = "gui.info.held.entry.on-item";
    private static final String INACTIVE = "gui.info.held.entry.inactive";
    private static final String FITS = "gui.info.held.entry.fits";
    private static final String CONFLICTS = "gui.info.held.entry.conflicts";
    private static final String NO_FIT = "gui.info.held.entry.no-fit";
    private static final String ONLY = "gui.info.held.part.only";
    private static final String SHOWN = "gui.info.held.part.shown";
    private static final String FULL = "gui.info.held.part.full";
    private static final String CREATIVE = "book.creative";
    private static final String HEADER = "info.header";

    /** Every key it reads but the first lines of the marks, whose keys {@link HeldMark#key} gives. */
    public static final List<String> KEYS = List.of(TITLE, TITLE_NONE, PLACES, NUMBERS, VANILLA, READY, RISE, OPEN,
        AGAIN, NONE, TOKEN, NEWER, STACK, NOTHING, HINT, ON_ITEM, INACTIVE, FITS, CONFLICTS, NO_FIT, ONLY, SHOWN, FULL,
        CREATIVE, HEADER);

    private final Messages messages;
    private final InfoText text;

    /**
     * @param messages the language files
     * @param text renders the names and the details of enchantments
     */
    public HeldText(Messages messages, InfoText text) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.text = Objects.requireNonNull(text, "text");
    }

    /** The title over the list: the places the item uses of its limit, or the title without a list. */
    public Component title(@Nullable Locale locale, HeldPlan plan) {
        return plan.browsable()
            ? messages.render(locale, TITLE, number("used", plan.used()), number("limit", plan.limit()))
            : messages.render(locale, TITLE_NONE);
    }

    /**
     * The name of {@code entry}, not in italics: with its level in Roman numerals for one on the item. For one that
     * is active on the item or fits it, the whole name, its level included, is in the color of its rarest category
     * where the language file sets no other.
     *
     * @param detail the details of its definition, which give the color, or {@code null} for none
     */
    public Component name(@Nullable Locale locale, HeldEntry entry, @Nullable InfoDetail detail) {
        Component plain = text.name(locale, entry.id());
        Component rare = detail == null ? plain : text.title(locale, detail);
        TagResolver level = Placeholder.unparsed("level", Roman.of(entry.level()));
        Component name = switch (entry.mark().part()) {
            case ON_ITEM -> entry.mark().inactive()
                ? messages.render(locale, INACTIVE, Placeholder.component("name", plain), level)
                : messages.render(locale, ON_ITEM, Placeholder.component("name", rare), level)
                    .colorIfAbsent(rare.color());
            case FITS -> messages.render(locale, FITS, Placeholder.component("name", rare))
                .colorIfAbsent(rare.color());
            case CONFLICTS -> messages.render(locale, CONFLICTS, Placeholder.component("name", plain));
            case NO_FIT -> messages.render(locale, NO_FIT, Placeholder.component("name", plain));
        };
        return name.decoration(TextDecoration.ITALIC, false);
    }

    /**
     * The lore of {@code entry}: its mark line, then after a blank line the details when there are any, then after
     * a blank line the hint.
     *
     * @param detail the details of its definition, or {@code null} for none
     */
    public List<Component> lore(@Nullable Locale locale, HeldEntry entry, @Nullable InfoDetail detail) {
        List<Component> lore = new ArrayList<>(InfoText.wrap(line(locale, entry), InfoText.WIDTH));
        if (detail != null) {
            lore.add(Component.empty());
            lore.addAll(text.lines(locale, detail, InfoText.WIDTH));
        }
        lore.add(Component.empty());
        lore.addAll(wrapped(locale, HINT));
        return lore;
    }

    /**
     * The lines under the copy of the item in the hand: for an item with a list, the places, the base, item and
     * maximum line when asked, the places vanilla enchantments take when they take any, the number that can go on
     * now and the number that can rise, the creative line when asked, and what a click does; otherwise the reason
     * no list shows.
     *
     * @param creative whether books are refused for the viewer's game mode
     * @param numbers whether the viewer may see the base, item and maximum line
     * @param onList whether the button is on the list of the held item, where a click reads the item again
     */
    public List<Component> held(@Nullable Locale locale, HeldPlan plan, boolean creative, boolean numbers,
                                boolean onList) {
        return switch (plan.status()) {
            case EMPTY -> wrapped(locale, NONE);
            case TOKEN -> wrapped(locale, TOKEN);
            case NEWER -> wrapped(locale, NEWER);
            case STACK -> wrapped(locale, STACK);
            case NOTHING -> wrapped(locale, NOTHING);
            case READY -> ready(locale, plan, creative, numbers, onList);
        };
    }

    /**
     * The lines under the lore of the button of {@code part}: none for a part without entries that is not shown
     * alone; otherwise the full line under fits while the item has no free place, then what a click does.
     *
     * @param only the part shown alone, or {@code null} while every part shows
     */
    public List<Component> part(@Nullable Locale locale, HeldPlan plan, HeldPart part, @Nullable HeldPart only) {
        boolean alone = part == only;
        if (!alone && plan.count(part) == 0) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        if (part == HeldPart.FITS && plan.browsable() && plan.free() == 0) {
            lines.addAll(wrapped(locale, FULL));
        }
        lines.addAll(wrapped(locale, alone ? SHOWN : ONLY));
        return lines;
    }

    /**
     * What a click on {@code entry} puts in chat: the header with its name and id, its mark line, and the details
     * when there are any, with no line cut.
     *
     * @param detail the details of its definition, or {@code null} for none
     */
    public List<Component> chat(@Nullable Locale locale, HeldEntry entry, @Nullable InfoDetail detail) {
        List<Component> chat = new ArrayList<>();
        chat.add(messages.render(locale, HEADER, Placeholder.component("name", text.name(locale, entry.id())),
            Placeholder.unparsed("id", entry.id())));
        chat.add(line(locale, entry));
        if (detail != null) {
            chat.addAll(text.lines(locale, detail, 0));
        }
        return chat;
    }

    private List<Component> ready(@Nullable Locale locale, HeldPlan plan, boolean creative, boolean numbers,
                                  boolean onList) {
        List<Component> lines = new ArrayList<>();
        lines.add(messages.render(locale, PLACES, number("used", plan.used()), number("limit", plan.limit()),
            number("free", plan.free())));
        SlotLimit slots = plan.slots();
        if (numbers && slots != null) {
            lines.add(messages.render(locale, NUMBERS, number("base", slots.base()), number("slots", slots.value()),
                number("max", slots.maximum())));
        }
        if (plan.vanilla() > 0) {
            lines.add(messages.render(locale, VANILLA, number("vanilla", plan.vanilla())));
        }
        lines.add(messages.render(locale, READY, number("count", plan.count(HeldMark.READY))));
        lines.add(messages.render(locale, RISE, number("count", plan.count(HeldMark.RAISE))));
        if (creative) {
            lines.add(messages.render(locale, CREATIVE));
        }
        lines.add(messages.render(locale, onList ? AGAIN : OPEN));
        List<Component> wrapped = new ArrayList<>();
        lines.forEach(line -> wrapped.addAll(InfoText.wrap(line, InfoText.WIDTH)));
        return wrapped;
    }

    /** The first line of {@code entry}, which says what it is to the item, with the values its mark names. */
    private Component line(@Nullable Locale locale, HeldEntry entry) {
        EnchantmentDefinition definition = entry.definition();
        String id = entry.other();
        TagResolver level = number("level", entry.level());
        TagResolver max = number("max", definition == null ? 0 : definition.maxLevel());
        TagResolver other = Placeholder.component("other", id == null ? Component.empty() : text.name(locale, id));
        String key = entry.mark().key();
        return switch (entry.mark()) {
            case RAISE, STUCK_PERMISSION, NO_RAISE -> messages.render(locale, key, level, max);
            case STUCK_CONFLICT -> messages.render(locale, key, level, max, other);
            case STUCK_ITEM, HIGHEST, DISABLED, UNKNOWN -> messages.render(locale, key, level);
            case CONFLICT -> messages.render(locale, key, other);
            case READY, FULL, DENIED, NO_FIT -> messages.render(locale, key);
        };
    }

    private List<Component> wrapped(@Nullable Locale locale, String key) {
        return InfoText.wrap(messages.render(locale, key), InfoText.WIDTH);
    }

    private static TagResolver number(String name, int value) {
        return Placeholder.unparsed(name, Integer.toString(value));
    }
}
