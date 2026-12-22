package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import org.bukkit.entity.Bee;
import org.bukkit.entity.Endermite;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;

class AllyProfileTest {

    @Test
    void theIdsAreTheNamesDefinitionFilesUse() {
        assertThat(AllyProfile.ids()).containsExactly("wolf", "iron_golem", "zombie", "silverfish", "endermite",
            "bee");
        assertThat(AllyProfile.values()).extracting(AllyProfile::id)
            .containsExactlyElementsOf(AllyProfile.ids());
    }

    @Test
    void aKindIsFoundByItsId() {
        for (AllyProfile profile : AllyProfile.values()) {
            assertThat(AllyProfile.find(profile.id())).contains(profile);
        }
        assertThat(AllyProfile.find("iron golem")).isEmpty();
        assertThat(AllyProfile.find("WOLF")).isEmpty();
        assertThat(AllyProfile.find("creeper")).isEmpty();
        assertThat(AllyProfile.find("")).isEmpty();
    }

    @Test
    void theLabelsAreTheNamesDiagnosticsUse() {
        assertThat(AllyProfile.values()).extracting(AllyProfile::label).containsExactly("wolf", "iron golem",
            "zombie", "silverfish", "endermite", "bee");
    }

    @Test
    void eachKindSpawnsItsOwnMob() {
        assertThat(AllyProfile.values()).extracting(AllyProfile::type).containsExactly(Wolf.class, IronGolem.class,
            Zombie.class, Silverfish.class, Endermite.class, Bee.class);
    }

    @Test
    void theBoxesAreTheOnesTheServerGivesEachKind() {
        assertThat(AllyProfile.values()).extracting(AllyProfile::width, AllyProfile::height).containsExactly(
            tuple(0.6, 0.85), tuple(1.4, 2.7), tuple(0.6, 1.95), tuple(0.4, 0.3), tuple(0.4, 0.3),
            tuple(0.55, 0.5));
    }

    @Test
    void everyKindButTheBeeNeedsGround() {
        assertThat(AllyProfile.values()).filteredOn(AllyProfile::ground).containsExactly(AllyProfile.WOLF,
            AllyProfile.IRON_GOLEM, AllyProfile.ZOMBIE, AllyProfile.SILVERFISH, AllyProfile.ENDERMITE);
    }

    @Test
    void zombiesSilverfishAndEndermitesAreNotAllowedOnPeaceful() {
        assertThat(AllyProfile.values()).filteredOn(profile -> !profile.peaceful()).containsExactly(
            AllyProfile.ZOMBIE, AllyProfile.SILVERFISH, AllyProfile.ENDERMITE);
        assertThat(AllyProfile.values()).filteredOn(AllyProfile::peaceful).containsExactly(AllyProfile.WOLF,
            AllyProfile.IRON_GOLEM, AllyProfile.BEE);
    }
}
