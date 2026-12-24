package so.alaz.glintwork.ce;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import so.alaz.glintwork.definition.MaterialSource;

/** What the tests of the import of {@code Tinker.yml}, {@code BlockList.yml} and {@code HeadMap.yml} share. */
final class CeFilesFixture {

    /** The keys of the 42 vanilla enchantments the default {@code Tinker.yml} names. */
    static final Set<String> SERVER = Stream.of("protection", "fire_protection", "feather_falling",
        "blast_protection", "projectile_protection", "respiration", "aqua_affinity", "thorns", "depth_strider",
        "frost_walker", "vanishing_curse", "swift_sneak", "soul_speed", "sharpness", "smite", "bane_of_arthropods",
        "knockback", "fire_aspect", "looting", "binding_curse", "mending", "sweeping_edge", "efficiency",
        "silk_touch", "unbreaking", "fortune", "power", "punch", "flame", "infinity", "quick_charge", "multishot",
        "piercing", "luck_of_the_sea", "lure", "density", "wind_burst", "breach", "riptide", "impaling", "loyalty",
        "channeling").map(path -> "minecraft:" + path).collect(Collectors.toUnmodifiableSet());

    /** The ids of every enchantment CrazyEnchantments 2.9.0 has, as Glintwork names them. */
    static final Set<String> CATALOG = Set.copyOf(CeAliases.load().all().values());

    private CeFilesFixture() {
    }

    /** The import of the three files on a server with {@link #SERVER} and {@link #CATALOG}. */
    static CeFilesImport files() {
        return files(new TestBlocks());
    }

    /** The import of the three files on a server with the types of {@code source}. */
    static CeFilesImport files(MaterialSource source) {
        return new CeFilesImport(CeConfigFixture.DEFAULTS, CeAliases.load(), CeDefaults.load(), source, () -> CATALOG,
            SERVER, CeKitFixture.server(), CeKitFixture.PATTERNS::contains);
    }

    static MemoryFile tinkerer() {
        return new MemoryFile("tinkerer.yml", CeConfigFixture.shipped("/tinkerer.yml"));
    }
}
