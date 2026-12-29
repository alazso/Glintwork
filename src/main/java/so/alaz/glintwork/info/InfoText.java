package so.alaz.glintwork.info;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.LoreLines;
import so.alaz.glintwork.item.Roman;
import so.alaz.taffy.platform.Messages;

/**
 * Renders what players are told about enchantments, in the language of a locale, from the keys under {@code info}
 * of the language files. A {@code null} locale is the default language. May be called from any thread.
 */
public final class InfoText {

    /** The most characters of one line of the details in the menu. */
    public static final int WIDTH = 34;
    /** The number of enchantments on one page of the list. */
    public static final int PAGE = 10;
    /** The command a name in the list runs, followed by the id of the enchantment. */
    public static final String INFO_COMMAND = "/glintwork info ";
    /** The command that shows a page of the list, followed by the number of the page. */
    public static final String LIST_COMMAND = "/glintwork list ";

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Component SEPARATOR = Component.text(", ");

    private final Messages messages;

    /** @param messages the language files */
    public InfoText(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /** The name of the enchantment {@code id}: its lang entry, or the id in title case when it has none. */
    public Component name(@Nullable Locale locale, String id) {
        return text(locale, "enchant." + id + ".name", LoreLines.title(id));
    }

    /** The name of the enchantment {@code id} as plain text. */
    public String plainName(@Nullable Locale locale, String id) {
        return PLAIN.serialize(name(locale, id));
    }

    /**
     * The name of an enchantment as an item in a menu shows it: in the color of the rarest category that offers it,
     * as {@link Categories#rarest} picks it, or yellow when none does, and not in italics.
     */
    public Component title(@Nullable Locale locale, InfoDetail detail) {
        Category rarest = detail.categories().stream().max(Categories.RARITY).orElse(null);
        return name(locale, detail.id()).colorIfAbsent(rarest == null ? NamedTextColor.YELLOW : rarest.color())
            .decoration(TextDecoration.ITALIC, false);
    }

    /** The name of the item group {@code id}: its lang entry, or the id with spaces for underscores. */
    public Component group(@Nullable Locale locale, String id) {
        return text(locale, "group." + id + ".name", id.replace('_', ' '));
    }

    /** The name of {@code category}: its lang entry, or its id, in the color of the category. */
    public Component category(@Nullable Locale locale, Category category) {
        return text(locale, category.nameKey(), category.id()).colorIfAbsent(category.color());
    }

    /** The name of the trigger {@code trigger}: its lang entry, or its id with spaces for underscores. */
    public Component trigger(@Nullable Locale locale, String trigger) {
        return text(locale, "info.trigger." + trigger, trigger.replace('_', ' '));
    }

    /** What the enchantment {@code id} does, as the language file tells it, or {@code null} when it does not. */
    public @Nullable Component description(@Nullable Locale locale, String id) {
        String key = "enchant." + id + ".description";
        return has(locale, key) ? messages.render(locale, key) : null;
    }

    /** The first line of the details in chat: the name and the id. */
    public Component header(@Nullable Locale locale, InfoDetail detail) {
        return messages.render(locale, "info.header", Placeholder.component("name", name(locale, detail.id())),
            Placeholder.unparsed("id", detail.id()));
    }

    /** The details in chat: {@link #header} and then {@link #lines} with no wrapping. */
    public List<Component> chat(@Nullable Locale locale, InfoDetail detail) {
        List<Component> chat = new ArrayList<>();
        chat.add(header(locale, detail));
        chat.addAll(lines(locale, detail, 0));
        return chat;
    }

    /**
     * The details below the name: the description, the levels, the item groups, the categories, the conflicts, a
     * line that says it works always when it has no trigger or gives something while worn or held, and the chance
     * of each trigger at each level.
     *
     * @param width the most characters of one line, at which each detail is cut at its spaces into more lines and
     *     the description is shown as plain text; 0 shows each detail on one line and the description as the
     *     language file writes it
     */
    public List<Component> lines(@Nullable Locale locale, InfoDetail detail, int width) {
        List<Component> lines = new ArrayList<>();
        Component description = description(locale, detail.id());
        if (description != null && width > 0) {
            wrap(PLAIN.serialize(description), width).forEach(line ->
                lines.add(messages.render(locale, "info.description", Placeholder.unparsed("description", line))));
        } else if (description != null) {
            lines.add(messages.render(locale, "info.description", Placeholder.component("description", description)));
        }
        List<Component> details = new ArrayList<>();
        details.add(detail.maxLevel() == 1 ? messages.render(locale, "info.level")
            : messages.render(locale, "info.levels", Placeholder.unparsed("max", Integer.toString(detail.maxLevel()))));
        details.add(messages.render(locale, "info.groups", Placeholder.component("groups",
            join(detail.groups().stream().map(group -> group(locale, group)).toList()))));
        details.add(detail.categories().isEmpty() ? messages.render(locale, "info.no-categories")
            : messages.render(locale, "info.categories", Placeholder.component("categories",
                join(detail.categories().stream().map(category -> text(locale, category.nameKey(), category.id())
                    .colorIfAbsent(category.color())).toList()))));
        details.add(detail.conflicts().isEmpty() ? messages.render(locale, "info.no-conflicts")
            : messages.render(locale, "info.conflicts", Placeholder.component("conflicts",
                join(detail.conflicts().stream().map(id -> name(locale, id)).toList()))));
        if (detail.chances().isEmpty() || detail.passive()) {
            details.add(messages.render(locale, "info.always"));
        }
        for (InfoDetail.Chance chance : detail.chances().stream().distinct().toList()) {
            details.add(messages.render(locale, "info.chance",
                Placeholder.component("trigger", trigger(locale, chance.trigger())),
                Placeholder.unparsed("chances", percents(chance.percents()))));
        }
        for (Component line : details) {
            if (width > 0) {
                lines.addAll(wrap(line, width));
            } else {
                lines.add(line);
            }
        }
        return lines;
    }

    /**
     * The line a right click with {@code book} in the hand shows: its name, its level and what it does. For a book
     * whose enchantment no file defines, or whose definition is switched off, the line says so instead, as
     * {@code policy.unknown} or {@code policy.disabled}.
     *
     * @param definition the definition of the enchantment of the book in effect, or {@code null} when none is
     */
    public Component book(@Nullable Locale locale, Book book, @Nullable EnchantmentDefinition definition) {
        if (definition == null || !definition.enabled()) {
            return messages.render(locale, definition == null ? "policy.unknown" : "policy.disabled",
                Placeholder.component("enchantment", name(locale, book.enchantment())));
        }
        Component description = description(locale, book.enchantment());
        return messages.render(locale, "info.book", Placeholder.component("name", name(locale, book.enchantment())),
            Placeholder.unparsed("level", Roman.of(book.level())), Placeholder.component("description",
                description == null ? messages.render(locale, "info.no-description") : description));
    }

    /**
     * The lines of one page of the list: a header, one line for each enchantment, and a line that runs the next
     * page when there is one. The name of an enchantment shows its details when hovered. An empty list is one line
     * that says so.
     *
     * @param clickable whether a click on a name runs {@link #INFO_COMMAND}, which its hover then says; give
     *     whether the reader may run it
     */
    public List<Component> list(@Nullable Locale locale, InfoPage<InfoDetail> page, boolean clickable) {
        if (page.total() == 0) {
            return List.of(messages.render(locale, "info.list.empty"));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(messages.render(locale, "info.list.header",
            Placeholder.unparsed("count", Integer.toString(page.total())),
            Placeholder.unparsed("page", Integer.toString(page.page())),
            Placeholder.unparsed("pages", Integer.toString(page.pages()))));
        for (InfoDetail detail : page.entries()) {
            List<Component> hover = new ArrayList<>(chat(locale, detail));
            if (clickable) {
                hover.add(messages.render(locale, "info.list.hover"));
            }
            Component name = name(locale, detail.id())
                .hoverEvent(HoverEvent.showText(Component.join(JoinConfiguration.newlines(), hover)));
            if (clickable) {
                name = name.clickEvent(ClickEvent.runCommand(INFO_COMMAND + detail.id()));
            }
            lines.add(messages.render(locale, "info.list.line", Placeholder.component("name", name),
                Placeholder.unparsed("max", Integer.toString(detail.maxLevel()))));
        }
        if (page.hasNext()) {
            String next = LIST_COMMAND + (page.page() + 1);
            lines.add(messages.render(locale, "info.list.next",
                Placeholder.component("command", Component.text(next).clickEvent(ClickEvent.runCommand(next)))));
        }
        return lines;
    }

    /**
     * {@code percents} as the details show them: each rounded half up to at most two decimals, without trailing
     * zeros, with a percent sign, joined by commas.
     */
    public static String percents(List<Double> percents) {
        return String.join(", ", percents.stream().map(percent -> BigDecimal.valueOf(percent)
            .setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "%").toList());
    }

    /**
     * {@code text} cut at its spaces into lines of {@code width} characters at most. A word longer than that is a
     * line of its own.
     */
    public static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.strip().split("\\s+")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!line.isEmpty() && line.length() + 1 + word.length() > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(word);
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    /**
     * {@code line} cut at its spaces into lines of {@code width} characters at most, each part keeping its style. A
     * run of spaces is one space, and a word longer than {@code width} is a line of its own. A part that is not
     * text is kept whole as part of its word.
     */
    static List<Component> wrap(Component line, int width) {
        List<List<Component>> words = new ArrayList<>();
        List<Integer> lengths = new ArrayList<>();
        split(line, Style.empty(), words, lengths, new boolean[] {false});
        List<Component> lines = new ArrayList<>();
        List<Component> current = new ArrayList<>();
        int length = 0;
        for (int word = 0; word < words.size(); word++) {
            if (length > 0 && length + 1 + lengths.get(word) > width) {
                lines.add(Component.join(JoinConfiguration.separator(Component.space()), current));
                current = new ArrayList<>();
                length = 0;
            }
            if (length > 0) {
                length++;
            }
            current.add(Component.join(JoinConfiguration.noSeparators(), words.get(word)));
            length += lengths.get(word);
        }
        if (length > 0) {
            lines.add(Component.join(JoinConfiguration.separator(Component.space()), current));
        }
        return lines;
    }

    /**
     * Adds the words of {@code component} to {@code words}, each as its parts in their full style, and their lengths
     * to {@code lengths}.
     *
     * @param inherited the style {@code component} takes from its parents
     * @param open whether the last word goes on, as the text before ends without a space
     */
    private static void split(Component component, Style inherited, List<List<Component>> words,
                              List<Integer> lengths, boolean[] open) {
        Style style = component.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        if (component instanceof TextComponent text) {
            String content = text.content();
            int start = 0;
            for (int index = 0; index <= content.length(); index++) {
                if (index < content.length() && !Character.isWhitespace(content.charAt(index))) {
                    continue;
                }
                if (index > start) {
                    part(Component.text(content.substring(start, index), style), index - start, words, lengths, open);
                }
                if (index < content.length()) {
                    open[0] = false;
                }
                start = index + 1;
            }
        } else {
            Component whole = component.children(List.of()).style(style);
            part(whole, PLAIN.serialize(whole).length(), words, lengths, open);
        }
        for (Component child : component.children()) {
            split(child, style, words, lengths, open);
        }
    }

    private static void part(Component part, int length, List<List<Component>> words, List<Integer> lengths,
                             boolean[] open) {
        if (!open[0]) {
            words.add(new ArrayList<>());
            lengths.add(0);
            open[0] = true;
        }
        words.getLast().add(part);
        lengths.set(lengths.size() - 1, lengths.getLast() + length);
    }

    private static Component join(List<Component> parts) {
        return Component.join(JoinConfiguration.separator(SEPARATOR), parts);
    }

    private Component text(@Nullable Locale locale, String key, String fallback) {
        return has(locale, key) ? messages.render(locale, key) : Component.text(fallback);
    }

    private boolean has(@Nullable Locale locale, String key) {
        return messages.has(locale, key) || messages.has(null, key);
    }
}
