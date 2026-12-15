package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.config.LoreSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.taffy.platform.Messages;

/**
 * Makes the lore lines for the enchantments an item holds, in the default locale. May be called from any thread.
 */
public final class LoreLines {

    private static final TextColor PLAIN = NamedTextColor.GRAY;
    /** Stands in for the number of a count suffix, as a character no language file writes. */
    private static final String NUMBER = "\uE000";

    private final Supplier<EnchantmentRegistry> registry;
    private final Supplier<Categories> categories;
    private final Messages messages;
    private final Supplier<LoreSettings> settings;

    /**
     * @param registry gives the enchantments in effect
     * @param categories gives the categories in effect
     * @param messages the language files
     * @param settings gives the lore settings in effect
     */
    public LoreLines(Supplier<EnchantmentRegistry> registry, Supplier<Categories> categories, Messages messages,
                     Supplier<LoreSettings> settings) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /**
     * One line for each enchantment of {@code state}, inactive ones included, in the configured order, followed
     * by the line {@code lore.white-scroll} when a white scroll protects the item.
     */
    public List<Component> render(ItemState state) {
        LoreSettings lore = settings.get();
        Categories tiers = categories.get();
        List<Line> lines = new ArrayList<>();
        for (StoredEnchant stored : StoredEnchant.of(state, registry.get())) {
            Category category = stored.definition() == null ? null : rarest(stored.definition(), tiers);
            lines.add(new Line(stored, name(stored.id()), category));
        }
        lines.sort(order(lore.sort()));
        List<Component> rendered = new ArrayList<>();
        for (Line line : lines) {
            EnchantmentDefinition definition = line.stored().definition();
            boolean single = lore.hideLevelAtMaxOne() && definition != null && definition.maxLevel() == 1
                && line.stored().level() == 1;
            TextColor color = lore.colorByCategory() && line.category() != null ? line.category().color() : PLAIN;
            rendered.add(messages.render((Locale) null, single ? "lore.enchant-single" : "lore.enchant",
                TagResolver.resolver("tier", Tag.styling(color)),
                Placeholder.component("name", line.name()),
                Placeholder.unparsed("level", Roman.of(line.stored().level()))));
        }
        if (state.whiteScroll()) {
            rendered.add(messages.render((Locale) null, "lore.white-scroll"));
        }
        return rendered;
    }

    /** The count suffix a transmog scroll appends to the name of an item: {@code lore.count} with {@code count}. */
    public Component count(int count) {
        return messages.render((Locale) null, "lore.count", Placeholder.unparsed("count", Integer.toString(count)));
    }

    /** Matches the whole plain text of a {@link #count} suffix with any number of digits as its number. */
    public Pattern anyCount() {
        String text = PlainTextComponentSerializer.plainText().serialize(
            messages.render((Locale) null, "lore.count", Placeholder.unparsed("count", NUMBER)));
        StringBuilder pattern = new StringBuilder();
        String[] parts = text.split(Pattern.quote(NUMBER), -1);
        for (int index = 0; index < parts.length; index++) {
            if (index > 0) {
                pattern.append("\\d+");
            }
            pattern.append(Pattern.quote(parts[index]));
        }
        return Pattern.compile(pattern.toString(), Pattern.DOTALL);
    }

    /** The display name of the enchantment {@code id}: the lang entry, or the id in title case when it has none. */
    public Component name(String id) {
        String key = "enchant." + id + ".name";
        return messages.has(null, key) ? messages.render((Locale) null, key) : Component.text(title(id));
    }

    static String title(String id) {
        StringBuilder title = new StringBuilder();
        for (String word : id.split("_")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!title.isEmpty()) {
                title.append(' ');
            }
            title.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return title.toString();
    }

    private record Line(StoredEnchant stored, Component name, @Nullable Category category) {

        int rarity() {
            return category == null ? -1 : category.rarity();
        }

        String plainName() {
            return PlainTextComponentSerializer.plainText().serialize(name);
        }
    }

    private static Comparator<Line> order(LoreSettings.Sort sort) {
        Comparator<Line> byId = Comparator.comparing(line -> line.stored().id());
        Comparator<Line> byName = Comparator.comparing(Line::plainName, String.CASE_INSENSITIVE_ORDER).thenComparing(byId);
        return switch (sort) {
            case CATEGORY -> Comparator.comparingInt(Line::rarity).reversed().thenComparing(byName);
            case NAME -> byName;
            case ID -> byId;
        };
    }

    private static @Nullable Category rarest(EnchantmentDefinition definition, Categories tiers) {
        Category rarest = null;
        for (String id : definition.categories()) {
            Category category = tiers.find(id).orElse(null);
            if (category != null && (rarest == null || category.rarity() > rarest.rarity()
                || (category.rarity() == rarest.rarity() && category.id().compareTo(rarest.id()) < 0))) {
                rarest = category;
            }
        }
        return rarest;
    }
}
