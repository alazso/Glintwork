package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.Messages;

class InfoTextTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @TempDir
    Path folder;

    private InfoText text() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return new InfoText(Messages.load(folder, () -> InfoTextTest.class.getResourceAsStream("/lang/en.yml"),
            logger, "en", true));
    }

    private static List<String> plain(List<Component> lines) {
        return lines.stream().map(PLAIN::serialize).toList();
    }

    private static Component named(Component component, String content) {
        if (PLAIN.serialize(component).equals(content) && component.hoverEvent() != null) {
            return component;
        }
        for (Component child : component.children()) {
            Component found = named(child, content);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** The style of the first part of {@code line} whose text starts with {@code content}. */
    private static Style style(Component line, String content) {
        if (line instanceof TextComponent text && text.content().startsWith(content)) {
            return line.style();
        }
        for (Component child : line.children()) {
            Style found = style(child, content);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Component find(Component component, String content) {
        if (PLAIN.serialize(component).equals(content) && component.clickEvent() != null) {
            return component;
        }
        for (Component child : component.children()) {
            Component found = find(child, content);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    void namesComeFromTheLanguageFileOrFromTheId() {
        InfoText text = text();

        assertThat(PLAIN.serialize(text.name(Locale.ENGLISH, "lifesteal"))).isEqualTo("LifeSteal");
        assertThat(text.plainName(null, "frost_bite")).isEqualTo("Frost Bite");
        assertThat(PLAIN.serialize(text.group(Locale.ENGLISH, "fishing_rod"))).isEqualTo("Fishing rods");
        assertThat(PLAIN.serialize(text.group(Locale.ENGLISH, "magic_wand"))).isEqualTo("magic wand");
        assertThat(text.description(Locale.ENGLISH, "frost_bite")).isNull();
    }

    @Test
    void anEnchantmentWithoutTriggersOrCategoriesSaysSo() throws Exception {
        InfoDetail detail = new InfoDetail("viper", 1, List.of("sword", "magic_wand"), List.of(),
            List.of("lifesteal", "frost_bite"), List.of(), false);

        assertThat(plain(text().lines(Locale.ENGLISH, detail, 0))).containsExactly(
            "A hit may poison the victim for 5 seconds.", "Level: 1 only", "Goes on: Swords, magic wand",
            "Found in: no category", "Cannot share an item with: LifeSteal, Frost Bite",
            "Chance: always, while the item is worn or held");
    }

    @Test
    void theMenuCutsTheDescriptionIntoShortLines() throws Exception {
        InfoDetail detail = new InfoDetail("viper", 3, List.of("sword"),
            List.copyOf(InfoFixtures.categories().all()), List.of(),
            List.of(new InfoDetail.Chance("melee_hit", List.of(10.0, 12.5, 15.0)),
                new InfoDetail.Chance("ancient_rite", List.of(100.0, 100.0, 100.0))), false);
        InfoText text = text();

        assertThat(plain(text.lines(Locale.ENGLISH, detail, 20))).containsExactly("A hit may poison the",
            "victim for 5", "seconds.", "Levels: 1 to 3", "Goes on: Swords", "Found in: Common,", "Rare",
            "Cannot share an item", "with: none", "Chance on a hit:", "10%, 12.5%, 15%", "Chance on ancient",
            "rite: 100%, 100%,", "100%");
        assertThat(plain(text.lines(Locale.ENGLISH, detail, 0))).containsExactly(
            "A hit may poison the victim for 5 seconds.", "Levels: 1 to 3", "Goes on: Swords",
            "Found in: Common, Rare", "Cannot share an item with: none", "Chance on a hit: 10%, 12.5%, 15%",
            "Chance on ancient rite: 100%, 100%, 100%");
        Component title = text.title(Locale.ENGLISH, detail);
        assertThat(title.color()).isEqualTo(NamedTextColor.AQUA);
        assertThat(title.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(text.title(Locale.ENGLISH, new InfoDetail("viper", 1, List.of(), List.of(), List.of(), List.of(),
            false)).color()).isEqualTo(NamedTextColor.YELLOW);
    }

    @Test
    void wrappingKeepsWholeWords() {
        assertThat(InfoText.wrap("  one two  three ", 7)).containsExactly("one two", "three");
        assertThat(InfoText.wrap("a extraordinarily b", 5)).containsExactly("a", "extraordinarily", "b");
        assertThat(InfoText.wrap("", 5)).isEmpty();
        assertThat(InfoText.percents(List.of(5.0, 7.25))).isEqualTo("5%, 7.25%");
    }

    @Test
    void percentsHaveAtMostTwoDecimals() {
        List<Double> steps = new ArrayList<>();
        for (int level = 1; level <= 3; level++) {
            steps.add(0.1 + 0.2 * (level - 1));
        }
        assertThat(steps.get(1)).isNotEqualTo(0.3);

        assertThat(InfoText.percents(steps)).isEqualTo("0.1%, 0.3%, 0.5%");
        assertThat(InfoText.percents(List.of(1 + 0.7 * 3))).isEqualTo("3.1%");
        assertThat(InfoText.percents(List.of(0.0001))).isEqualTo("0%");
        assertThat(InfoText.percents(List.of(0.005, 12.345, 100.0, 0.0))).isEqualTo("0.01%, 12.35%, 100%, 0%");
    }

    @Test
    void aTieInRarityGoesToTheSmallerIdAsOnTheBook() throws Exception {
        Categories tied = Categories.read(StrictYaml.parse("""
            categories:
              rare: {rarity: 2, cost: 2, currency: xp_levels, success: 50, destroy: 5, levels: 1, color: aqua}
              epic: {rarity: 2, cost: 2, currency: xp_levels, success: 50, destroy: 5, levels: 1, color: light_purple}
              common: {rarity: 1, cost: 1, currency: xp_levels, success: 50, destroy: 5, levels: 1, color: gray}
            """, "categories.yml"), "categories.yml");
        InfoDetail detail = new InfoDetail("viper", 1, List.of(), List.copyOf(tied.all()), List.of(), List.of(),
            false);

        assertThat(tied.rarest(List.of("rare", "epic", "common"))).map(Category::id).hasValue("epic");
        assertThat(text().title(Locale.ENGLISH, detail).color()).isEqualTo(NamedTextColor.LIGHT_PURPLE);
    }

    @Test
    void aLongDetailIsCutIntoLinesThatKeepTheirColors() throws Exception {
        InfoDetail detail = new InfoDetail("viper", 1, List.of("sword", "axe", "boots", "magic_wand"),
            List.copyOf(InfoFixtures.categories().all()), List.of("lifesteal", "frost_bite", "rekt"),
            List.of(new InfoDetail.Chance("melee_hit", List.of(10.0))), true);

        List<Component> lines = text().lines(Locale.ENGLISH, detail, 20);

        assertThat(plain(lines)).containsExactly("A hit may poison the", "victim for 5", "seconds.",
            "Level: 1 only", "Goes on: Swords,", "Axes, Boots, magic", "wand", "Found in: Common,", "Rare",
            "Cannot share an item", "with: LifeSteal,", "Frost Bite, Rekt", "Chance: always,", "while the item is",
            "worn or held", "Chance on a hit: 10%");
        assertThat(lines).allSatisfy(line -> assertThat(PLAIN.serialize(line).length()).isLessThanOrEqualTo(20));
        assertThat(style(lines.get(8), "Rare").color()).isEqualTo(NamedTextColor.AQUA);
        assertThat(style(lines.get(7), "Found").color()).isEqualTo(NamedTextColor.GRAY);
        assertThat(style(lines.get(7), "Common").color()).isEqualTo(NamedTextColor.GRAY);
        assertThat(style(lines.get(10), "LifeSteal").color()).isEqualTo(NamedTextColor.WHITE);
        assertThat(InfoText.wrap(Component.text("one ").append(Component.translatable("block.minecraft.stone"))
            .append(Component.text("s two")), 80)).hasSize(1);
    }

    @Test
    void anEnchantmentWithTriggersThatGivesSomethingWhileWornSaysBoth() {
        InfoDetail detail = new InfoDetail("viper", 1, List.of("sword"), List.of(), List.of(),
            List.of(new InfoDetail.Chance("damage_taken", List.of(10.0))), true);

        assertThat(plain(text().lines(Locale.ENGLISH, detail, 0))).endsWith(
            "Chance: always, while the item is worn or held", "Chance on taking damage: 10%");
        assertThat(plain(text().lines(Locale.ENGLISH, new InfoDetail("viper", 1, List.of("sword"), List.of(),
            List.of(), List.of(new InfoDetail.Chance("damage_taken", List.of(10.0))), false), 0)))
            .doesNotContain("Chance: always, while the item is worn or held");
    }

    @Test
    void aBookTellsItsNameLevelAndDescription() {
        InfoText text = text();

        assertThat(PLAIN.serialize(text.book(Locale.ENGLISH, new Book("viper", 3, 50, 10),
            InfoFixtures.definition("viper", true, Set.of("sword")))))
            .isEqualTo("Viper III: A hit may poison the victim for 5 seconds.");
        assertThat(PLAIN.serialize(text.book(null, new Book("frost_bite", 1, 50, 10),
            InfoFixtures.definition("frost_bite", true, Set.of("sword")))))
            .isEqualTo("Frost Bite I: No description.");
    }

    @Test
    void aBookOfAnUnknownOrSwitchedOffEnchantmentSaysSo() {
        InfoText text = text();
        Book viper = new Book("viper", 3, 50, 10);

        assertThat(PLAIN.serialize(text.book(Locale.ENGLISH, viper, null)))
            .isEqualTo("There is no enchantment Viper.");
        assertThat(PLAIN.serialize(text.book(Locale.ENGLISH, viper,
            InfoFixtures.definition("viper", false, Set.of("sword"))))).isEqualTo("Viper is switched off.");
    }

    @Test
    void aPageOfTheListLinksEachNameAndTheNextPage() {
        InfoText text = text();
        InfoDetail viper = new InfoDetail("viper", 3, List.of("sword"), List.of(), List.of(), List.of(), false);
        InfoDetail rekt = new InfoDetail("rekt", 1, List.of("axe"), List.of(), List.of(), List.of(), false);

        List<Component> lines = text.list(Locale.ENGLISH, new InfoPage<>(List.of(rekt, viper), 1, 2, 12), true);

        assertThat(plain(lines)).containsExactly("Enchantments (12), page 1 of 2", "- Rekt up to level 1",
            "- Viper up to level 3", "Next page: /glintwork list 2");
        Component name = find(lines.get(2), "Viper");
        assertThat(name.clickEvent()).isEqualTo(ClickEvent.runCommand("/glintwork info viper"));
        assertThat(name.hoverEvent()).isNotNull();
        assertThat(PLAIN.serialize((Component) name.hoverEvent().value()))
            .startsWith("Viper (viper)\nA hit may poison").endsWith("Click for these details in chat.");
        assertThat(name.hoverEvent().action()).isEqualTo(HoverEvent.Action.SHOW_TEXT);
        assertThat(find(lines.get(3), "/glintwork list 2").clickEvent())
            .isEqualTo(ClickEvent.runCommand("/glintwork list 2"));
        assertThat(plain(text.list(Locale.ENGLISH, new InfoPage<>(List.of(viper), 2, 2, 12), true)))
            .containsExactly("Enchantments (12), page 2 of 2", "- Viper up to level 3");
        assertThat(plain(text.list(null, InfoPage.of(List.<InfoDetail>of(), 10, 1), true)))
            .containsExactly("No enchantment is enabled.");
    }

    @Test
    void aReaderWhoMayNotRunInfoGetsNamesThatShowDetailsButRunNothing() {
        InfoText text = text();
        InfoDetail viper = new InfoDetail("viper", 3, List.of("sword"), List.of(), List.of(), List.of(), false);

        List<Component> lines = text.list(Locale.ENGLISH, new InfoPage<>(List.of(viper), 1, 1, 1), false);

        assertThat(plain(lines)).containsExactly("Enchantments (1), page 1 of 1", "- Viper up to level 3");
        Component name = named(lines.get(1), "Viper");
        assertThat(name.clickEvent()).isNull();
        assertThat(name.hoverEvent()).isNotNull();
        assertThat(PLAIN.serialize((Component) name.hoverEvent().value())).startsWith("Viper (viper)\n")
            .doesNotContain("Click for these details in chat.");
        assertThat(find(lines.get(1), "Viper")).isNull();
    }
}
