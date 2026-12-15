package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.bukkit.event.block.Action;
import org.junit.jupiter.api.Test;

class LostBookClickTest {

    @Test
    void aRightClickInTheAirOpens() {
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_AIR, false, true, false, false)).isTrue();
    }

    @Test
    void aClickOnAChestOpensTheChestAndNotTheLostBook() {
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_BLOCK, false, false, false, true)).isFalse();
    }

    @Test
    void aSneakingClickOnAChestOpensTheLostBook() {
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_BLOCK, false, false, true, true)).isTrue();
    }

    @Test
    void aClickOnAChestWhoseUseIsDeniedOpensTheLostBook() {
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_BLOCK, false, true, false, true)).isTrue();
    }

    @Test
    void aClickOnABlockThatAnswersNoClickOpens() {
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_BLOCK, false, false, false, false)).isTrue();
    }

    @Test
    void aClickWhoseItemUseIsDeniedOpensNothing() {
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_AIR, true, true, false, false)).isFalse();
        assertThat(LostBookClick.opens(Action.RIGHT_CLICK_BLOCK, true, false, true, false)).isFalse();
    }

    @Test
    void aLeftClickAndAPressurePlateOpenNothing() {
        assertThat(LostBookClick.opens(Action.LEFT_CLICK_AIR, false, true, false, false)).isFalse();
        assertThat(LostBookClick.opens(Action.LEFT_CLICK_BLOCK, false, false, false, false)).isFalse();
        assertThat(LostBookClick.opens(Action.PHYSICAL, false, false, false, false)).isFalse();
    }
}
