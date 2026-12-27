package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitParser;
import so.alaz.glintwork.enchanter.KitServer;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.StrictYaml;

/** A server, a kits folder and a language file that the tests of the kit import share. */
final class CeKitFixture {

    /** The banner patterns of the server. */
    static final Set<String> PATTERNS = Set.of("minecraft:stripe_top", "minecraft:creeper", "minecraft:border");

    private static final Set<String> SINGLE = Set.of("_helmet", "_chestplate", "_leggings", "_boots", "_sword",
        "_axe", "_pickaxe", "_shovel", "_hoe", "bow", "shield", "potion", "trident", "elytra");
    private static final Set<String> MATERIALS = Arrays.stream(Material.values()).map(Material::name)
        .filter(name -> !name.startsWith("LEGACY_")).map(name -> name.toLowerCase(Locale.ROOT))
        .collect(Collectors.toUnmodifiableSet());
    private static final Set<String> FLAGS = Arrays.stream(ItemFlag.values())
        .map(flag -> flag.name().toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());

    private CeKitFixture() {
    }

    /** The type of the item {@code id}, or empty for an id that is no item of the server. */
    private static Optional<KitServer.ItemType> type(String id) {
        if (!MATERIALS.contains(id) || id.equals("air")) {
            return Optional.empty();
        }
        boolean single = SINGLE.stream().anyMatch(id::endsWith);
        return Optional.of(new KitServer.ItemType(id, single ? 1 : 64, single ? 300 : 0));
    }

    /**
     * A server with the items of the Paper API, the vanilla enchantments of {@link CeFilesFixture#SERVER}, every
     * trim and the item flags of the API. It reads an item text as the item it names.
     */
    static KitServer server() {
        return new KitServer(CeKitFixture::type, CeFilesFixture.SERVER::contains, key -> true, key -> true, FLAGS,
            text -> {
                int bracket = text.indexOf('[');
                Optional<KitServer.ItemType> type = text.startsWith("minecraft:") && bracket > 0
                    ? type(text.substring("minecraft:".length(), bracket)) : Optional.empty();
                return type.map(found -> KitServer.ItemText.found(found, false))
                    .orElseGet(() -> KitServer.ItemText.refused("names no item of this server"));
            });
    }

    /** The import on {@link #server()} with the jar tables. */
    static CeKitImport kits() {
        return new CeKitImport(CeConfigFixture.DEFAULTS, CeAliases.load(), CeDefaults.load(), server(),
            PATTERNS::contains);
    }

    /** A kits folder and its record file held in memory, each step of which can be made to fail. */
    static final class MemoryStore implements CeKitImport.Store {

        final Map<String, String> files = new LinkedHashMap<>();
        final Set<String> received = new TreeSet<>();
        @Nullable IOException readFailure;
        @Nullable IOException createFailure;
        @Nullable IOException receivedFailure;
        @Nullable IOException recordFailure;
        int creates;
        int records;

        @Override
        public @Nullable String read(String id) throws IOException {
            if (readFailure != null) {
                throw readFailure;
            }
            return files.get(id);
        }

        @Override
        public boolean create(String id, String text) throws IOException {
            creates++;
            if (createFailure != null) {
                throw createFailure;
            }
            if (files.containsKey(id)) {
                return false;
            }
            files.put(id, text);
            return true;
        }

        @Override
        public Set<String> received() throws IOException {
            if (receivedFailure != null) {
                throw receivedFailure;
            }
            return Set.copyOf(received);
        }

        @Override
        public void record(Collection<String> names) throws IOException {
            records++;
            if (recordFailure != null) {
                throw recordFailure;
            }
            received.addAll(names);
        }
    }

    /** A policy that knows each of {@code ids} at every level on every item, and nothing else. */
    static Eligibility anything(Collection<String> ids) {
        EnchantmentRegistry registry = EnchantmentRegistry.of(ids.stream().map(id -> new EnchantmentDefinition(id,
            true, 255, Set.of("any"), Set.of(), Set.of("common"), Set.of(), List.of(), List.of(), null)).toList());
        return new Eligibility(() -> registry, () -> ItemGroups.EMPTY, () -> EnchantSettings.DEFAULTS, line -> { });
    }

    /** The kit of the kit file {@code text} of the id {@code id}, read over {@link #server()} and {@code policy}. */
    static Kit parse(String id, String text, Eligibility policy) throws Exception {
        return new KitParser(server(), policy).parse(id, id + ".yml", StrictYaml.parse(text, id + ".yml")).entry();
    }

    /** The enchantments of the plugin jar, as its files and its {@code groups.yml} give them. */
    static Eligibility shipped() throws Exception {
        YamlConfiguration groups = StrictYaml.parse(CeConfigFixture.shipped("/groups.yml"), "groups.yml");
        Set<String> groupIds = groups.getConfigurationSection("groups").getKeys(false);
        YamlConfiguration categories = StrictYaml.parse(CeConfigFixture.shipped("/categories.yml"),
            "categories.yml");
        Set<String> entityGroupIds = groups.getConfigurationSection(ItemGroups.ENTITY_GROUPS).getKeys(false);
        DefinitionParser parser = new DefinitionParser(ShippedTypes.of(groupIds), () -> new Vocabulary(groupIds,
            ShippedTypes.BLOCK_GROUPS, categories.getConfigurationSection("categories").getKeys(false),
            entityGroupIds));
        List<EnchantmentDefinition> definitions = new ArrayList<>();
        for (String file : CeConfigFixture.shipped("/enchantments/index.txt").lines()
            .filter(line -> !line.isBlank()).toList()) {
            definitions.add(parser.parse(file.replace(".yml", ""), file,
                StrictYaml.parse(CeConfigFixture.shipped("/enchantments/" + file), file)).entry());
        }
        EnchantmentRegistry registry = EnchantmentRegistry.of(definitions);
        ItemGroups items = ItemGroups.read(groups, "groups.yml", new TestMaterials());
        return new Eligibility(() -> registry, () -> items, () -> EnchantSettings.DEFAULTS, line -> { });
    }
}
