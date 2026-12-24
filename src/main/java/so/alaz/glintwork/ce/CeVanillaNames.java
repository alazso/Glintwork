package so.alaz.glintwork.ce;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The old Bukkit names of vanilla enchantments, such as {@code DURABILITY} for {@code minecraft:unbreaking}, that the
 * files of CrazyEnchantments use. CrazyEnchantments 2.9.0 reads its {@code Tinker.yml} by these names, and its kits
 * by the key only.
 */
final class CeVanillaNames {

    /** The key path of each old name. */
    private static final Map<String, String> PATHS = Map.ofEntries(
        Map.entry("PROTECTION_ENVIRONMENTAL", "protection"), Map.entry("PROTECTION_FIRE", "fire_protection"),
        Map.entry("PROTECTION_FALL", "feather_falling"), Map.entry("PROTECTION_EXPLOSIONS", "blast_protection"),
        Map.entry("PROTECTION_PROJECTILE", "projectile_protection"), Map.entry("OXYGEN", "respiration"),
        Map.entry("WATER_WORKER", "aqua_affinity"), Map.entry("DAMAGE_ALL", "sharpness"),
        Map.entry("DAMAGE_UNDEAD", "smite"), Map.entry("DAMAGE_ARTHROPODS", "bane_of_arthropods"),
        Map.entry("LOOT_BONUS_MOBS", "looting"), Map.entry("DIG_SPEED", "efficiency"),
        Map.entry("DURABILITY", "unbreaking"), Map.entry("LOOT_BONUS_BLOCKS", "fortune"),
        Map.entry("ARROW_DAMAGE", "power"), Map.entry("ARROW_KNOCKBACK", "punch"), Map.entry("ARROW_FIRE", "flame"),
        Map.entry("ARROW_INFINITE", "infinity"), Map.entry("LUCK", "luck_of_the_sea"));
    private static final Map<String, String> NAMES = PATHS.entrySet().stream()
        .collect(Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey));

    private CeVanillaNames() {
    }

    /** The key path, such as {@code unbreaking}, of the old name {@code name} in any letter case. */
    static Optional<String> old(String name) {
        return Optional.ofNullable(PATHS.get(name.toUpperCase(Locale.ROOT)));
    }

    /** The key path {@code name} stands for: the path of an old name, else {@code name} in lower case. */
    static String path(String name) {
        return old(name).orElse(name.toLowerCase(Locale.ROOT));
    }

    /** The name CrazyEnchantments 2.9.0 reads for the key path {@code path}: its old name, else it in upper case. */
    static String name(String path) {
        return NAMES.getOrDefault(path, path.toUpperCase(Locale.ROOT));
    }
}
