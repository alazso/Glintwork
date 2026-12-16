package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;
import java.util.Map;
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
    void anUndoPutsEveryTakenAndReplacedStackBackAndTakesTheGiftsBack() {
        SlotGoods<String> goods = goods();

        assertThat(goods.undo()).isTrue();
        goods.commit();
        assertThat(goods.undo()).isTrue();

        assertThat(slots.slots).startsWith("dust*5", "sword*1", "dirt*64");
        assertThat(slots.cursor).isEqualTo("book*1");
        assertThat(goods.undo()).isTrue();
        assertThat(slots.slots).startsWith("dust*5", "sword*1", "dirt*64");
    }

    @Test
    void aTakenStackWhoseSlotChangedComesBackToAFreeSlotOrNotAtAll() {
        SlotGoods<String> goods = SlotGoods.of(slots).take(0, "dust*5", 2).build();
        goods.commit();
        slots.set(0, "gem*1");

        assertThat(goods.undo()).isFalse();
        assertThat(slots.slots).startsWith("gem*1", "sword*1", "dirt*64");

        slots.set(2, null);
        assertThat(goods.undo()).isTrue();
        assertThat(slots.slots).startsWith("gem*1", "sword*1", "dust*2");
    }

    @Test
    void anUndoTakesTheGiftsFromTheSlotsTheCommitPutThemIn() {
        MemorySlots full = new MemorySlots(3);
        full.set(0, "book*1");
        full.set(1, "sword*1");
        full.set(2, "gem*64");
        SlotGoods<String> goods = SlotGoods.of(full).take(0, "book*1", 1).take(1, "sword*1", 1).give("gem*40")
            .build();

        goods.commit();

        assertThat(full.slots).startsWith("gem*40", null, "gem*64");
        assertThat(goods.undo()).isTrue();
        assertThat(full.slots).startsWith("book*1", "sword*1", "gem*64");
    }

    @Test
    void anUndoTakesAGiftThatJoinedAStackOutOfThatStackOnly() {
        SlotGoods<String> goods = SlotGoods.of(slots).take(1, "sword*1", 1).give("dust*10").build();

        goods.commit();

        assertThat(slots.slots).startsWith("dust*15", null, "dirt*64");
        assertThat(goods.undo()).isTrue();
        assertThat(slots.slots).startsWith("dust*5", "sword*1", "dirt*64");
    }

    @Test
    void anUndoIsRefusedWhenTheSlotOfAGiftHoldsLessOrAnotherItem() {
        SlotGoods<String> goods = SlotGoods.of(slots).take(1, "sword*1", 1).give("dust*10").build();
        goods.commit();
        slots.set(0, "dust*8");

        assertThat(goods.undo()).isFalse();
        assertThat(slots.slots).startsWith("dust*8", null, "dirt*64");

        slots.set(0, "gem*15");
        assertThat(goods.undo()).isFalse();
        slots.set(0, "dust*15");
        assertThat(goods.undo()).isTrue();
        assertThat(slots.slots).startsWith("dust*5", "sword*1", "dirt*64");
    }

    @Test
    void anAddFillsAStackOfTheSameItemFirstThenTheLowestEmptySlotAndSaysWhatItPutWhere() {
        slots.set(1, null);

        assertThat(slots.add(List.of("dust*61"))).containsExactly(Map.entry(0, "dust*59"), Map.entry(1, "dust*2"));
        assertThat(slots.slots).startsWith("dust*64", "dust*2", "dirt*64");
    }

    @Test
    void anUndoIsRefusedWhenAGiftOrAReplacementIsGone() {
        SlotGoods<String> gift = SlotGoods.of(slots).take(2, "dirt*64", 64).give("gem*1").build();
        gift.commit();
        slots.set(2, null);

        assertThat(gift.undo()).isFalse();
        assertThat(slots.slots).startsWith("dust*5", "sword*1", null);

        slots.set(2, "dirt*64");
        SlotGoods<String> replaced = SlotGoods.of(slots).replace(1, "sword*1", "sharp sword*1").build();
        replaced.commit();
        slots.set(1, "shovel*1");
        assertThat(replaced.undo()).isFalse();
        assertThat(slots.slots).startsWith("dust*5", "shovel*1", "dirt*64");
    }

    @Test
    void anUndoThatThrowsWhileWritingIsRestored() {
        SlotGoods<String> goods = SlotGoods.of(slots).take(0, "dust*5", 2).build();
        goods.commit();
        slots.set(0, null);
        slots.set(2, null);
        slots.addFailure = new IllegalStateException("full");

        assertThat(goods.undo()).isFalse();
        assertThat(slots.slots).startsWith(null, "sword*1", null);
    }

    @Test
    void goodsNameEachSlotOnceAndDoSomething() {
        assertThatIllegalArgumentException().isThrownBy(() -> SlotGoods.of(slots).take(0, "dust*5", 1)
            .replace(0, "dust*5", "gem*1"));
        assertThatIllegalArgumentException().isThrownBy(() -> SlotGoods.of(slots).take(0, "dust*5", 0));
        assertThatIllegalArgumentException().isThrownBy(() -> SlotGoods.of(slots).build());
    }
}
