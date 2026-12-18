package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.random.RandomGenerator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.platform.DiagnosticReport;

class DropEffectsTest {

    private final EngineTypes types = EngineTypes.empty();
    private final DropStats stats = new DropStats();
    private final PendingXp pending = new PendingXp(stats);
    private final FakeBreakXp xp = new FakeBreakXp();
    private final Player player = Fakes.player("miner");
    private boolean highest;

    DropEffectsTest() {
        DropEffects.register(types, new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return highest ? bound - 1 : 0;
            }
        }, stats, pending, xp);
    }

    private Effect effect(String id) {
        return types.effects().find(id).orElseThrow();
    }

    private Options options(String id, String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigReader reader = new ConfigReader(yaml, "test.yml", line -> { });
        Options options = effect(id).options().read(reader, "");
        assertThat(reader.problems()).isEmpty();
        return options;
    }

    private Activation activation(String trigger, LivingEntity actor, int level, Slot slot) {
        return TestActivations.open(new Activation(trigger, actor, "test", level, slot), new Budget(8, 8));
    }

    private Activation dropped(int level, Slot slot, DropBox box) {
        return activation(BuiltInTriggers.BLOCK_DROP, player, level, slot).set(Keys.DROP_BOX, box);
    }

    private List<String> apply(String id, String options, Activation activation) throws Exception {
        effect(id).apply(activation, options(id, options));
        return TestActivations.notes(activation);
    }

    private static DropBox box() {
        return new DropBox("iron_ore", false, false, true, true);
    }

    private String line(String label) {
        return stats.lines(() -> 0).stream().filter(line -> line.label().equals(label))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    @Test
    void theEffectsActUnderTheirTriggerAndOnGeneratedEvents() {
        assertThat(effect(DropEffects.SMELT).triggers()).containsExactly(BuiltInTriggers.BLOCK_DROP);
        assertThat(effect(DropEffects.PICKUP).triggers()).containsExactly(BuiltInTriggers.BLOCK_DROP);
        assertThat(effect(DropEffects.XP).triggers()).containsExactly(BuiltInTriggers.BLOCK_BREAK);
        for (String id : List.of(DropEffects.SMELT, DropEffects.PICKUP, DropEffects.XP)) {
            assertThat(effect(id).onGenerated()).isTrue();
            assertThat(effect(id).description()).isNotBlank();
        }
        assertThat(effect(DropEffects.SMELT).options().names()).containsExactly("bonus");
        assertThat(effect(DropEffects.PICKUP).options().names()).isEmpty();
        assertThat(effect(DropEffects.XP).options().names()).containsExactly("amount");
    }

    @Test
    void experienceChangesTheBreakSoItRunsWhenBlockBreakFires() {
        assertThat(effect(DropEffects.XP).stage()).isEqualTo(Effect.Stage.EVENT);
    }

    @Test
    void smeltingAndPickupFillTheBoxOfTheDropSoTheyRunWhenBlockDropFires() {
        assertThat(effect(DropEffects.SMELT).stage()).isEqualTo(Effect.Stage.EVENT);
        assertThat(effect(DropEffects.PICKUP).stage()).isEqualTo(Effect.Stage.EVENT);
        assertThat(effect(DropEffects.PICKUP).description()).contains("once no plugin cancelled the drop");
    }

    @Test
    void smeltingRollsTheBonusFromZeroToItsLevel() throws Exception {
        DropBox low = box();
        assertThat(apply(DropEffects.SMELT, "bonus: {base: 1, per-level: 1}", dropped(5, Slot.MAIN_HAND, low)))
            .containsExactly("Rolled 0 of up to 5 bonus items, added only when a drop smelts.");
        assertThat(low.smelts()).isTrue();
        assertThat(low.bonus()).isZero();

        highest = true;
        DropBox high = box();
        assertThat(apply(DropEffects.SMELT, "bonus: {base: 1, per-level: 1}", dropped(1, Slot.MAIN_HAND, high)))
            .containsExactly("Rolled 1 of up to 1 bonus items, added only when a drop smelts.");
        assertThat(high.bonus()).isEqualTo(1);

        DropBox plain = box();
        assertThat(apply(DropEffects.SMELT, "{}", dropped(1, Slot.MAIN_HAND, plain))).isEmpty();
        assertThat(plain.smelts()).isTrue();
        assertThat(plain.bonus()).isZero();
    }

    @Test
    void smeltingLeavesABlockThatHeldItemsAndSilkTouchAndWorksOnlyFromTheMainHand() throws Exception {
        DropBox held = new DropBox("chest", true, false, true, true);
        assertThat(apply(DropEffects.SMELT, "{}", dropped(1, Slot.MAIN_HAND, held)))
            .containsExactly("The block held items, so its drops are left as they are.");
        assertThat(held.requested()).isFalse();
        assertThat(held.left()).containsExactly(DropBox.Left.HELD_ITEMS);

        DropBox silk = new DropBox("iron_ore", false, true, true, true);
        assertThat(apply(DropEffects.SMELT, "{}", dropped(1, Slot.MAIN_HAND, silk)))
            .containsExactly("The tool has Silk Touch, so the drops are not smelted.");
        assertThat(silk.requested()).isFalse();
        assertThat(silk.left()).containsExactly(DropBox.Left.SILK_TOUCH);

        DropBox offHand = box();
        assertThat(apply(DropEffects.SMELT, "{}", dropped(1, Slot.OFF_HAND, offHand)))
            .containsExactly("smelt_drops works only with the tool in the main hand.");
        assertThat(offHand.requested()).isFalse();

        assertThat(apply(DropEffects.SMELT, "{}", activation(BuiltInTriggers.BLOCK_DROP, player, 1,
            Slot.MAIN_HAND))).containsExactly("There are no block drops to smelt.");
    }

    @Test
    void pickupWorksFromAnySlotButLeavesHeldItemsAnotherThreadAndAGonePlayer() throws Exception {
        DropBox offHand = box();
        assertThat(apply(DropEffects.PICKUP, "{}", dropped(1, Slot.OFF_HAND, offHand))).isEmpty();
        assertThat(offHand.picksUp()).isTrue();
        assertThat(offHand.smelts()).isFalse();

        DropBox held = new DropBox("chest", true, false, true, true);
        assertThat(apply(DropEffects.PICKUP, "{}", dropped(1, Slot.MAIN_HAND, held)))
            .containsExactly("The block held items, so its drops are left as they are.");
        assertThat(held.picksUp()).isFalse();

        DropBox elsewhere = new DropBox("stone", false, false, false, false);
        assertThat(apply(DropEffects.PICKUP, "{}", dropped(1, Slot.MAIN_HAND, elsewhere)))
            .containsExactly("The player is handled by another region thread, so the drops stay at the block.");
        assertThat(elsewhere.picksUp()).isFalse();
        assertThat(elsewhere.left()).containsExactly(DropBox.Left.OTHER_THREAD);

        DropBox gone = new DropBox("stone", false, false, true, false);
        assertThat(apply(DropEffects.PICKUP, "{}", dropped(1, Slot.MAIN_HAND, gone)))
            .containsExactly("The player left or died during the break, so the drops stay at the block.");
        assertThat(gone.picksUp()).isFalse();
        assertThat(gone.left()).containsExactly(DropBox.Left.PLAYER_GONE);

        assertThat(apply(DropEffects.PICKUP, "{}", activation(BuiltInTriggers.BLOCK_DROP, player, 1,
            Slot.MAIN_HAND))).containsExactly("There are no block drops to pick up.");
    }

    private Activation broken(int level, Slot slot, Event event) {
        return activation(BuiltInTriggers.BLOCK_BREAK, player, level, slot).set(Keys.EVENT, event);
    }

    @Test
    void experienceAddsItsAmountToWhatTheBlockDrops() throws Exception {
        String amount = "amount: {base: 3, per-level: 1}";
        BlockBreakEvent first = Mockito.mock(BlockBreakEvent.class);
        BlockBreakEvent second = Mockito.mock(BlockBreakEvent.class);
        BlockBreakEvent third = Mockito.mock(BlockBreakEvent.class);
        xp.base = 4;

        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, first)))
            .containsExactly("Added 3 XP to the 4 the block drops.");
        assertThat(apply(DropEffects.XP, amount, broken(3, Slot.MAIN_HAND, second)))
            .containsExactly("Added 5 XP to the 4 the block drops.");
        xp.base = 0;
        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, third)))
            .containsExactly("Added 3 XP to the 0 the block drops.");

        assertThat(xp.amounts).containsExactly(3, 5, 3);
        assertThat(xp.events).containsExactly(first, second, third);
        for (BlockBreakEvent event : List.of(first, second, third)) {
            pending.settle(event, false);
        }
        assertThat(line("Experience")).isEqualTo("11 points on 3 blocks");
    }

    @Test
    void experienceIsCountedOnlyOnceTheBreakStands() throws Exception {
        String amount = "amount: 3";
        BlockBreakEvent cancelled = Mockito.mock(BlockBreakEvent.class);
        BlockBreakEvent stands = Mockito.mock(BlockBreakEvent.class);

        apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, cancelled));
        apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, stands));
        apply(DropEffects.XP, "amount: 4", broken(1, Slot.MAIN_HAND, stands));
        assertThat(xp.amounts).containsExactly(3, 3, 4);
        assertThat(line("Experience")).isEqualTo("0 points on 0 blocks");

        pending.settle(cancelled, true);
        assertThat(line("Experience")).isEqualTo("0 points on 0 blocks");
        pending.settle(stands, false);
        assertThat(line("Experience")).isEqualTo("7 points on 1 blocks");
        assertThat(pending.size()).isZero();
    }

    @Test
    void experienceNamesWhyItAddsNothing() throws Exception {
        String amount = "amount: 3";
        BlockBreakEvent event = Mockito.mock(BlockBreakEvent.class);
        xp.refusal = BreakXp.Refusal.CREATIVE;
        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, event)))
            .containsExactly("Blocks broken in creative mode drop no XP, so none is added.");
        xp.refusal = BreakXp.Refusal.WRONG_TOOL;
        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, event)))
            .containsExactly("The tool cannot harvest this block, so no XP is added.");
        xp.refusal = BreakXp.Refusal.SILK_TOUCH;
        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, event)))
            .containsExactly("The tool has Silk Touch, so no XP is added.");
        xp.refusal = BreakXp.Refusal.NOT_A_BREAK;
        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.MAIN_HAND, event)))
            .containsExactly("The trigger carries no block XP.");
        xp.refusal = null;
        assertThat(apply(DropEffects.XP, amount, activation(BuiltInTriggers.BLOCK_BREAK, player, 1,
            Slot.MAIN_HAND))).containsExactly("The trigger carries no block XP.");
        assertThat(apply(DropEffects.XP, amount, broken(1, Slot.OFF_HAND, event)))
            .containsExactly("block_xp works only with the tool in the main hand.");
        assertThat(apply(DropEffects.XP, amount, activation(BuiltInTriggers.BLOCK_BREAK, Fakes.living("mob"), 1,
            Slot.MAIN_HAND).set(Keys.EVENT, event))).containsExactly("block_xp works only with the tool in the main"
            + " hand.");

        assertThat(xp.amounts).isEmpty();
        assertThat(pending.size()).isZero();
        assertThat(line("No XP added")).isEqualTo("1 in creative, 1 with the wrong tool, 1 with Silk Touch");
    }
}
