package so.alaz.glintwork.ce;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.MemoryKitCooldowns;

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

    /** The time of the imports of the tests, before the end of every kit cooldown their files hold. */
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T12:00:00Z"), ZoneOffset.UTC);

    private CeFilesFixture() {
    }

    /** The import of the files on a server with {@link #SERVER} and {@link #CATALOG}. */
    static CeFilesImport files() {
        return files(new TestBlocks());
    }

    /** The import of the files on a server with the types of {@code source}, with kit cooldowns in memory. */
    static CeFilesImport files(MaterialSource source) {
        return files(source, new MemoryKitCooldowns(CLOCK), CLOCK);
    }

    /** The import of the files on a server with the types of {@code source} and the kit cooldowns {@code store}. */
    static CeFilesImport files(MaterialSource source, KitCooldowns store, Clock clock) {
        return new CeFilesImport(CeConfigFixture.DEFAULTS, CeAliases.load(), CeDefaults.load(), source, () -> CATALOG,
            SERVER, CeKitFixture.server(), CeKitFixture.PATTERNS::contains, store, clock);
    }

    static MemoryFile tinkerer() {
        return new MemoryFile("tinkerer.yml", CeConfigFixture.shipped("/tinkerer.yml"));
    }
}
