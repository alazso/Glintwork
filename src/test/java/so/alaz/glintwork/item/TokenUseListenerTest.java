package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class TokenUseListenerTest {

    @Test
    void sugarIsTakenByAHorseAndByNoOtherAnimal() {
        assertThat(TokenUseListener.mobTakes(Material.SUGAR, true, true, false, false)).isTrue();
        assertThat(TokenUseListener.mobTakes(Material.SUGAR, true, false, false, false)).isFalse();
    }

    @Test
    void anAnimalTakesItsBreedingFoodAndADye() {
        assertThat(TokenUseListener.mobTakes(Material.SUNFLOWER, true, false, true, false)).isTrue();
        assertThat(TokenUseListener.mobTakes(Material.SUNFLOWER, true, false, false, false)).isFalse();
        assertThat(TokenUseListener.mobTakes(Material.INK_SAC, true, false, false, true)).isTrue();
    }

    @Test
    void aBookIsTakenByNoMobSoMountingStays() {
        assertThat(TokenUseListener.mobTakes(Material.BOOK, true, true, false, false)).isFalse();
        assertThat(TokenUseListener.mobTakes(Material.BOOK, false, false, false, false)).isFalse();
    }

    @Test
    void aNameTagIsTakenByAnyMob() {
        assertThat(TokenUseListener.mobTakes(Material.NAME_TAG, false, false, false, false)).isTrue();
    }

    @Test
    void anAllayTakesAnyTokenAndOtherMobsWhatTheirMaterialSays() {
        assertThat(TokenUseListener.mobTakes(true, Material.AMETHYST_SHARD, false, false, false, false)).isTrue();
        assertThat(TokenUseListener.mobTakes(true, Material.PAPER, false, false, false, false)).isTrue();
        assertThat(TokenUseListener.mobTakes(false, Material.AMETHYST_SHARD, false, false, false, false)).isFalse();
        assertThat(TokenUseListener.mobTakes(false, Material.NAME_TAG, false, false, false, false)).isTrue();
    }
}
