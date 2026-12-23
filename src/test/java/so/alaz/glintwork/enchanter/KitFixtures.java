package so.alaz.glintwork.enchanter;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

/** A server of fixed sets, a small catalog and kit files the kit tests share. */
final class KitFixtures {

    /** The item text the fixed server reads as a potion. */
    static final String POTION = "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]";
    /** The item text the fixed server reads as a sword that holds Glintwork data. */
    static final String ENCHANTED = "minecraft:iron_sword[custom_data={glintwork:1}]";
    /** The item text the fixed server reads as pearls that stack to 4. */
    static final String PEARLS = "minecraft:ender_pearl[max_stack_size=4]";

    /** A kit file that gives one bread and names nothing else. */
    static final String MINIMAL = """
        config-version: 1
        items:
          - material: bread
        """;

    private static final Map<String, KitServer.ItemType> ITEMS = Map.ofEntries(
        type("chest", 64, 0), type("bread", 64, 0), type("stone", 64, 0), type("ender_pearl", 16, 0),
        type("enchanted_book", 1, 0), type("potion", 1, 0), type("player_head", 64, 0),
        type("iron_helmet", 1, 165), type("iron_chestplate", 1, 240), type("iron_leggings", 1, 225),
        type("iron_boots", 1, 195), type("iron_sword", 1, 250), type("diamond_sword", 1, 1561),
        type("leather_helmet", 1, 55));

    private KitFixtures() {
    }

    private static Map.Entry<String, KitServer.ItemType> type(String id, int stackSize, int durability) {
        return Map.entry(id, new KitServer.ItemType(id, stackSize, durability));
    }

    /** A server with a handful of items, enchantments, trims and flags. */
    static KitServer server() {
        return new KitServer(id -> Optional.ofNullable(ITEMS.get(id)),
            Set.of("minecraft:protection", "minecraft:respiration", "minecraft:feather_falling",
                "minecraft:sharpness")::contains,
            Set.of("copper", "minecraft:copper", "quartz")::contains, Set.of("coast", "sentry")::contains,
            Set.of("hide_armor_trim", "hide_enchants", "hide_attributes"),
            text -> switch (text) {
                case POTION -> KitServer.ItemText.found(ITEMS.get("potion"), false);
                case ENCHANTED -> KitServer.ItemText.found(ITEMS.get("iron_sword"), true);
                case PEARLS -> KitServer.ItemText.found(new KitServer.ItemType("ender_pearl", 4, 0), false);
                default -> KitServer.ItemText.refused("names no item of this server");
            });
    }

    /** An enchantment of the category common that takes the item group {@code group}. */
    static EnchantmentDefinition definition(String id, boolean enabled, int max, String group,
                                                    String... conflicts) {
        return new EnchantmentDefinition(id, enabled, max, Set.of(group), Set.of(), Set.of("common"),
            Set.of(conflicts), List.of(), List.of(), null);
    }

    /**
     * A catalog of six enchantments: hulk up to 2 and overload up to 5 on armor, which exclude each other, gears up
     * to 3 on boots, glowing up to 1 on helmets, lifesteal up to 3 on swords and the switched-off dormant on armor.
     */
    static EnchantmentRegistry registry() {
        return EnchantmentRegistry.of(List.of(definition("hulk", true, 2, "armor", "overload"),
            definition("overload", true, 5, "armor"), definition("gears", true, 3, "boots"),
            definition("glowing", true, 1, "helmet"), definition("lifesteal", true, 3, "sword"),
            definition("dormant", false, 3, "armor")));
    }

    /** The item groups of the shipped {@code groups.yml}. */
    static ItemGroups groups() {
        try {
            return ItemGroups.read(StrictYaml.parse(shipped("groups.yml"), "groups.yml"), "groups.yml",
                new TestMaterials());
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** The text of a file of the plugin jar. */
    static String shipped(String name) {
        try (InputStream stream = KitFixtures.class.getResourceAsStream("/" + name)) {
            if (stream == null) {
                throw new IllegalStateException(name + " is not in the jar");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    static Eligibility eligibility(EnchantSettings settings) {
        return eligibility(registry(), settings);
    }

    /** The policy over {@code registry} with the shipped groups and limits. */
    static Eligibility eligibility(EnchantmentRegistry registry) {
        return eligibility(registry, EnchantSettings.DEFAULTS);
    }

    private static Eligibility eligibility(EnchantmentRegistry registry, EnchantSettings settings) {
        ItemGroups groups = groups();
        return new Eligibility(() -> registry, () -> groups, () -> settings, line -> { });
    }

    /** A parser over {@link #server()} and {@link #registry()} with the shipped limits. */
    static KitParser parser() {
        return new KitParser(server(), eligibility(EnchantSettings.DEFAULTS));
    }

    /** The kit of {@code text}, parsed as the file {@code id.yml}. */
    static Kit kit(String id, String text) throws ConfigLoadException {
        return parser().parse(id, id + ".yml", StrictYaml.parse(text, id + ".yml")).entry();
    }

    /** The kit of {@link #MINIMAL} with {@code more} after it, parsed as {@code starter.yml}. */
    static Kit with(String more) throws ConfigLoadException {
        return kit("starter", MINIMAL + more);
    }

    /** The kit of a file whose one item has the keys {@code keys}, each on a line of its own. */
    static KitItem item(String... keys) throws ConfigLoadException {
        return kit("starter", items(keys)).items().getFirst();
    }

    /** A kit file whose one item has the keys {@code keys}, each on a line of its own. */
    static String items(String... keys) {
        return "config-version: 1\nitems:\n  - " + String.join("\n    ", keys) + "\n";
    }

    /** The problems of {@code text} parsed as {@code starter.yml} by {@code parser}, which refuses it. */
    static List<ConfigProblem> problems(KitParser parser, String text) {
        try {
            YamlConfiguration yaml = StrictYaml.parse(text, "starter.yml");
            parser.parse("starter", "starter.yml", yaml);
        } catch (ConfigLoadException failure) {
            return failure.problems();
        }
        throw new AssertionError("the file loads");
    }

    /** The error lines of {@code text} parsed as {@code starter.yml}, which the parser refuses. */
    static List<String> errors(String text) {
        return problems(parser(), text).stream().map(ConfigProblem::message).toList();
    }
}
