package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.Refusal.Reason;

class SlotGoodsTest {

    private final MemorySlots slots = new MemorySlots(3);

    @BeforeEach
    void setUp() {
        slots.set(0, "dust*5");
        slots.set(1, "sword*1");
        slots.set(2, "dirt*64");
        slots.set(Slots.CURSOR, "book*1");
    }

    private SlotGoods<String> goods() {
        return SlotGoods.of(slots).take(0, "dust*5", 2).take(Slots.CURSOR, "book*1", 1)
            .replace(1, "sword*1", "sharp sword*1").give("dust*1").build();
    }

    @Test
    void theGoodsChangeHandsWhileEverySlotIsAsItWasBuilt() {
        SlotGoods<String> goods = goods();

        assertThat(goods.check()).isEmpty();
        goods.commit();

        assertThat(slots.slots).startsWith("dust*4", "sharp sword*1", "dirt*64");
        assertThat(slots.cursor).isNull();
        assertThat(goods.rollback()).isTrue();
        assertThat(slots.slots).startsWith("dust*4", "sharp sword*1", "dirt*64");
        assertThat(goods.describe())
            .isEqualTo("take 2 of dust*5@0; take 1 of book*1@-1; replace sword*1@1 with sharp sword*1; give dust*1");
    }

    @Test
    void aChangedSlotOrASmallerStackIsRefused() {
        SlotGoods<String> goods = goods();

        slots.set(0, "dust*4");
        assertThat(goods.check()).map(Refusal::reason).contains(Reason.SLOTS);
        slots.set(0, "dust*5");
        slots.set(1, "shovel*1");
        assertThat(goods.check()).map(Refusal::reason).contains(Reason.SLOTS);
        slots.set(1, "sword*1");
        slots.set(Slots.CURSOR, null);
        assertThat(goods.check()).map(Refusal::reason).contains(Reason.SLOTS);
        assertThat(SlotGoods.of(slots).take(0, "dust*5", 6).build().check()).map(Refusal::reason)
            .contains(Reason.SLOTS);
    }

    @Test
    void whatIsGivenHasToFitOnceTheRemovalsAreMade() {
        assertThat(SlotGoods.of(slots).give("gem*1").build().check()).map(Refusal::reason)
            .contains(Reason.CAPACITY);
        assertThat(SlotGoods.of(slots).take(0, "dust*5", 4).give("gem*1").build().check()).map(Refusal::reason)
            .contains(Reason.CAPACITY);
        assertThat(SlotGoods.of(slots).take(0, "dust*5", 5).give("gem*1").build().check()).isEmpty();
        assertThat(SlotGoods.of(slots).replace(2, "dirt*64", "dirt*63").give("dirt*1").build().check()).isEmpty();
    }

    @Test
    void aPlayerWhoLeftIsRefused() {
        slots.connected = false;

        assertThat(goods().check()).map(Refusal::reason).contains(Reason.OFFLINE);
    }

    @Test
    void aCommitThatThrowsIsUndoneSlotBySlot() {
        SlotGoods<String> goods = goods();
        slots.addFailure = new IllegalStateException("full");

        assertThatIllegalStateException().isThrownBy(goods::commit);
        assertThat(slots.slots).startsWith("dust*3", "sharp sword*1");
        assertThat(goods.rollback()).isTrue();

        assertThat(slots.slots).startsWith("dust*5", "sword*1", "dirt*64");
        assertThat(slots.cursor).isEqualTo("book*1");
    }

    @Test
    void anUndoThatThrowsIsAnsweredAsFailed() {
        SlotGoods<String> goods = goods();
        slots.addFailure = new IllegalStateException("full");
        slots.restoreFailure = new IllegalStateException("gone");

        assertThatIllegalStateException().isThrownBy(goods::commit);

        assertThat(goods.rollback()).isFalse();
    }

    @Test
    void goodsThatDoNotFitAreNotAddedInPart() {
        SlotGoods<String> goods = SlotGoods.of(slots).give("dust*59").give("gem*1").build();

        assertThatIllegalStateException().isThrownBy(goods::commit);
        assertThat(goods.rollback()).isTrue();
        assertThat(slots.slots).startsWith("dust*5", "sword*1", "dirt*64");
    }

    @Test
    void goodsNameEachSlotOnceAndDoSomething() {
        assertThatIllegalArgumentException().isThrownBy(() -> SlotGoods.of(slots).take(0, "dust*5", 1)
            .replace(0, "dust*5", "gem*1"));
        assertThatIllegalArgumentException().isThrownBy(() -> SlotGoods.of(slots).take(0, "dust*5", 0));
        assertThatIllegalArgumentException().isThrownBy(() -> SlotGoods.of(slots).build());
    }
}
