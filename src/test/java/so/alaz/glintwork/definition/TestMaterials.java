package so.alaz.glintwork.definition;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/**
 * The names of the Paper API on the test classpath as items and as blocks, with two item tags, the block tags the
 * shipped block groups name, and the block tag logs, which also holds wood, stripped logs and stems; and its entity
 * types, with two entity type tags.
 */
public final class TestMaterials implements MaterialSource {

    private static final Set<String> ITEMS = Arrays.stream(Material.values())
        .map(Material::name)
        .filter(name -> !name.startsWith("LEGACY_"))
        .map(name -> name.toLowerCase(Locale.ROOT))
        .collect(Collectors.toUnmodifiableSet());

    private static final Map<String, Set<String>> TAGS = Map.of(
        "swords", Set.of("wooden_sword", "stone_sword", "iron_sword", "golden_sword", "diamond_sword",
            "netherite_sword"),
        "empty", Set.of());

    /** The block tags, with the blocks they hold. */
    public static final Map<String, Set<String>> BLOCK_TAGS = Map.ofEntries(
        Map.entry("coal_ores", Set.of("coal_ore", "deepslate_coal_ore")),
        Map.entry("copper_ores", Set.of("copper_ore", "deepslate_copper_ore")),
        Map.entry("iron_ores", Set.of("iron_ore", "deepslate_iron_ore")),
        Map.entry("gold_ores", Set.of("gold_ore", "deepslate_gold_ore", "nether_gold_ore")),
        Map.entry("redstone_ores", Set.of("redstone_ore", "deepslate_redstone_ore")),
        Map.entry("lapis_ores", Set.of("lapis_ore", "deepslate_lapis_ore")),
        Map.entry("diamond_ores", Set.of("diamond_ore", "deepslate_diamond_ore")),
        Map.entry("emerald_ores", Set.of("emerald_ore", "deepslate_emerald_ore")),
        Map.entry("logs", Set.of("oak_log", "birch_log", "spruce_log", "oak_wood", "stripped_oak_log",
            "crimson_stem")),
        Map.entry("overworld_natural_logs", Set.of("oak_log", "birch_log", "spruce_log", "jungle_log", "acacia_log",
            "dark_oak_log", "pale_oak_log", "mangrove_log", "cherry_log")),
        Map.entry("leaves", Set.of("oak_leaves", "birch_leaves", "spruce_leaves", "azalea_leaves", "mangrove_leaves")),
        Map.entry("wart_blocks", Set.of("nether_wart_block", "warped_wart_block")),
        Map.entry("base_stone_overworld", Set.of("stone", "granite", "diorite", "andesite", "tuff", "deepslate")),
        Map.entry("base_stone_nether", Set.of("netherrack", "basalt", "blackstone")),
        Map.entry("terracotta", Set.of("terracotta", "white_terracotta")));

    /** The id of every entity type of the Paper API on the test classpath. */
    public static final Set<String> ENTITIES = Arrays.stream(EntityType.values())
        .filter(type -> type != EntityType.UNKNOWN)
        .map(type -> type.name().toLowerCase(Locale.ROOT))
        .collect(Collectors.toUnmodifiableSet());

    /** The entity type tags, with the entity types they hold. */
    public static final Map<String, Set<String>> ENTITY_TAGS = Map.of(
        "skeletons", Set.of("skeleton", "stray", "wither_skeleton", "bogged"),
        "empty", Set.of());

    @Override
    public Set<String> items() {
        return ITEMS;
    }

    @Override
    public Optional<Set<String>> tag(String name) {
        return Optional.ofNullable(TAGS.get(name));
    }

    @Override
    public Set<String> blocks() {
        return ITEMS;
    }

    @Override
    public Optional<Set<String>> blockTag(String name) {
        return Optional.ofNullable(BLOCK_TAGS.get(name));
    }

    @Override
    public Set<String> entities() {
        return ENTITIES;
    }

    @Override
    public Optional<Set<String>> entityTag(String name) {
        return Optional.ofNullable(ENTITY_TAGS.get(name));
    }
}
