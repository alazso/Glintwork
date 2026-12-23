package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.config.LoreSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.Messages;

class ItemAccessTest {

    private static final String LANG = """
        lore:
          enchant: "<!italic><tier><name> <level>"
          enchant-single: "<!italic><tier><name>"
          white-scroll: "<!italic><aqua><bold>PROTECTED"
          count: "<!italic><gray> [<count>]"
        enchant:
          viper:
            name: "Viper"
          glowing:
            name: "Glowing"
        """;
    private static final NamespacedKey CE_ENCHANTS = new NamespacedKey("crazyenchantments", "crazyenchants");
    private static final NamespacedKey CE_WHITE = new NamespacedKey("crazyenchantments", "white_scroll_protection");
    private static final ItemState PROTECTED_SWORD = ItemState.EMPTY.with("viper", 3).withWhiteScroll(true);

    @TempDir
    Path folder;

    private LoreLines lines;
    private ItemData data;
    private LorePresentation presentation;
    private ItemAccess access;

    @BeforeEach
    void load() throws Exception {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        Path langFolder = Files.createDirectory(folder.resolve("glintwork"));
        Messages messages = Messages.load(langFolder,
            () -> new ByteArrayInputStream(LANG.getBytes(StandardCharsets.UTF_8)), logger);
        Categories categories;
        try (InputStream stream = getClass().getResourceAsStream("/categories.yml")) {
            categories = Categories.read(
                StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), "categories.yml"),
                "categories.yml");
        }
        EnchantmentRegistry registry =
            EnchantmentRegistry.of(List.of(definition("viper", 3), definition("glowing", 1)));
        lines = new LoreLines(() -> registry, () -> categories, messages, () -> LoreSettings.DEFAULTS);
        CeAliases aliases = CeAliases.load();
        Path crazy = Files.createDirectory(folder.resolve("crazyenchantments"));
        data = new ItemData(new CeItemFormat(aliases, () -> false, CeLore.load(aliases, crazy, failure -> { })));
        presentation = new LorePresentation(lines);
        access = new ItemAccess(data, presentation);
    }

    private static EnchantmentDefinition definition(String id, int maxLevel) {
        return new EnchantmentDefinition(id, true, maxLevel, Set.of("sword"), Set.of(), Set.of("common"), Set.of(),
            List.of(), List.of(), null);
    }

    private static List<String> plain(@Nullable List<Component> lore) {
        return lore == null ? List.of()
            : lore.stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
    }

    /** A sword Glintwork protects and shows, with lines of other plugins after the lines of Glintwork. */
    private MemoryItem protectedSword(Component... others) {
        MemoryItem item = new MemoryItem();
        item.editPersistentDataContainer(container -> data.write(container, PROTECTED_SWORD));
        item.lore(List.of(others));
        presentation.present(item, PROTECTED_SWORD);
        return item;
    }

    @Test
    void theProtectionLineOfGlintworkStaysWhenItReadsAsTheLineOfCrazyEnchantments() {
        Component signed = Component.text("Signed by Steve");
        Component crazy = Component.text("PROTECTED", NamedTextColor.AQUA, TextDecoration.BOLD);
        MemoryItem item = protectedSword(crazy, signed);
        ItemState next = PROTECTED_SWORD.with("glowing", 1);
        List<String> wanted = new ArrayList<>(plain(lines.render(next)));
        wanted.add("Signed by Steve");

        assertThat(plain(item.lore())).containsExactly("Viper III", "PROTECTED", "PROTECTED", "Signed by Steve");
        assertThat(access.edit(item, state -> next)).isEqualTo(ItemAccess.Edit.CHANGED);

        assertThat(plain(item.lore())).isEqualTo(wanted).containsOnlyOnce("PROTECTED", "Viper III");
        ItemState lower = next.with("viper", 2);
        wanted = new ArrayList<>(plain(lines.render(lower)));
        wanted.add("Signed by Steve");
        assertThat(access.edit(item, state -> lower)).isEqualTo(ItemAccess.Edit.CHANGED);
        assertThat(plain(item.lore())).isEqualTo(wanted).containsOnlyOnce("PROTECTED");
    }

    @Test
    void everyEditBringsTheCountSuffixInStepBeforeTheNewStateIsWritten() {
        MemoryItem item = protectedSword();
        item.editPersistentDataContainer(container -> container.set(ItemData.SUFFIX, PersistentDataType.STRING,
            " [1]"));

        access.edit(item, state -> state.with("glowing", 1));
        access.edit(item, state -> ItemState.EMPTY);

        assertThat(presentation.recounted)
            .containsExactly(PROTECTED_SWORD.with("glowing", 1), ItemState.EMPTY);
        assertThat(presentation.suffixed).containsExactly(true, true);
        assertThat(item.getPersistentDataContainer().has(ItemData.SUFFIX)).isFalse();
    }

    /** A sword as CrazyEnchantments left it: Viper III under a white scroll, with a line of another plugin. */
    private static MemoryItem crazySword() {
        MemoryItem item = new MemoryItem();
        item.data().set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":3}}");
        item.data().set(CE_WHITE, PersistentDataType.BYTE, (byte) 1);
        item.lore(List.of(Component.text("Signed by Steve"), Component.text("Viper III", NamedTextColor.GRAY),
            Component.text("PROTECTED", NamedTextColor.AQUA, TextDecoration.BOLD)));
        return item;
    }

    @Test
    void aCrazyEnchantmentsSwordGetsGlintworkLinesAndKeepsTheLinesOfOthers() {
        MemoryItem item = crazySword();
        List<Component> wanted = new ArrayList<>(lines.render(PROTECTED_SWORD));
        wanted.add(Component.text("Signed by Steve"));

        assertThat(data.settles(item.data())).isTrue();
        assertThat(access.settle(item)).isEqualTo(ItemAccess.Edit.CHANGED);

        assertThat(item.lore()).isEqualTo(wanted);
        assertThat(plain(item.lore())).containsExactly("Viper III", "PROTECTED", "Signed by Steve");
        assertThat(access.view(item)).isEqualTo(new ItemView(PROTECTED_SWORD, ItemView.Source.GLINTWORK, List.of()));
        assertThat(item.data().has(CE_ENCHANTS)).isFalse();
        assertThat(item.data().has(CE_WHITE)).isFalse();
        assertThat(item.data().has(ItemData.FOREIGN_KEY)).isFalse();
    }

    @Test
    void settlingTwiceChangesNothing() {
        MemoryItem item = crazySword();
        access.settle(item);
        Map<NamespacedKey, Object> written = item.data().snapshot();
        List<Component> shown = item.lore();

        assertThat(access.settle(item)).isEqualTo(ItemAccess.Edit.UNCHANGED);

        assertThat(item.data().snapshot()).isEqualTo(written);
        assertThat(item.lore()).isEqualTo(shown);
    }

    @Test
    void standbyRefusesToSettle() {
        MemoryItem item = crazySword();
        Map<NamespacedKey, Object> before = item.data().snapshot();
        List<Component> shown = item.lore();
        access.standDown(() -> true);

        assertThat(access.settle(item)).isEqualTo(ItemAccess.Edit.REFUSED);
        assertThat(access.settle(null)).isEqualTo(ItemAccess.Edit.REFUSED);

        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(item.lore()).isEqualTo(shown);
    }

    @Test
    void anItemGlintworkWroteWithoutMirroringIsUnchanged() {
        MemoryItem item = protectedSword(Component.text("Signed by Steve"));
        Map<NamespacedKey, Object> written = item.data().snapshot();

        assertThat(access.settle(item)).isEqualTo(ItemAccess.Edit.UNCHANGED);

        assertThat(item.data().snapshot()).isEqualTo(written);
        assertThat(plain(item.lore())).containsExactly("Viper III", "PROTECTED", "Signed by Steve");
    }

    /** Shows the lines of a state at the top of the lore, and records every recount with the suffix it saw. */
    private static final class LorePresentation implements Presentation {

        private final LoreLines lines;
        private final List<ItemState> recounted = new ArrayList<>();
        private final List<Boolean> suffixed = new ArrayList<>();
        private LoreBlock.@Nullable Marker marker;

        LorePresentation(LoreLines lines) {
            this.lines = lines;
        }

        @Override
        public void present(ItemStack item, ItemState state) {
            List<Component> existing = item.lore() == null ? List.of() : item.lore();
            LoreBlock.Placed placed = LoreBlock.place(existing, marker, lines.render(state), true);
            item.lore(placed.lore().isEmpty() ? null : placed.lore());
            marker = placed.marker();
        }

        @Override
        public boolean arrange(ItemStack item, ItemState state) {
            return false;
        }

        @Override
        public void recount(ItemStack item, ItemState state) {
            recounted.add(state);
            suffixed.add(item.getPersistentDataContainer().has(ItemData.SUFFIX));
        }

        @Override
        public boolean edited(ItemStack item) {
            return false;
        }

        @Override
        public LoreBlock.@Nullable Marker marker(ItemStack item) {
            return marker;
        }
    }
}
