package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.taffy.platform.Messages;

/** The info of the enchantment files inside the plugin jar, read as the plugin reads them. */
class ShippedInfoTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @TempDir
    Path folder;

    private static Logger quiet() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return logger;
    }

    private static InputStream shipped(String name) {
        return ShippedInfoTest.class.getResourceAsStream("/" + name);
    }

    private static YamlConfiguration yaml(String resource) throws Exception {
        try (InputStream stream = shipped(resource)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            return yaml;
        }
    }

    private Catalog catalog() throws Exception {
        Set<String> groups = yaml("groups.yml").getConfigurationSection("groups").getKeys(false);
        MaterialSource materials = new TestMaterials();
        return Catalog.load(folder.resolve("data"), ShippedInfoTest::shipped, ShippedTypes.of(groups), materials,
            quiet());
    }

    private Messages messages() {
        return Messages.load(folder.resolve("lang-data"), () -> shipped("lang/en.yml"), quiet(), "en", true);
    }

    private static List<String> ids(List<EnchantmentDefinition> definitions) {
        return definitions.stream().map(EnchantmentDefinition::id).toList();
    }

    /** The chance at {@code level} as the {@code chance} key of a trigger in a file gives it. */
    private static double chance(Object written, int level) {
        if (written == null) {
            return 100;
        }
        if (written instanceof Number number) {
            return number.doubleValue();
        }
        Map<?, ?> scaled = (Map<?, ?>) written;
        double base = ((Number) scaled.get("base")).doubleValue();
        Object perLevel = scaled.get("per-level");
        Object max = scaled.get("max");
        double value = base + (perLevel == null ? 0 : ((Number) perLevel).doubleValue()) * (level - 1);
        return Math.max(0, Math.min(max == null ? 100 : ((Number) max).doubleValue(), value));
    }

    /** Whether {@code trigger} in a file runs on {@code interval} at 100 percent at every level up to {@code max}. */
    private static boolean always(Map<?, ?> trigger, int max) {
        return "interval".equals(trigger.get("trigger"))
            && IntStream.rangeClosed(1, max).allMatch(level -> chance(trigger.get("chance"), level) >= 100);
    }

    /** {@code named} and every group those include in the shipped {@code groups.yml}, directly or not. */
    private static Set<String> reached(Set<String> named, YamlConfiguration groups) {
        Set<String> reached = new HashSet<>();
        List<String> open = new ArrayList<>(named);
        while (!open.isEmpty()) {
            String group = open.removeLast();
            if (reached.add(group)) {
                open.addAll(groups.getStringList("groups." + group + ".include"));
            }
        }
        return reached;
    }

    @Test
    void everyEnabledEnchantmentIsListedOnceUnderEachGroupItsFileNamesAndEachGroupThoseInclude() throws Exception {
        Catalog catalog = catalog();
        YamlConfiguration groupFile = yaml("groups.yml");
        EnchantmentRegistry registry = catalog.enchantments();
        InfoIndex index = InfoIndex.of(catalog.groups(), registry);

        assertThat(registry.size()).isGreaterThan(50);
        assertThat(registry.find("example")).hasValueSatisfying(example -> assertThat(example.enabled()).isFalse());
        assertThat(index.enabled()).hasSize((int) registry.all().stream().filter(EnchantmentDefinition::enabled)
            .count()).extracting(EnchantmentDefinition::id).doesNotContain("example");
        assertThat(index.groups()).isNotEmpty().allSatisfy(group -> assertThat(index.under(group)).isNotEmpty())
            .isSubsetOf(catalog.groups().ids());
        assertThat(new ArrayList<>(catalog.groups().ids()).stream().filter(index.groups()::contains).toList())
            .containsExactlyElementsOf(index.groups());
        for (EnchantmentDefinition definition : registry.all()) {
            YamlConfiguration file = yaml("enchantments/" + definition.id() + ".yml");
            Set<String> named = new HashSet<>(file.getStringList("groups"));
            Set<String> reached = reached(named, groupFile);
            for (String group : catalog.groups().ids()) {
                long listed = index.under(group).stream().filter(shown -> shown.id().equals(definition.id())).count();
                assertThat(listed).as(definition.id() + " under " + group)
                    .isEqualTo(definition.enabled() && reached.contains(group) ? 1 : 0);
            }
            if (definition.enabled()) {
                assertThat(index.groups()).as(definition.id()).containsAll(reached);
            }
        }
        assertThat(index.under("no_such_group")).isEmpty();
        assertThat(index.under("helmet")).extracting(EnchantmentDefinition::id).contains("insomnia", "valor");
        assertThat(index.under("pickaxe")).isNotEmpty();
    }

    @Test
    void theDetailsOfEveryEnabledEnchantmentHoldTheNumbersOfItsFile() throws Exception {
        Catalog catalog = catalog();
        EnchantmentRegistry registry = catalog.enchantments();
        Map<String, Set<String>> conflicts = new TreeMap<>();
        for (EnchantmentDefinition definition : registry.all()) {
            for (String other : yaml("enchantments/" + definition.id() + ".yml").getStringList("conflicts")) {
                conflicts.computeIfAbsent(definition.id(), id -> new TreeSet<>()).add(other);
                conflicts.computeIfAbsent(other, id -> new TreeSet<>()).add(definition.id());
            }
        }
        int checked = 0;
        for (EnchantmentDefinition definition : InfoIndex.of(catalog.groups(), registry).enabled()) {
            YamlConfiguration file = yaml("enchantments/" + definition.id() + ".yml");
            InfoDetail detail = InfoDetail.of(definition, registry, catalog.groups(), catalog.categories());
            int max = file.getInt("max-level");

            assertThat(detail.id()).isEqualTo(definition.id());
            assertThat(detail.maxLevel()).as(definition.id()).isEqualTo(max);
            assertThat(detail.groups()).as(definition.id())
                .containsExactlyInAnyOrderElementsOf(file.getStringList("groups"));
            assertThat(detail.categories()).extracting(Category::id).as(definition.id())
                .containsExactlyInAnyOrderElementsOf(file.getStringList("categories"));
            assertThat(detail.conflicts()).as(definition.id())
                .containsExactlyElementsOf(conflicts.getOrDefault(definition.id(), Set.of()));
            List<Map<?, ?>> triggers = file.getMapList("triggers").stream()
                .filter(trigger -> !always(trigger, max)).toList();
            assertThat(detail.chances()).as(definition.id()).hasSize(triggers.size());
            for (int trigger = 0; trigger < triggers.size(); trigger++) {
                InfoDetail.Chance shown = detail.chances().get(trigger);
                assertThat(shown.trigger()).isEqualTo(triggers.get(trigger).get("trigger"));
                assertThat(shown.percents()).as(definition.id()).hasSize(max);
                for (int level = 1; level <= max; level++) {
                    assertThat(shown.percents().get(level - 1)).as(definition.id() + " level " + level)
                        .isEqualTo(chance(triggers.get(trigger).get("chance"), level));
                }
            }
            checked++;
        }
        assertThat(checked).isGreaterThan(50);
    }

    @Test
    void theLinesShowTheNumbersOfTheFile() throws Exception {
        Catalog catalog = catalog();
        InfoText text = new InfoText(messages());
        InfoDetail lifesteal = InfoDetail.of(catalog.enchantments().find("lifesteal").orElseThrow(),
            catalog.enchantments(), catalog.groups(), catalog.categories());

        List<String> lines = text.chat(Locale.ENGLISH, lifesteal).stream().map(PLAIN::serialize).toList();

        assertThat(lines).containsExactly("LifeSteal (lifesteal)", "A hit may heal the attacker.",
            "Levels: 1 to 5", "Goes on: Swords", "Found in: Common, Rare, Legendary",
            "Cannot share an item with: none", "Chance on a hit: 15%, 20%, 25%, 30%, 35%");
    }

    @Test
    void twoTriggersOfAFileWithTheSameChanceShowAsOneLine() throws Exception {
        Catalog catalog = catalog();
        InfoText text = new InfoText(messages());
        InfoDetail frenzy = InfoDetail.of(catalog.enchantments().find("frenzy").orElseThrow(),
            catalog.enchantments(), catalog.groups(), catalog.categories());

        List<String> lines = text.chat(Locale.ENGLISH, frenzy).stream().map(PLAIN::serialize).toList();

        assertThat(frenzy.chances()).hasSize(2);
        assertThat(lines).filteredOn(line -> line.startsWith("Chance on")).containsExactly(
            "Chance on a hit: 100%, 100%");
    }

    @Test
    void anEnchantmentWithTriggersAndPassivesShowsBoth() throws Exception {
        Catalog catalog = catalog();
        InfoText text = new InfoText(messages());
        InfoDetail insomnia = InfoDetail.of(catalog.enchantments().find("insomnia").orElseThrow(),
            catalog.enchantments(), catalog.groups(), catalog.categories());

        assertThat(insomnia.passive()).isTrue();
        assertThat(text.chat(Locale.ENGLISH, insomnia).stream().map(PLAIN::serialize).toList()).endsWith(
            "Chance: always, while the item is worn or held", "Chance on taking damage: 10%");
        assertThat(InfoDetail.of(catalog.enchantments().find("lifesteal").orElseThrow(), catalog.enchantments(),
            catalog.groups(), catalog.categories()).passive()).isFalse();
    }

    @Test
    void anIntervalBindingThatAlwaysRunsShowsTheAlwaysLine() throws Exception {
        EnchantmentDefinition aura = InfoFixtures.definition("aura", true, 3, Set.of("boots"), Set.of(), Set.of(),
            List.of(InfoFixtures.trigger("interval", Scaled.constant(100))));
        EnchantmentDefinition rain = InfoFixtures.definition("rain", true, 3, Set.of("boots"), Set.of(), Set.of(),
            List.of(InfoFixtures.trigger("interval", new Scaled(5, 5, 0, 100))));
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(aura, rain));
        InfoText text = new InfoText(messages());

        List<String> always = text.chat(Locale.ENGLISH, InfoDetail.of(aura, registry, InfoFixtures.groups(),
            InfoFixtures.categories())).stream().map(PLAIN::serialize).toList();
        List<String> rolled = text.chat(Locale.ENGLISH, InfoDetail.of(rain, registry, InfoFixtures.groups(),
            InfoFixtures.categories())).stream().map(PLAIN::serialize).toList();

        assertThat(always).endsWith("Cannot share an item with: none",
            "Chance: always, while the item is worn or held");
        assertThat(rolled).endsWith("Cannot share an item with: none",
            "Chance on a check each second: 5%, 10%, 15%");
    }

    @Test
    void theInfoOfTheNewOriginalsNamesWhatStartsThem() throws Exception {
        Catalog catalog = catalog();
        InfoText text = new InfoText(messages());
        Map<String, List<String>> lines = new TreeMap<>();
        for (String id : List.of("cure", "extinguish", "iron_stance", "nightfall")) {
            lines.put(id, text.chat(Locale.ENGLISH, InfoDetail.of(catalog.enchantments().find(id).orElseThrow(),
                catalog.enchantments(), catalog.groups(), catalog.categories())).stream().map(PLAIN::serialize)
                .toList());
        }

        assertThat(lines.get("cure")).endsWith("Cannot share an item with: none",
            "Chance on a check each second: 20%, 30%, 40%");
        assertThat(lines.get("extinguish")).contains("Chance on taking damage: 20%, 35%, 50%");
        assertThat(lines.get("iron_stance")).endsWith("Cannot share an item with: none",
            "Chance: always, while the item is worn or held").noneMatch(line -> line.startsWith("Chance on"));
        assertThat(lines.get("nightfall")).contains("Chance on a shot that lands: 10%, 15%, 20%");
    }

    @Test
    void aReloadShowsTheNewNumbers() throws Exception {
        Catalog catalog = catalog();
        Path file = folder.resolve("data/enchantments/lifesteal.yml");
        Files.writeString(file, Files.readString(file).replace("max-level: 5", "max-level: 2")
            .replace("{base: 15, per-level: 5}", "{base: 40, per-level: 20}"));

        assertThat(catalog.reload()).isTrue();
        InfoDetail detail = InfoDetail.of(catalog.enchantments().find("lifesteal").orElseThrow(),
            catalog.enchantments(), catalog.groups(), catalog.categories());

        assertThat(detail.maxLevel()).isEqualTo(2);
        assertThat(detail.chances()).containsExactly(new InfoDetail.Chance("melee_hit", List.of(40.0, 60.0)));
    }

    @Test
    void theSearchFindsAnEnchantmentByAPartOfItsNameInTheLanguageOfThePlayer() throws Exception {
        Catalog catalog = catalog();
        Files.createDirectories(folder.resolve("lang-data/lang"));
        Files.writeString(folder.resolve("lang-data/lang/de.yml"), """
            enchant:
              lifesteal:
                name: "Lebensraub"
              viper:
                name: "Natterngift"
            """);
        InfoText text = new InfoText(messages());
        List<EnchantmentDefinition> enabled = InfoIndex.of(catalog.groups(), catalog.enchantments()).enabled();

        assertThat(ids(InfoSearch.find(enabled, "BENSRAU", id -> text.plainName(Locale.GERMAN, id))))
            .containsExactly("lifesteal");
        assertThat(ids(InfoSearch.find(enabled, " gift ", id -> text.plainName(Locale.GERMAN, id))))
            .containsExactly("viper");
        assertThat(ids(InfoSearch.find(enabled, "bensrau", id -> text.plainName(Locale.ENGLISH, id)))).isEmpty();
        assertThat(ids(InfoSearch.find(enabled, "vampi", id -> text.plainName(Locale.GERMAN, id))))
            .containsExactly("vampire");
        assertThat(ids(InfoSearch.find(enabled, "example", id -> text.plainName(Locale.ENGLISH, id)))).isEmpty();
        assertThat(InfoSearch.find(enabled, "", id -> text.plainName(Locale.ENGLISH, id))).hasSameSizeAs(enabled);
    }

    @Test
    void theMenuShowsAGroupOrASearchByTheNamesInTheLanguageOfThePlayer() throws Exception {
        Catalog catalog = catalog();
        Files.createDirectories(folder.resolve("lang-data/lang"));
        Files.writeString(folder.resolve("lang-data/lang/de.yml"), """
            enchant:
              lifesteal:
                name: "Zebrabiss"
              viper:
                name: "Natterngift"
            """);
        InfoText text = new InfoText(messages());
        InfoIndex index = InfoIndex.of(catalog.groups(), catalog.enchantments());

        List<String> german = ids(InfoSearch.shown(InfoView.group("sword"), index,
            text, Locale.GERMAN));
        List<String> english = ids(InfoSearch.shown(InfoView.group("sword"), index,
            text, Locale.ENGLISH));

        assertThat(german).containsExactlyInAnyOrderElementsOf(ids(index.under("sword"))).endsWith("lifesteal");
        assertThat(english).containsExactlyInAnyOrderElementsOf(german);
        assertThat(english.getLast()).isNotEqualTo("lifesteal");
        assertThat(ids(InfoSearch.shown(InfoView.search("ZEBRA"), index, text, Locale.GERMAN)))
            .containsExactly("lifesteal");
        assertThat(InfoSearch.shown(InfoView.search("ZEBRA"), index, text, Locale.ENGLISH))
            .isEmpty();
        assertThat(InfoSearch.shown(InfoView.groups(), index, text, Locale.GERMAN)).isEmpty();
    }
}
