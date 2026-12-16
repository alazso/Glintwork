package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.config.LoreSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.Messages;

class LoreLinesTest {

    private static final String LANG = """
        lore:
          enchant: "<!italic><tier><name> <level>"
          enchant-single: "<!italic><tier><name>"
          white-scroll: "<!italic><white>Protected"
          protection-crystal: "<!italic><aqua>Kept on death"
          count: "<!italic><gray> [<count>]"
        enchant:
          viper:
            name: "Viper"
          glowing:
            name: "<bold>Glowing"
        """;

    @TempDir
    Path folder;

    private Messages messages;
    private Categories categories;
    private LoreSettings settings = LoreSettings.DEFAULTS;
    private final EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
        definition("viper", 3, "common"),
        definition("glowing", 1, "rare", "common"),
        definition("life_steal", 5, "mythical"),
        definition("homeless", 2)));

    private static EnchantmentDefinition definition(String id, int maxLevel, String... categories) {
        return new EnchantmentDefinition(id, true, maxLevel, Set.of("sword"), Set.of(), Set.of(categories), Set.of(),
            List.of(), List.of(), null);
    }

    @BeforeEach
    void load() throws Exception {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        messages = Messages.load(folder, () -> new ByteArrayInputStream(LANG.getBytes(StandardCharsets.UTF_8)), logger);
        try (InputStream stream = getClass().getResourceAsStream("/categories.yml")) {
            categories = Categories.read(
                StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), "categories.yml"),
                "categories.yml");
        }
    }

    private LoreLines lines() {
        return new LoreLines(() -> registry, () -> categories, messages, () -> settings);
    }

    private List<String> text(ItemState state) {
        return lines().render(state).stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
    }

    private static TextColor color(Component line) {
        TextColor own = line.color();
        return own != null ? own : line.children().stream().map(LoreLinesTest::color)
            .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    @Test
    void anEnchantmentIsALineWithItsNameAndLevel() {
        List<Component> rendered = lines().render(ItemState.EMPTY.with("viper", 2));

        assertThat(PlainTextComponentSerializer.plainText().serialize(rendered.getFirst())).isEqualTo("Viper II");
        assertThat(color(rendered.getFirst())).isEqualTo(NamedTextColor.GRAY);
        assertThat(rendered.getFirst().decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
        assertThat(lines().render(ItemState.EMPTY)).isEmpty();
    }

    @Test
    void anEnchantmentOfOneLevelShowsNoNumeralWhenTheOptionIsOn() {
        assertThat(text(ItemState.EMPTY.with("glowing", 1))).containsExactly("Glowing");
        assertThat(text(ItemState.EMPTY.with("glowing", 2))).containsExactly("Glowing II");

        settings = new LoreSettings(true, false, true, LoreSettings.Sort.CATEGORY, true);
        assertThat(text(ItemState.EMPTY.with("glowing", 1))).containsExactly("Glowing I");
    }

    @Test
    void aLineTakesTheColorOfTheRarestCategory() {
        assertThat(color(lines().render(ItemState.EMPTY.with("glowing", 1)).getFirst())).isEqualTo(NamedTextColor.AQUA);
        assertThat(color(lines().render(ItemState.EMPTY.with("life_steal", 1)).getFirst()))
            .isEqualTo(NamedTextColor.LIGHT_PURPLE);
        assertThat(color(lines().render(ItemState.EMPTY.with("homeless", 1)).getFirst())).isEqualTo(NamedTextColor.GRAY);

        settings = new LoreSettings(true, true, false, LoreSettings.Sort.CATEGORY, true);
        assertThat(color(lines().render(ItemState.EMPTY.with("life_steal", 1)).getFirst())).isEqualTo(NamedTextColor.GRAY);
    }

    @Test
    void theLinesAreSortedAsConfigured() {
        ItemState state = ItemState.EMPTY.with("viper", 1).with("glowing", 1).with("life_steal", 1).with("gone", 1);

        assertThat(text(state)).containsExactly("Life Steal I", "Glowing", "Viper I", "Gone I");

        settings = new LoreSettings(true, true, true, LoreSettings.Sort.NAME, true);
        assertThat(text(state)).containsExactly("Glowing", "Gone I", "Life Steal I", "Viper I");

        settings = new LoreSettings(true, true, true, LoreSettings.Sort.ID, true);
        assertThat(text(state)).containsExactly("Glowing", "Gone I", "Life Steal I", "Viper I");
        assertThat(text(ItemState.EMPTY.with("viper", 1).with("homeless", 1)))
            .containsExactly("Homeless I", "Viper I");
    }

    @Test
    void anEnchantmentWithoutALangEntryOrADefinitionIsNamedByItsId() {
        assertThat(text(ItemState.EMPTY.with("life_steal", 3))).containsExactly("Life Steal III");
        assertThat(text(ItemState.EMPTY.with("no_such_thing", 12))).containsExactly("No Such Thing XII");
        assertThat(LoreLines.title("a__b")).isEqualTo("A B");
    }

    @Test
    void renamingAnEnchantmentChangesNewLinesAndNotTheItem() throws Exception {
        ItemState state = ItemState.EMPTY.with("viper", 2);
        LoreBlock.Placed before = LoreBlock.place(List.of(Component.text("Soulbound")), null, lines().render(state),
            true);

        Files.writeString(folder.resolve("lang").resolve("en.yml"), LANG.replace("\"Viper\"", "\"Serpent\""));
        messages.reload();
        LoreBlock.Placed after = LoreBlock.place(before.lore(), before.marker(), lines().render(state), true);

        assertThat(after.lore().stream().map(PlainTextComponentSerializer.plainText()::serialize))
            .containsExactly("Serpent II", "Soulbound");
        assertThat(state.level("viper")).isEqualTo(2);
    }

    @Test
    void aWhiteScrollAddsItsLineAfterTheEnchantments() {
        ItemState state = ItemState.EMPTY.with("viper", 1).with("glowing", 1);

        assertThat(text(state.withWhiteScroll(true))).containsExactly("Glowing", "Viper I", "Protected");
        assertThat(text(ItemState.EMPTY.withWhiteScroll(true))).containsExactly("Protected");
        assertThat(text(state)).containsExactly("Glowing", "Viper I");
    }

    @Test
    void aProtectionCrystalAddsItsOwnLineAfterTheWhiteScrollLine() {
        ItemState state = ItemState.EMPTY.with("viper", 1).with("glowing", 1);

        assertThat(text(state.withCrystal(true))).containsExactly("Glowing", "Viper I", "Kept on death");
        assertThat(text(state.withCrystal(true).withWhiteScroll(true)))
            .containsExactly("Glowing", "Viper I", "Protected", "Kept on death");
        assertThat(text(ItemState.EMPTY.withCrystal(true))).containsExactly("Kept on death");
    }

    @Test
    void theCountSuffixNamesTheNumberOfEnchantments() {
        Component suffix = lines().count(3);

        assertThat(PlainTextComponentSerializer.plainText().serialize(suffix)).isEqualTo(" [3]");
        assertThat(suffix.decoration(TextDecoration.ITALIC)).isEqualTo(TextDecoration.State.FALSE);
    }

    @Test
    void anyCountMatchesTheCountSuffixWithEveryNumberAndNothingElse() {
        Pattern count = lines().anyCount();

        assertThat(count.matcher(" [3]").matches()).isTrue();
        assertThat(count.matcher(" [120]").matches()).isTrue();
        assertThat(count.matcher(" []").matches()).isFalse();
        assertThat(count.matcher(" [x]").matches()).isFalse();
        assertThat(count.matcher("[3]").matches()).isFalse();
        assertThat(count.matcher(" (3)").matches()).isFalse();
    }
}
