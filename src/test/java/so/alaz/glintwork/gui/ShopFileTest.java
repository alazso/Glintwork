package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.definition.Originals;
import so.alaz.glintwork.definition.ShippedYaml;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class ShopFileTest {

    private static final Set<String> NAMES = Arrays.stream(Material.values()).map(Material::name)
        .filter(name -> !name.startsWith("LEGACY_")).collect(Collectors.toUnmodifiableSet());
    private static final Predicate<String> MATERIAL = NAMES::contains;
    private static final Set<String> SHIPPED = ordered("common", "rare", "legendary", "mythical", "glintwork");
    /** The button of the shipped file that sells the category of the originals. */
    private static final String ORIGINALS_BUTTON = "  glintwork:\n    slot: 31\n    material: WRITTEN_BOOK\n";
    private static final String HEAD = """
        config-version: 1
        rows: 3
        filler: GRAY_STAINED_GLASS_PANE
        unavailable: BARRIER
        """;
    private static final String COMMON = HEAD + """
        categories:
          common:
            slot: 4
            material: BOOK
        """;

    @TempDir
    Path folder;

    private static Set<String> ordered(String... ids) {
        return new LinkedHashSet<>(List.of(ids));
    }

    private static ShopFile read(String text, Set<String> registered, Set<String> current)
        throws ConfigLoadException {
        return ShopFile.read(StrictYaml.parse(text, ShopFile.NAME), ShopFile.NAME, registered, current, MATERIAL);
    }

    private static ShopFile read(String text) throws ConfigLoadException {
        return read(text, Set.of("common"), Set.of("common"));
    }

    private static List<String> paths(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text)).problems().stream()
            .map(ConfigProblem::path).toList();
    }

    private static String shipped() throws Exception {
        return Files.readString(Path.of("src/main/resources/menus/shop.yml"));
    }

    @Test
    void theShippedFileHoldsNoText() throws Exception {
        ShopFile file = read(shipped(), SHIPPED, SHIPPED);

        assertThat(file.warnings()).isEmpty();
        assertThat(file.rows()).isEqualTo(6);
        assertThat(file.filler()).isEqualTo("GRAY_STAINED_GLASS_PANE");
        assertThat(file.unavailable()).isEqualTo("BARRIER");
        assertThat(file.buttons()).startsWith(new ShopFile.Button("category-common", 19, "BOOK"),
            new ShopFile.Button("category-rare", 21, "WRITABLE_BOOK"),
            new ShopFile.Button("category-legendary", 23, "ENCHANTED_BOOK"),
            new ShopFile.Button("category-mythical", 25, "KNOWLEDGE_BOOK"),
            new ShopFile.Button("category-glintwork", 31, "WRITTEN_BOOK"));
        assertThat(file.buttons()).extracting(ShopFile.Button::action).endsWith(ShopKind.FEATURES.toArray(String[]::new))
            .hasSize(5 + ShopKind.FEATURES.size());
        assertThat(file.sells(Originals.CATEGORY)).isTrue();
        assertThat(file.buttons()).extracting(ShopFile.Button::slot).doesNotHaveDuplicates()
            .allSatisfy(slot -> assertThat(slot).isBetween(0, 53));
        assertThat(shipped().lines().filter(line -> !line.strip().startsWith("#")))
            .noneMatch(line -> line.contains("name:") || line.contains("lore:") || line.contains("title:"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "lore", "title"})
    void aNameLoreOrTitleKeyIsRefusedWithItsPath(String key) {
        assertThat(paths(COMMON + key + ": \"<red>Mine\"\n")).containsExactly(key);
        assertThat(paths(COMMON + "    " + key + ": \"<red>Mine\"\n")).containsExactly("categories.common." + key);
        assertThat(paths(COMMON + "buttons:\n  info:\n    slot: 5\n    material: COMPASS\n    " + key + ": [a]\n"))
            .containsExactly("buttons.info." + key);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "7", "-1", "many"})
    void rowsOutsideOneToSixAreRefused(String rows) {
        assertThat(paths(COMMON.replace("rows: 3", "rows: " + rows))).contains("rows");
    }

    @Test
    void aMissingKeyIsRefusedWithItsPath() {
        assertThat(paths("config-version: 1\n")).containsExactly("rows", "filler", "unavailable");
        assertThat(paths(HEAD + "categories:\n  common:\n    slot: 4\n")).containsExactly("categories.common.material");
        assertThat(paths(HEAD + "categories:\n  common: BOOK\n")).containsExactly("categories.common");
        assertThat(paths(HEAD + "categories: BOOK\n")).hasSize(1);
    }

    @Test
    void aSlotOutsideTheMenuIsRefused() throws Exception {
        assertThat(paths(COMMON.replace("slot: 4", "slot: 27"))).containsExactly("categories.common.slot");
        assertThat(paths(COMMON.replace("slot: 4", "slot: -1"))).containsExactly("categories.common.slot");
        assertThat(read(COMMON.replace("slot: 4", "slot: 26")).buttons())
            .containsExactly(new ShopFile.Button("category-common", 26, "BOOK"));
    }

    @Test
    void twoButtonsOnOneSlotAreRefused() {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> read(COMMON + "buttons:\n  info:\n    slot: 4\n    material: COMPASS\n"));

        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly("buttons.info.slot");
        assertThat(failure.getMessage()).startsWith("menus/shop.yml: buttons.info.slot ")
            .contains("categories.common");
    }

    @Test
    void anUnknownMaterialNamesItsPath() {
        assertThat(paths(COMMON.replace("material: BOOK", "material: BOOKK")))
            .containsExactly("categories.common.material");
        assertThat(paths(COMMON.replace("filler: GRAY_STAINED_GLASS_PANE", "filler: glass pane")))
            .containsExactly("filler");
        assertThat(paths(COMMON.replace("unavailable: BARRIER", "unavailable: 7"))).containsExactly("unavailable");
    }

    @Test
    void anUnknownButtonNameIsRefused() {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> read(COMMON + "buttons:\n  tinker:\n    slot: 5\n    material: ANVIL\n"));

        assertThat(failure.problems()).extracting(ConfigProblem::path).containsExactly("buttons.tinker");
        assertThat(failure.getMessage()).contains("tinkerer");
    }

    @Test
    void aFeatureButtonMayBeLeftOut() throws Exception {
        ShopFile file = read(COMMON + "buttons:\n  info:\n    slot: 5\n    material: COMPASS\n");

        assertThat(file.buttons()).containsExactly(new ShopFile.Button("category-common", 4, "BOOK"),
            new ShopFile.Button("info", 5, "COMPASS"));
        assertThat(file.warnings()).isEmpty();
    }

    @Test
    void aCategoryThatCategoriesYmlLacksIsSkippedWithAWarning() throws Exception {
        ShopFile file = read(COMMON + "  epic:\n    slot: 6\n    material: BOOK\n");

        assertThat(file.buttons()).extracting(ShopFile.Button::action).containsExactly("category-common");
        assertThat(file.warnings()).singleElement().asString().contains("categories.epic", "categories.yml");
        assertThat(paths(COMMON + "  epic:\n    slot: 99\n    material: BOOK\n"))
            .containsExactly("categories.epic.slot");
    }

    @Test
    void aCategoryAddedSinceEnableIsSkippedWithARestartWarning() throws Exception {
        ShopFile file = read(COMMON + "  epic:\n    slot: 6\n    material: BOOK\n", Set.of("common"),
            ordered("common", "epic"));

        assertThat(file.buttons()).extracting(ShopFile.Button::action).containsExactly("category-common");
        assertThat(file.warnings()).singleElement().asString().contains("categories.epic", "restart the server");
    }

    @Test
    void aCategoryWithoutAnEntryIsWarned() throws Exception {
        ShopFile file = read(COMMON, Set.of("common", "rare"), ordered("common", "rare"));

        assertThat(file.buttons()).hasSize(1);
        assertThat(file.warnings()).singleElement().asString().contains("categories.rare", "does not sell");
        assertThat(read(HEAD, Set.of("common"), Set.of("common")).warnings()).hasSize(1);
    }

    @Test
    void aFileFromBeforeTheOriginalsIsNotWarnedAndDoesNotSellThem() throws Exception {
        assertThat(shipped()).contains(ORIGINALS_BUTTON);

        ShopFile file = read(shipped().replace(ORIGINALS_BUTTON, ""), SHIPPED, SHIPPED);

        assertThat(file.warnings()).isEmpty();
        assertThat(file.sells(Originals.CATEGORY)).isFalse();
        assertThat(file.sells("common")).isTrue();
        assertThat(file.sells("mythical")).isTrue();
        assertThat(file.sells("epic")).isFalse();
        assertThat(file.buttons()).hasSize(4 + ShopKind.FEATURES.size())
            .noneMatch(button -> button.slot() == 31);
    }

    @Test
    void aFileFromBeforeTheOriginalsSellsThemOnceItHasTheirButton() throws Exception {
        String before = shipped().replace(ORIGINALS_BUTTON, "");

        ShopFile file = read(before.replace("\ncategories:\n", "\ncategories:\n  glintwork:\n    slot: 13\n"
            + "    material: NETHER_STAR\n"), SHIPPED, SHIPPED);

        assertThat(file.warnings()).isEmpty();
        assertThat(file.sells(Originals.CATEGORY)).isTrue();
        assertThat(file.buttons()).contains(new ShopFile.Button("category-glintwork", 13, "NETHER_STAR"));
    }

    @Test
    void aMissingButtonOfAnyOtherCategoryIsStillWarned() throws Exception {
        Set<String> categories = ordered("common", "rare", "glintwork");

        ShopFile file = read(COMMON, categories, categories);

        assertThat(file.warnings()).containsExactly(
            "categories.rare is missing, so the shop does not sell the category rare.");
        assertThat(file.sells("rare")).isFalse();
        assertThat(file.sells(Originals.CATEGORY)).isFalse();
        assertThat(read(HEAD, Set.of(Originals.CATEGORY), Set.of(Originals.CATEGORY)).warnings()).isEmpty();
    }

    @Test
    void aNewerConfigVersionIsRefused() throws Exception {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        ShippedYaml yaml = new ShippedYaml(folder, ShopFile.NAME,
            () -> ShopFileTest.class.getResourceAsStream("/" + ShopFile.NAME), ShopFile.VERSION_KEY, ShopFile.VERSION,
            logger);

        ShopFile written = ShopFile.read(yaml.load(), ShopFile.NAME, SHIPPED, SHIPPED, MATERIAL);

        assertThat(folder.resolve("menus/shop.yml")).hasContent(shipped());
        assertThat(written.buttons()).hasSize(13);
        Files.writeString(folder.resolve("menus/shop.yml"), shipped().replace("config-version: 1", "config-version: 2"),
            StandardCharsets.UTF_8);
        assertThatThrownBy(yaml::load).isInstanceOf(ConfigLoadException.class)
            .hasMessageContaining("menus/shop.yml").hasMessageContaining("config-version is 2");
    }
}
