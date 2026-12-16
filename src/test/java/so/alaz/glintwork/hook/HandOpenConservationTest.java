package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.enchanter.ShopFixtures;

/**
 * A lost book and a mystery dust opened, and a bottle of experience of Glintwork and of CrazyEnchantments drunk, by
 * a right click with the main hand or the off hand, from a stack of one, a larger stack and a larger stack in a
 * full inventory, with the steps of the exchange run as the plugin runs them: an opening has no price, and the
 * points of a bottle are paid on the thread of the player, so it runs there inside the click, and only the notice
 * waits for a later tick. Each is interrupted before and after the notice, and ends with either the item opened, one
 * item of the stack turned into what it holds or into the points of the bottle, or nothing changed. The board counts
 * the experience of the player in points, so a bottle drunk is one bottle less and exactly its points more.
 */
@ExtendWith(InlineMocks.class)
class HandOpenConservationTest {

    private static final int MAIN = 0;
    private static final int ELSEWHERE = 20;
    private static final String POINTS = Board.key(Currencies.XP_POINTS, Board.Area.STEVE);

    /** The item opened. */
    enum Opened {
        /** A lost book of the category {@code rare}. */
        LOST_BOOK("lost_rare", 0),
        /** A mystery dust of 50 percent. */
        MYSTERY_DUST("dust_mystery_50", 0),
        /** A bottle of Glintwork that holds 100 experience points. */
        BOTTLE("bottle_100", 100),
        /** A tinkerer bottle of CrazyEnchantments that holds 100 experience points. */
        CE_BOTTLE("ce_bottle_100", 100);

        private final String name;
        private final int points;

        Opened(String name, int points) {
            this.name = name;
            this.points = points;
        }

        /** Whether the item is drunk for its points, so that it makes no item and needs no room. */
        boolean drunk() {
            return points > 0;
        }
    }

    /** The stack held and the room around it. */
    enum Stack {
        /** A stack of one. */
        ONE(1, false),
        /** A stack of three, with room for what it opens to. */
        MANY(3, false),
        /** A stack of three, with every other storage slot full. */
        MANY_FULL(3, true);

        private final int amount;
        private final boolean full;

        Stack(int amount, boolean full) {
            this.amount = amount;
            this.full = full;
        }
    }

    /** What happens between two steps of the exchange. */
    enum Interruption {
        /** Nothing: the exchange runs to its end. */
        NONE(rig -> { }),
        /** Steve quits: his screen closes, his tasks are refused and the guard forgets him, as on quit. */
        QUIT(rig -> {
            rig.board.quit(Board.Area.STEVE);
            rig.threads.leave(Board.STEVE);
            rig.guard.forget(Board.STEVE);
        }),
        /** The plugin is disabled: every waiting and later task is refused. */
        STOP(rig -> rig.threads.stop()),
        /** The stack moves to another slot of the storage. */
        MOVED(rig -> {
            MemorySlots slots = rig.board.steve;
            for (int slot : new int[] {MAIN, Board.OFF_HAND}) {
                String item = slots.get(slot);
                if (item != null && !item.startsWith("dirt")) {
                    slots.set(slot, slots.get(ELSEWHERE));
                    slots.set(ELSEWHERE, item);
                }
            }
        }),
        /** The main hand and the off hand swap their stacks. */
        HANDS_SWAPPED(rig -> {
            String main = rig.board.steve.get(MAIN);
            rig.board.steve.set(MAIN, rig.board.steve.get(Board.OFF_HAND));
            rig.board.steve.set(Board.OFF_HAND, main);
        }),
        /** Steve puts one more item from his cursor on the stack. */
        STACK_GROWS(rig -> rig.board.steve.set(Slots.CURSOR, rig.board.steve.get(ELSEWHERE + 1)), rig -> {
            String cursor = rig.board.steve.get(Slots.CURSOR);
            for (int slot : new int[] {MAIN, Board.OFF_HAND}) {
                String item = rig.board.steve.get(slot);
                if (item != null && cursor != null && Board.similar(item, cursor)) {
                    rig.board.steve.set(slot, Board.more(item, 1));
                    rig.board.steve.set(Slots.CURSOR, null);
                }
            }
        }),
        /** The configuration is reloaded: no category and no enchantment left, and no dust a mystery opens to. */
        RELOAD(rig -> {
            rig.categories = ShopFixtures.categories("categories:\n" + ShopFixtures.entry("common", 20, "xp_levels",
                "{min: 40, max: 90}", "{min: 0, max: 10}", "{min: 1, max: 1}"));
            rig.enchantments = ShopFixtures.registry();
            rig.dustSettings = new DustSettings(0, 0, 1, 1);
        }),
        /** The server goes on standby. */
        STANDBY(rig -> rig.standby = true),
        /** Steve right-clicks again in the same tick. */
        CLICK_AGAIN(rig -> { });

        private final Consumer<Rig> setUp;
        private final Consumer<Rig> act;

        Interruption(Consumer<Rig> act) {
            this(rig -> { }, act);
        }

        Interruption(Consumer<Rig> setUp, Consumer<Rig> act) {
            this.setUp = setUp;
            this.act = act;
        }
    }

    static Stream<Arguments> openings() {
        List<Arguments> all = new ArrayList<>();
        for (Opened opened : Opened.values()) {
            for (EquipmentSlot hand : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
                for (Stack stack : Stack.values()) {
                    for (Interruption interruption : Interruption.values()) {
                        int steps = steps(opened, hand, stack);
                        for (int step = 0; step <= (interruption == Interruption.NONE ? 0 : steps); step++) {
                            all.add(Arguments.of(opened, hand, stack, interruption, step));
                        }
                    }
                }
            }
        }
        return all.stream();
    }

    @ParameterizedTest(name = "{0} {1} {2} {3} after step {4}")
    @MethodSource("openings")
    void everyOpeningEndsWithAllOrNothing(Opened opened, EquipmentSlot hand, Stack stack,
                                          Interruption interruption, int step) {
        Rig rig = start(opened, hand, stack);
        interruption.setUp.accept(rig);
        Ledger.Snapshot before = rig.board.snapshot();
        String into = into(opened, hand, stack);

        PlayerInteractEvent event = interact(rig, hand);
        for (int ran = 0; ran < step; ran++) {
            rig.threads.step();
        }
        interruption.act.accept(rig);
        if (interruption == Interruption.CLICK_AGAIN) {
            interact(rig, hand);
        }
        rig.threads.drain();

        assertThat(event.useItemInHand()).isEqualTo(org.bukkit.event.Event.Result.DENY);
        Ledger.Snapshot after = rig.board.snapshot();
        long done = rig.told.stream().filter(Rig.Told::done).count();
        if (interruption == Interruption.CLICK_AGAIN && done == 2) {
            Ledger.assertConserved(before, after, outcome(opened, into, 2));
            return;
        }
        boolean applied = Ledger.assertAllOrNothing(before, after, outcome(opened, into, 1));
        boolean room = !stack.full || opened.drunk();
        if (interruption == Interruption.NONE) {
            assertThat(applied).as("an opening nothing interrupts goes through when it has room").isEqualTo(room);
            if (!room) {
                Ledger.assertUnchanged(before, after);
            }
        }
        assertThat(done).isLessThanOrEqualTo(1);
        if (interruption != Interruption.QUIT && interruption != Interruption.STOP) {
            assertThat(done == 1).as("the notice says what happened").isEqualTo(applied);
        }
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.reviews.open()).isEmpty();
    }

    /**
     * What {@code times} items of the stack open to: each item opened makes one {@code into}, and each bottle drunk
     * pays its points.
     */
    private static Ledger.Outcome outcome(Opened opened, String into, int times) {
        Ledger.Outcome outcome = Ledger.Outcome.none().takes(opened.name + "*" + times);
        return opened.drunk() ? outcome.earns(POINTS, String.valueOf(opened.points * times))
            : outcome.gives(Ledger.name(into) + "*" + times);
    }

    /**
     * What one item of the stack opens to, from a run nothing interrupts, or nothing for a bottle, which a run checks
     * makes no item.
     */
    private static String into(Opened opened, EquipmentSlot hand, Stack stack) {
        Rig rig = start(opened, hand, Stack.MANY);
        Map<String, Integer> before = rig.board.snapshot().totals();
        interact(rig, hand);
        rig.threads.drain();
        Map<String, Integer> after = rig.board.snapshot().totals();
        List<String> made = after.keySet().stream().filter(name -> !before.containsKey(name)).toList();
        if (opened.drunk()) {
            assertThat(made).as("a bottle drunk makes no item").isEmpty();
            return "";
        }
        assertThat(made).as("an opening makes one new item").hasSize(1);
        assertThat(after.get(made.getFirst())).isEqualTo(1);
        return made.getFirst() + "*1";
    }

    private static int steps(Opened opened, EquipmentSlot hand, Stack stack) {
        Rig rig = start(opened, hand, stack);
        interact(rig, hand);
        int steps = 0;
        while (rig.threads.step()) {
            steps++;
        }
        return steps;
    }

    private static PlayerInteractEvent interact(Rig rig, EquipmentSlot hand) {
        int slot = hand == EquipmentSlot.HAND ? MAIN : Board.OFF_HAND;
        PlayerInteractEvent event = new PlayerInteractEvent(rig.bukkit.player(Board.Area.STEVE),
            Action.RIGHT_CLICK_AIR, Stacks.held(rig.board.steve.get(slot)), null, BlockFace.SELF, hand);
        return rig.events.post(event);
    }

    private static Rig start(Opened opened, EquipmentSlot hand, Stack stack) {
        Rig rig = new Rig();
        rig.threads.paper();
        rig.bukkit.mode(Board.Area.STEVE, org.bukkit.GameMode.SURVIVAL);
        rig.board.experience = Currencies.XP_POINTS;
        rig.board.bars.bars.put(Board.STEVE, new XpBars.Bar(30, 0.5F));
        if (stack.full) {
            for (int slot = 0; slot < Board.STORAGE; slot++) {
                rig.board.steve.set(slot, "dirt*" + Board.MAX);
            }
        }
        rig.board.steve.set(hand == EquipmentSlot.HAND ? MAIN : Board.OFF_HAND, opened.name + "*" + stack.amount);
        rig.board.steve.set(ELSEWHERE + 1, opened.name + "*1");
        return rig;
    }
}
