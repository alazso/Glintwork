package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DropBoxTest {

    @Test
    void aNewBoxRequestsNothingAndKeepsItsFacts() {
        DropBox box = new DropBox("iron_ore", true, false, true, true);

        assertThat(box.requested()).isFalse();
        assertThat(box.smelts()).isFalse();
        assertThat(box.picksUp()).isFalse();
        assertThat(box.bonus()).isZero();
        assertThat(box.left()).isEmpty();
        assertThat(box.broken()).isEqualTo("iron_ore");
        assertThat(box.heldItems()).isTrue();
        assertThat(box.silkTouch()).isFalse();
        assertThat(box.owned()).isTrue();
        assertThat(box.present()).isTrue();
        assertThat(new DropBox("stone", false, false, true, false).present()).isFalse();
    }

    @Test
    void smeltingRequestsAddTheirBonusesAndPickupIsItsOwnRequest() {
        DropBox box = new DropBox("iron_ore", false, true, false, false);

        box.smelt(2);
        box.smelt(3);
        box.smelt(-4);
        assertThat(box.smelts()).isTrue();
        assertThat(box.bonus()).isEqualTo(5);
        assertThat(box.picksUp()).isFalse();
        assertThat(box.requested()).isTrue();

        box.pickup();
        assertThat(box.picksUp()).isTrue();
        box.smelt(Integer.MAX_VALUE);
        assertThat(box.bonus()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void eachReasonIsKeptOnce() {
        DropBox box = new DropBox("chest", true, false, true, true);

        box.left(DropBox.Left.HELD_ITEMS);
        box.left(DropBox.Left.HELD_ITEMS);
        box.left(DropBox.Left.OTHER_THREAD);

        assertThat(box.left()).containsExactly(DropBox.Left.HELD_ITEMS, DropBox.Left.OTHER_THREAD);
        assertThat(box.requested()).isFalse();
    }
}
