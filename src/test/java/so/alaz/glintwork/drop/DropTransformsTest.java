package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.taffy.platform.DiagnosticReport;

class DropTransformsTest {

    private final DropStats stats = new DropStats();
    private final DropTransforms transforms = new DropTransforms(stats);

    private static DropBox box() {
        return new DropBox("iron_ore", false, false, true, true);
    }

    private String line(String label) {
        return stats.lines(() -> 7).stream().filter(line -> line.label().equals(label))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    /** Transforms {@code drops} as {@code box} asks, then settles them for a player who is still there. */
    private DropTransforms.Result both(DropBox box, FakeDropList drops) {
        return transforms.settle(box, transforms.transform(box, drops), drops, true);
    }

    @Test
    void theDropsSmeltBeforeTheyArePickedUpWhateverOrderTheEffectsAsked() {
        DropBox box = box();
        box.pickup();
        box.smelt(0);
        FakeDropList drops = new FakeDropList(36).drop("raw_iron", 3);

        DropTransforms.Result result = both(box, drops);

        assertThat(result).isEqualTo(new DropTransforms.Result(3, 0, 3, 0));
        assertThat(drops.inInventory("iron_ingot")).isEqualTo(3);
        assertThat(drops.inInventory("raw_iron")).isZero();
        assertThat(drops.entries).isEmpty();
        assertThat(drops.calls).containsExactly("smelt 0", "give 0");
        assertThat(line("Smelted")).isEqualTo("3 items on 1 blocks, 0 bonus items");
        assertThat(line("Furnace recipes")).isEqualTo("7");
    }

    @Test
    void theBonusGrowsTheFirstDropThatSmelted() {
        DropBox box = box();
        box.smelt(3);
        FakeDropList drops = new FakeDropList(36).drop("coal", 1).drop("raw_iron", 2).drop("raw_gold", 1);

        assertThat(both(box, drops)).isEqualTo(new DropTransforms.Result(3, 3, 0, 0));
        assertThat(drops.types()).containsExactly("coal 1", "iron_ingot 5", "gold_ingot 1");
        assertThat(line("Smelted")).isEqualTo("3 items on 1 blocks, 3 bonus items");
    }

    @Test
    void aBonusWithNothingToSmeltAddsNothing() {
        DropBox box = box();
        box.smelt(3);
        FakeDropList drops = new FakeDropList(36).drop("coal", 1);

        assertThat(both(box, drops)).isEqualTo(DropTransforms.Result.NONE);
        assertThat(drops.types()).containsExactly("coal 1");
        assertThat(drops.calls).containsExactly("smelt 0");
        assertThat(line("Nothing to smelt")).isEqualTo("1 blocks");
    }

    @Test
    void itemsAppendedWhileSmeltingAreNotSmeltedAgainAndArePickedUp() {
        DropBox box = box();
        box.smelt(0);
        box.pickup();
        FakeDropList drops = new FakeDropList(36).drop("iron_clump", 40);

        assertThat(both(box, drops)).isEqualTo(new DropTransforms.Result(80, 0, 80, 0));
        assertThat(drops.calls).containsExactly("smelt 0", "give 0", "give 0");
        assertThat(drops.inInventory("iron_ingot")).isEqualTo(80);
    }

    @Test
    void aFullInventoryLeavesTheDropsAtTheBlock() {
        DropBox box = box();
        box.pickup();
        FakeDropList drops = new FakeDropList(1).holding(0, "stone", 64).drop("raw_iron", 2).drop("coal", 1);

        assertThat(both(box, drops)).isEqualTo(new DropTransforms.Result(0, 0, 0, 3));
        assertThat(drops.types()).containsExactly("raw_iron 2", "coal 1");
        assertThat(line("Picked up")).isEqualTo("0 items, 3 left at the block, 0 already on the ground");
    }

    @Test
    void aPartlyFullInventoryTakesWhatFitsAndTheRestStays() {
        DropBox box = box();
        box.smelt(0);
        box.pickup();
        FakeDropList drops = new FakeDropList(1).holding(0, "iron_ingot", 60).drop("raw_iron", 10);

        assertThat(both(box, drops)).isEqualTo(new DropTransforms.Result(10, 0, 4, 6));
        assertThat(drops.types()).containsExactly("iron_ingot 6");
        assertThat(drops.inInventory("iron_ingot")).isEqualTo(64);
    }

    @Test
    void anEntryAlreadyInTheWorldIsNeitherSmeltedNorPickedUp() {
        DropBox box = box();
        box.smelt(2);
        box.pickup();
        FakeDropList drops = new FakeDropList(36).onTheGround("raw_iron", 2).drop("raw_iron", 3);

        assertThat(both(box, drops)).isEqualTo(new DropTransforms.Result(3, 2, 5, 2));
        assertThat(drops.entries).containsExactly(new FakeDropList.Entry("raw_iron", 2, true));
        assertThat(drops.inInventory("iron_ingot")).isEqualTo(5);
        assertThat(drops.inInventory("raw_iron")).isZero();
        assertThat(line("Picked up")).isEqualTo("5 items, 2 left at the block, 2 already on the ground");
    }

    @Test
    void aBoxThatAsksNothingTouchesNothingAndCountsEachReasonOnce() {
        DropBox box = new DropBox("chest", true, true, false, false);
        box.left(DropBox.Left.HELD_ITEMS);
        box.left(DropBox.Left.HELD_ITEMS);
        box.left(DropBox.Left.SILK_TOUCH);
        FakeDropList drops = new FakeDropList(36).drop("chest", 1);

        assertThat(both(box, drops)).isEqualTo(DropTransforms.Result.NONE);
        assertThat(drops.calls).isEmpty();
        assertThat(line("Left as they were")).isEqualTo("1 blocks that held items, 1 with Silk Touch, 0 on another"
            + " thread, 0 after the player left or died");
    }

    @Test
    void transformCountsNothingAndNeverMovesDropsIntoTheInventory() {
        DropBox box = box();
        box.smelt(2);
        box.pickup();
        box.left(DropBox.Left.SILK_TOUCH);
        FakeDropList drops = new FakeDropList(36).drop("raw_iron", 3).drop("coal", 1);

        assertThat(transforms.transform(box, drops)).isEqualTo(new DropTransforms.Result(3, 2, 0, 0));

        assertThat(drops.types()).containsExactly("iron_ingot 5", "coal 1");
        assertThat(drops.calls).containsExactly("smelt 0", "smelt 1", "grow 0");
        assertThat(drops.inInventory("iron_ingot")).isZero();
        assertThat(line("Smelted")).isEqualTo("0 items on 0 blocks, 0 bonus items");
        assertThat(line("Nothing to smelt")).isEqualTo("0 blocks");
        assertThat(line("Picked up")).isEqualTo("0 items, 0 left at the block, 0 already on the ground");
        assertThat(line("Left as they were")).isEqualTo("0 blocks that held items, 0 with Silk Touch, 0 on another"
            + " thread, 0 after the player left or died");
    }

    @Test
    void aPlayerGoneAtSettleLeavesTheDropsAndCountsIt() {
        DropBox box = box();
        box.smelt(0);
        box.pickup();
        FakeDropList drops = new FakeDropList(36).drop("raw_iron", 3);
        DropTransforms.Result transformed = transforms.transform(box, drops);

        assertThat(transforms.settle(box, transformed, drops, false))
            .isEqualTo(new DropTransforms.Result(3, 0, 0, 0));

        assertThat(drops.types()).containsExactly("iron_ingot 3");
        assertThat(drops.calls).containsExactly("smelt 0");
        assertThat(drops.inInventory("iron_ingot")).isZero();
        assertThat(line("Smelted")).isEqualTo("3 items on 1 blocks, 0 bonus items");
        assertThat(line("Picked up")).isEqualTo("0 items, 0 left at the block, 0 already on the ground");
        assertThat(line("Left as they were")).isEqualTo("0 blocks that held items, 0 with Silk Touch, 0 on another"
            + " thread, 1 after the player left or died");
    }

    @Test
    void anEntryAddedAfterTheTransformsIsLeftAlone() {
        DropBox box = box();
        box.smelt(0);
        box.pickup();
        FakeDropList drops = new FakeDropList(36).drop("raw_iron", 2).drop("coal", 1);
        DropTransforms.Result transformed = transforms.transform(box, drops);
        drops.added("stick", 1).added("raw_gold", 4);

        assertThat(transforms.settle(box, transformed, drops, true))
            .isEqualTo(new DropTransforms.Result(2, 0, 3, 0));

        assertThat(drops.entries).containsExactly(new FakeDropList.Entry("stick", 1, false, false),
            new FakeDropList.Entry("raw_gold", 4, false, false));
        assertThat(drops.inInventory("iron_ingot")).isEqualTo(2);
        assertThat(drops.inInventory("coal")).isEqualTo(1);
        assertThat(drops.inInventory("stick")).isZero();
        assertThat(line("Picked up")).isEqualTo("3 items, 0 left at the block, 0 already on the ground");
    }

    @Test
    void settlingABoxThatAsksNothingCountsOnlyWhyItsDropsWereLeft() {
        DropBox box = box();
        box.left(DropBox.Left.OTHER_THREAD);
        FakeDropList drops = new FakeDropList(36).drop("raw_iron", 1);

        assertThat(transforms.transform(box, drops)).isEqualTo(DropTransforms.Result.NONE);
        assertThat(transforms.settle(box, DropTransforms.Result.NONE, drops, true))
            .isEqualTo(DropTransforms.Result.NONE);

        assertThat(drops.calls).isEmpty();
        assertThat(line("Left as they were")).isEqualTo("0 blocks that held items, 0 with Silk Touch, 1 on another"
            + " thread, 0 after the player left or died");
    }

    @Test
    void theExperienceLinesCountPointsAndRefusals() {
        stats.xp(3);
        stats.xp(5);
        stats.noXp(BreakXp.Refusal.CREATIVE);
        stats.noXp(BreakXp.Refusal.WRONG_TOOL);
        stats.noXp(BreakXp.Refusal.WRONG_TOOL);
        stats.noXp(BreakXp.Refusal.NOT_A_BREAK);

        assertThat(line("Experience")).isEqualTo("8 points on 2 blocks");
        assertThat(line("No XP added")).isEqualTo("1 in creative, 2 with the wrong tool, 0 with Silk Touch");
        assertThat(stats.lines(() -> 0)).extracting(DiagnosticReport.Line::label).containsExactlyElementsOf(List.of(
            "Furnace recipes", "Smelted", "Nothing to smelt", "Picked up", "Left as they were", "Experience",
            "No XP added"));
    }
}
