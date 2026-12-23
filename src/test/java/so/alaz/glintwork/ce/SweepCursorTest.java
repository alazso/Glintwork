package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.ce.SweepCursor.Area;
import so.alaz.glintwork.ce.SweepCursor.Slot;

class SweepCursorTest {

    private final SweepCursor cursor = new SweepCursor();

    private List<Slot> rest() {
        List<Slot> slots = new ArrayList<>();
        for (Slot slot = cursor.peek(); slot != null; slot = cursor.peek()) {
            slots.add(slot);
            cursor.advance();
        }
        return slots;
    }

    @Test
    void aNewCursorIsDone() {
        assertThat(cursor.done()).isTrue();
        assertThat(cursor.peek()).isNull();
        cursor.advance();
        assertThat(cursor.done()).isTrue();
    }

    @Test
    void containerSlotsComeBeforeTheOwnSlots() {
        cursor.own(2, 1);
        cursor.advance();
        cursor.container(2);

        assertThat(cursor.done()).isFalse();
        assertThat(rest()).containsExactly(new Slot(Area.CONTAINER, 0), new Slot(Area.CONTAINER, 1),
            new Slot(Area.INVENTORY, 1), new Slot(Area.ENDER_CHEST, 0));
        assertThat(cursor.done()).isTrue();
    }

    @Test
    void ownCoversInventoryThenEnderChest() {
        cursor.own(3, 2);

        assertThat(rest()).containsExactly(new Slot(Area.INVENTORY, 0), new Slot(Area.INVENTORY, 1),
            new Slot(Area.INVENTORY, 2), new Slot(Area.ENDER_CHEST, 0), new Slot(Area.ENDER_CHEST, 1));
        assertThat(cursor.done()).isTrue();
    }

    @Test
    void ownWhileAPassRunsRunsItOnceMore() {
        cursor.own(2, 1);
        cursor.advance();
        cursor.own(2, 1);
        cursor.own(2, 1);

        assertThat(rest()).containsExactly(new Slot(Area.INVENTORY, 1), new Slot(Area.ENDER_CHEST, 0),
            new Slot(Area.INVENTORY, 0), new Slot(Area.INVENTORY, 1), new Slot(Area.ENDER_CHEST, 0));
        assertThat(cursor.done()).isTrue();
    }

    @Test
    void ownOnAPassThatHasNotLeftItsFirstSlotAddsNoSecondPass() {
        cursor.own(2, 0);
        cursor.own(2, 0);

        assertThat(rest()).containsExactly(new Slot(Area.INVENTORY, 0), new Slot(Area.INVENTORY, 1));
    }

    @Test
    void droppingTheContainerKeepsTheOwnPass() {
        cursor.own(1, 1);
        cursor.container(5);
        cursor.advance();
        cursor.dropContainer();

        assertThat(rest()).containsExactly(new Slot(Area.INVENTORY, 0), new Slot(Area.ENDER_CHEST, 0));
    }

    @Test
    void aNewContainerReplacesTheOneThatRan() {
        cursor.container(5);
        cursor.advance();
        cursor.advance();
        cursor.container(2);

        assertThat(rest()).containsExactly(new Slot(Area.CONTAINER, 0), new Slot(Area.CONTAINER, 1));
        assertThat(cursor.done()).isTrue();
    }

    @Test
    void anOwnPassWithoutSlotsIsDone() {
        cursor.own(0, 0);

        assertThat(cursor.done()).isTrue();
        assertThat(cursor.peek()).isNull();
    }
}
