package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CeKitIdsTest {

    @Test
    void aNameIsLowerCaseWithAnUnderscoreForEveryOtherCharacter() {
        assertThat(CeKitIds.id("PeaceKeeper")).isEqualTo("peacekeeper");
        assertThat(CeKitIds.id("Night-Raid")).isEqualTo("night_raid");
        assertThat(CeKitIds.id("night raid 2")).isEqualTo("night_raid_2");
        assertThat(CeKitIds.id("snake_case")).isEqualTo("snake_case");
    }

    @Test
    void aNameThatDoesNotStartWithALetterGetsKitInFront() {
        assertThat(CeKitIds.id("1st")).isEqualTo("kit_1st");
        assertThat(CeKitIds.id("_hidden")).isEqualTo("kit__hidden");
        assertThat(CeKitIds.id("")).isEqualTo("kit_");
    }

    @Test
    void aNonLatinNameKeepsItsLengthInUnderscores() {
        assertThat(CeKitIds.id("Ärger")).isEqualTo("kit__rger");
        assertThat(CeKitIds.id("Воин")).isEqualTo("kit_____");
        assertThat(CeKitIds.id("Маг")).isEqualTo("kit____");
    }

    @Test
    void anIdIsCutAtSixtyFourCharacters() {
        String id = CeKitIds.id("a".repeat(80));

        assertThat(id).hasSize(64).isEqualTo("a".repeat(64));
        assertThat(CeKitIds.id("9" + "b".repeat(80))).hasSize(64).startsWith("kit_9b");
    }

    @Test
    void twoNamesWithOneIdGetNumberedIds() {
        Map<String, String> ids = CeKitIds.assign(List.of("Воин", "Hero", "Мага", "hero", "HERO", "hero_2"));

        assertThat(ids).containsExactly(Map.entry("Воин", "kit_____"), Map.entry("Hero", "hero"),
            Map.entry("Мага", "kit_____" + "_2"), Map.entry("hero", "hero_2"), Map.entry("HERO", "hero_3"),
            Map.entry("hero_2", "hero_2_2"));
        assertThat(ids.values()).doesNotHaveDuplicates();
    }

    @Test
    void aNumberedIdStaysWithinSixtyFourCharacters() {
        String name = "c".repeat(70);

        Map<String, String> ids = CeKitIds.assign(List.of(name, name.toUpperCase(java.util.Locale.ROOT)));

        assertThat(ids.get(name)).isEqualTo("c".repeat(64));
        assertThat(ids.get(name.toUpperCase(java.util.Locale.ROOT))).hasSize(64).endsWith("c_2");
    }
}
