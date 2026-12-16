package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.enchanter.ShopFixtures;

/**
 * Each token of {@link TokenCase#all} that runs as an exchange, with its steps run as the plugin runs them: an
 * exchange of a token has no price, so its checks and its commit run on the thread of the player inside the click,
 * and only the notice waits for a later tick. Each is interrupted before and after the notice: the player closes
 * the screen, quits, the plugin is disabled, a second viewer takes the item, the configuration is reloaded, the
 * server goes on standby, or the player clicks again in the same tick. Every interruption ends with either all of
 * the click or none of it, and the guard of the exchange in flight released.
 */
@ExtendWith(InlineMocks.class)
class TokenMidActionTest {

    private static final int TARGET = 11;

    /** What happens between two steps of the exchange. */
    enum Interruption {
        /** Steve closes his inventory screen, which puts the stack on his cursor in his storage. */
        CLOSE(rig -> {
            rig.bukkit.close(Board.Area.STEVE, InventoryCloseEvent.Reason.PLAYER);
            rig.board.close(Board.Area.STEVE);
        }),
        /** Steve quits: his screen closes, his tasks are refused and the guard forgets him, as on quit. */
        QUIT(rig -> {
            rig.board.quit(Board.Area.STEVE);
            rig.threads.leave(Board.STEVE);
            rig.guard.forget(Board.STEVE);
        }),
        /** The plugin is disabled: every waiting and later task is refused. */
        STOP(rig -> rig.threads.stop()),
        /** Alex, looking at Steve's inventory, picks up the item the token is used on. */
        SECOND_VIEWER_TAKES(rig -> {
            rig.bukkit.open(Board.View.steveForAlex());
            rig.act(Board.Area.ALEX, Press.LEFT, TARGET);
        }),
        /** Alex, looking at Steve's inventory, swaps the item for a stack of dirt. */
        SECOND_VIEWER_SWAPS(rig -> rig.board.alex.set(Slots.CURSOR, "dirt*1"), rig -> {
            rig.bukkit.open(Board.View.steveForAlex());
            rig.act(Board.Area.ALEX, Press.LEFT, TARGET);
        }),
        /** Steve takes the item off the slot with a number key, while the notice waits. */
        NUMBER_KEY(rig -> rig.act(Board.Area.STEVE,
            new Press("number-key-1", Press.Kind.SLOT, ClickType.NUMBER_KEY, 0, false), TARGET)),
        /** The configuration is reloaded: other black scroll odds, the enchantment turned off, dearer books. */
        RELOAD(rig -> {
            rig.scrollSettings = new ScrollSettings(new IntRange(0, 0), new IntRange(100, 100));
            rig.enchantments = ShopFixtures.registry(ShopFixtures.enchantment("viper", false, 3, "rare"));
            rig.categories = Rig.categories(1000);
        }),
        /** The server goes on standby. */
        STANDBY(rig -> rig.standby = true),
        /** Steve clicks the same token on the same item again, in the same tick. */
        CLICK_AGAIN(rig -> rig.act(Board.Area.STEVE, Press.LEFT, TARGET));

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

    static Stream<Arguments> interruptions() {
        List<Arguments> all = new ArrayList<>();
        for (TokenCase token : exchanges()) {
            for (Interruption interruption : Interruption.values()) {
                for (int step = 0; step <= steps(token); step++) {
                    all.add(Arguments.of(token, interruption, step));
                }
            }
        }
        return all.stream();
    }

    @ParameterizedTest(name = "{0} {1} after step {2}")
    @MethodSource("interruptions")
    void everyInterruptionEndsWithAllOrNothing(TokenCase token, Interruption interruption, int step) {
        Rig rig = start(token);
        interruption.setUp.accept(rig);
        Ledger.Snapshot before = rig.board.snapshot();
        assertThat(rig.act(Board.Area.STEVE, Press.LEFT, TARGET)).isTrue();
        for (int ran = 0; ran < step; ran++) {
            rig.threads.step();
        }

        interruption.act.accept(rig);
        rig.threads.drain();

        long done = rig.told.stream().filter(notice -> notice.player().equals(Board.STEVE) && notice.done()).count();
        if (interruption == Interruption.CLICK_AGAIN && done == 2) {
            Ledger.assertConserved(twice(token), rig.board.snapshot(), Ledger.Outcome.none());
        } else {
            boolean applied = Ledger.assertAllOrNothing(before, rig.board.snapshot(), token.applied());
            if (interruption != Interruption.QUIT && interruption != Interruption.STOP) {
                assertThat(done == 1).as("the notice says what happened").isEqualTo(applied);
            }
        }
        assertThat(done).isLessThanOrEqualTo(interruption == Interruption.CLICK_AGAIN ? 2 : 1);
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.reviews.open()).isEmpty();
    }

    @Test
    void everyTokenExchangeEndsInsideItsClickAndOnlyTheNoticeWaits() {
        for (TokenCase token : exchanges()) {
            Rig rig = start(token);
            Ledger.Snapshot before = rig.board.snapshot();

            rig.act(Board.Area.STEVE, Press.LEFT, TARGET);

            Ledger.assertConserved(before, rig.board.snapshot(), token.applied());
            assertThat(rig.threads.waiting()).as(token.name()).isEqualTo(1);
            assertThat(rig.told).as(token.name()).isEmpty();
        }
    }

    @Test
    void aCommitTheInventoryRefusesIsUndoneOverTheInventoryOfThePlayer() {
        for (TokenCase token : exchanges()) {
            Rig rig = start(token);
            rig.bukkit.addFailure = new IllegalStateException("the inventory refuses");
            Ledger.Snapshot before = rig.board.snapshot();

            assertThat(rig.act(Board.Area.STEVE, Press.LEFT, TARGET)).isTrue();
            rig.threads.drain();

            Ledger.assertUnchanged(before, rig.board.snapshot());
            assertThat(rig.told).as(token.name()).noneMatch(Rig.Told::done);
            assertThat(rig.guard.held(Board.STEVE)).isFalse();
            assertThat(rig.reviews.open()).isEmpty();
        }
    }

    private static List<TokenCase> exchanges() {
        return TokenCase.all().stream().filter(token -> !token.inClick() && !token.refused()).toList();
    }

    /** The number of steps the exchange of {@code token} leaves waiting after the click, the notice included. */
    private static int steps(TokenCase token) {
        Rig rig = start(token);
        rig.act(Board.Area.STEVE, Press.LEFT, TARGET);
        int steps = 0;
        while (rig.threads.step()) {
            steps++;
        }
        return steps;
    }

    /** The board after Steve clicked the token twice, each exchange and its notice ending before the next click. */
    private static Ledger.Snapshot twice(TokenCase token) {
        Rig rig = start(token);
        rig.act(Board.Area.STEVE, Press.LEFT, TARGET);
        rig.threads.drain();
        rig.act(Board.Area.STEVE, Press.LEFT, TARGET);
        rig.threads.drain();
        return rig.board.snapshot();
    }

    private static Rig start(TokenCase token) {
        Rig rig = new Rig();
        rig.threads.paper();
        token.setUp().accept(rig);
        rig.board.steve.set(Slots.CURSOR, token.cursor());
        rig.board.steve.set(TARGET, token.target());
        return rig;
    }
}
