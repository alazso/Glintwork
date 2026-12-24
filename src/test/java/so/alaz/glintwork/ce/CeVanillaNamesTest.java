package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CeVanillaNamesTest {

    private static final Map<String, String> OLD_NAMES = Map.ofEntries(
        Map.entry("PROTECTION_ENVIRONMENTAL", "protection"), Map.entry("PROTECTION_FIRE", "fire_protection"),
        Map.entry("PROTECTION_FALL", "feather_falling"), Map.entry("PROTECTION_EXPLOSIONS", "blast_protection"),
        Map.entry("PROTECTION_PROJECTILE", "projectile_protection"), Map.entry("OXYGEN", "respiration"),
        Map.entry("WATER_WORKER", "aqua_affinity"), Map.entry("DAMAGE_ALL", "sharpness"),
        Map.entry("DAMAGE_UNDEAD", "smite"), Map.entry("DAMAGE_ARTHROPODS", "bane_of_arthropods"),
        Map.entry("LOOT_BONUS_MOBS", "looting"), Map.entry("DIG_SPEED", "efficiency"),
        Map.entry("DURABILITY", "unbreaking"), Map.entry("LOOT_BONUS_BLOCKS", "fortune"),
        Map.entry("ARROW_DAMAGE", "power"), Map.entry("ARROW_KNOCKBACK", "punch"), Map.entry("ARROW_FIRE", "flame"),
        Map.entry("ARROW_INFINITE", "infinity"), Map.entry("LUCK", "luck_of_the_sea"));

    @Test
    void eachOldNameStandsForTheKeyPathOfItsEnchantmentInAnyLetterCase() {
        assertThat(OLD_NAMES).hasSize(19);
        OLD_NAMES.forEach((name, path) -> {
            assertThat(CeVanillaNames.old(name)).as(name).contains(path);
            assertThat(CeVanillaNames.old(name.toLowerCase(Locale.ROOT))).as(name).contains(path);
            assertThat(CeVanillaNames.path(name)).as(name).isEqualTo(path);
            assertThat(CeVanillaNames.path("Oxygen")).isEqualTo("respiration");
            assertThat(CeVanillaNames.name(path)).as(path).isEqualTo(name);
        });
    }

    @Test
    void aNameThatIsNoOldNameIsItsOwnKeyPath() {
        assertThat(CeVanillaNames.old("THORNS")).isEmpty();
        assertThat(CeVanillaNames.old("respiration")).isEmpty();
        assertThat(CeVanillaNames.old("")).isEmpty();
        assertThat(CeVanillaNames.path("Sweeping_Edge")).isEqualTo("sweeping_edge");
        assertThat(CeVanillaNames.path("THORNS")).isEqualTo("thorns");
        assertThat(CeVanillaNames.name("thorns")).isEqualTo("THORNS");
        assertThat(CeVanillaNames.name("swift_sneak")).isEqualTo("SWIFT_SNEAK");
    }
}
