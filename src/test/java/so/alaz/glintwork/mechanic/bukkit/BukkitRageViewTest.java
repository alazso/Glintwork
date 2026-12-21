package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.ignoreStubs;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.RageView;
import so.alaz.taffy.platform.Scheduler;

class BukkitRageViewTest {

    private static final Duration IDLE = Duration.ofSeconds(5);

    /** A task the view scheduled: on whom, what it runs when due or when its entity retires, and after how long. */
    private record Scheduled(Entity entity, Runnable due, Runnable retired, Duration delay, ScheduledTask task) {
    }

    private final Player steve = player("Steve");
    private final Player alex = player("Alex");
    private final Component line = Component.text("Rage x1.2 (1/5)");
    private final Component lostLine = Component.text("Rage lost");
    private final List<String> asked = new ArrayList<>();
    /** The line the language file gives for the rage, or {@code null} for an empty one. */
    private Component given = line;
    /** The line the language file gives for a rage damage ended, or {@code null} for an empty one. */
    private Component lost = lostLine;
    private final AtomicLong clock = new AtomicLong(1_000);
    private final RageStore rages = new RageStore(clock::get);
    private final Scheduler scheduler = mock(Scheduler.class);
    private final List<Scheduled> scheduled = new ArrayList<>();
    private final BukkitRageView view = new BukkitRageView(scheduler, rages, (player, key, tags) -> {
        asked.add(key + " " + tags);
        return key.equals(BukkitRageView.LOST) ? lost : given;
    });

    BukkitRageViewTest() {
        when(scheduler.delayedEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class))).thenAnswer(call -> {
                ScheduledTask task = mock(ScheduledTask.class);
                scheduled.add(new Scheduled(call.getArgument(0), call.getArgument(1), call.getArgument(2),
                    call.getArgument(3), task));
                return task;
            });
    }

    private static Player player(String name) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        return player;
    }

    private static RageView.Shown shown(String display) {
        return shown(display, 1);
    }

    private static RageView.Shown shown(String display, int hits) {
        return new RageView.Shown(display, 1 + 0.2 * hits, hits, 5);
    }

    /** Raises the rage of {@code holder} and shows it in a boss bar. */
    private void hit(Player holder) {
        RageStore.Stack stack = rages.raise(holder.getUniqueId(), 5, IDLE, Rage.BOSS_BAR, Rage.ATTACKED);
        view.shown(holder, shown(Rage.BOSS_BAR, stack.hits()));
    }

    private void pass(Duration time) {
        clock.addAndGet(time.toNanos());
    }

    /** The boss bars shown to {@code player}, one for each time one was shown. */
    private static List<BossBar> barsOf(Player player) {
        ArgumentCaptor<BossBar> bars = ArgumentCaptor.forClass(BossBar.class);
        verify(player, atLeastOnce()).showBossBar(bars.capture());
        return bars.getAllValues();
    }

    @Test
    void theActionBarShowsTheRageAndNothingGoesToChat() {
        view.shown(steve, shown(Rage.ACTION_BAR));

        verify(steve).sendActionBar(line);
        verifyNoMoreInteractions(ignoreStubs(steve));
        assertThat(asked).singleElement().asString().startsWith(BukkitRageView.BAR + " ");
        assertThat(asked.getFirst()).contains("multiplier=1.2", "hits=1", "most=5");
        verifyNoInteractions(scheduler);
    }

    @Test
    void anEmptyLineShowsNothing() {
        given = null;

        view.shown(steve, shown(Rage.ACTION_BAR));

        assertThat(asked).hasSize(1);
        verifyNoMoreInteractions(ignoreStubs(steve));
    }

    @Test
    void aDisplayOfNoneShowsNothing() {
        view.shown(steve, shown(Rage.NONE));

        assertThat(asked).isEmpty();
        verifyNoMoreInteractions(ignoreStubs(steve));
    }

    @Test
    void aMobHolderIsShownNothing() {
        Zombie zombie = mock(Zombie.class);

        for (String display : List.of(Rage.ACTION_BAR, Rage.BOSS_BAR)) {
            view.shown(zombie, shown(display));
        }
        view.lost(zombie, Rage.ACTION_BAR);
        view.ended(zombie);
        view.forget(UUID.randomUUID());

        assertThat(asked).isEmpty();
        verifyNoInteractions(zombie, scheduler);
        assertThat(view.bars()).isZero();
    }

    @Test
    void theViewHasNoWayToWriteInChat() throws Exception {
        String source = Files.readString(
            Path.of("src/main/java/so/alaz/glintwork/mechanic/bukkit/BukkitRageView.java"));

        assertThat(source).contains("sendActionBar(", "showBossBar(").doesNotContain("sendMessage(",
            "sendRichMessage(", "sendPlainMessage(", "sendRawMessage(", "spigot()", "broadcast");
    }

    @Test
    void aBossBarFillsWithTheHitsAndHidesWhenTheRageRunsOut() {
        hit(steve);

        BossBar bar = barsOf(steve).getFirst();
        assertThat(bar.name()).isEqualTo(line);
        assertThat(bar.progress()).isEqualTo(0.2f);
        assertThat(bar.color()).isEqualTo(BossBar.Color.RED);
        assertThat(bar.overlay()).isEqualTo(BossBar.Overlay.PROGRESS);
        assertThat(scheduled).singleElement().satisfies(task -> {
            assertThat(task.entity()).isSameAs(steve);
            assertThat(task.delay()).isEqualTo(IDLE);
        });
        assertThat(view.bars()).isOne();

        pass(Duration.ofSeconds(2));
        hit(steve);
        assertThat(bar.progress()).isEqualTo(0.4f);
        assertThat(scheduled).hasSize(1);

        pass(Duration.ofSeconds(3));
        scheduled.getFirst().due().run();
        assertThat(scheduled).hasSize(2);
        assertThat(scheduled.getLast().delay()).isEqualTo(Duration.ofSeconds(2));
        verify(steve, never()).hideBossBar(any());
        assertThat(view.bars()).isOne();

        pass(Duration.ofSeconds(2));
        scheduled.getLast().due().run();
        verify(steve).hideBossBar(bar);
        assertThat(view.bars()).isZero();
        assertThat(scheduled).hasSize(2);
        verify(steve, never()).sendActionBar(any(Component.class));
    }

    @Test
    void anEmptyLineLeavesTheBossBarWithoutATitle() {
        given = null;

        hit(steve);

        assertThat(barsOf(steve).getFirst().name()).isEqualTo(Component.empty());
    }

    @Test
    void oneBarAndOneTaskPerHolder() {
        for (int each = 0; each < 3; each++) {
            hit(steve);
        }
        hit(alex);

        List<BossBar> steves = barsOf(steve);
        assertThat(steves).hasSize(3).containsOnly(steves.getFirst());
        assertThat(steves.getFirst().progress()).isEqualTo(0.6f);
        assertThat(barsOf(alex)).singleElement().isNotSameAs(steves.getFirst());
        assertThat(scheduled).extracting(Scheduled::entity).containsExactly(steve, alex);
        assertThat(view.bars()).isEqualTo(2);
    }

    @Test
    void aBossBarHidesAtOnceWhenDamageEndsTheRageOrTheHolderDies() {
        hit(steve);
        hit(alex);
        BossBar steves = barsOf(steve).getFirst();
        BossBar alexs = barsOf(alex).getFirst();

        view.lost(steve, Rage.BOSS_BAR);
        view.ended(alex);

        verify(steve).hideBossBar(steves);
        verify(alex).hideBossBar(alexs);
        verify(scheduled.getFirst().task()).cancel();
        verify(scheduled.getLast().task()).cancel();
        verify(steve, never()).sendActionBar(any(Component.class));
        assertThat(view.bars()).isZero();

        scheduled.getFirst().due().run();
        verify(steve, times(1)).hideBossBar(any());
    }

    @Test
    void aLostRageShowsOnTheActionBarOnlyWhenThatIsTheDisplay() {
        view.lost(steve, Rage.ACTION_BAR);
        verify(steve).sendActionBar(lostLine);
        assertThat(asked).containsExactly(BukkitRageView.LOST + " {}");

        view.lost(alex, Rage.NONE);
        view.lost(alex, Rage.BOSS_BAR);
        lost = null;
        view.lost(alex, Rage.ACTION_BAR);

        verify(alex, never()).sendActionBar(any(Component.class));
        verifyNoMoreInteractions(ignoreStubs(steve, alex));
        verifyNoInteractions(scheduler);
    }

    @Test
    void aRemovedHolderKeepsNoBarWhenNothingCouldBeScheduled() {
        when(scheduler.delayedEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class))).thenAnswer(call -> {
                call.<Runnable>getArgument(2).run();
                return null;
            });

        hit(steve);

        assertThat(view.bars()).isZero();
        verify(steve, never()).showBossBar(any());
    }

    @Test
    void switchingToTheActionBarCancelsTheBarTask() {
        hit(steve);
        BossBar bar = barsOf(steve).getFirst();

        view.shown(steve, shown(Rage.ACTION_BAR, 2));

        verify(scheduled.getFirst().task()).cancel();
        verify(steve).hideBossBar(bar);
        verify(steve).sendActionBar(line);
        assertThat(view.bars()).isZero();
        scheduled.getFirst().due().run();
        verify(steve, times(1)).hideBossBar(any());

        hit(steve);
        view.shown(steve, shown(Rage.NONE, 3));
        verify(scheduled.getLast().task()).cancel();
        verify(steve, times(2)).hideBossBar(any());
        assertThat(view.bars()).isZero();
    }

    @Test
    void aHolderWhoLeavesKeepsNoBarAndNoTask() {
        hit(steve);
        hit(alex);

        view.forget(steve.getUniqueId());
        scheduled.getLast().retired().run();

        verify(scheduled.getFirst().task()).cancel();
        assertThat(view.bars()).isZero();
        verify(steve, never()).hideBossBar(any());
        verify(alex, never()).hideBossBar(any());
        scheduled.getFirst().due().run();
        verify(steve, never()).hideBossBar(any());
    }

    @Test
    void closingHidesEveryBar() {
        Player sam = player("Sam");
        hit(steve);
        hit(alex);
        hit(sam);
        BossBar steves = barsOf(steve).getFirst();
        BossBar alexs = barsOf(alex).getFirst();

        view.close(List.of(steve, alex));

        verify(steve).hideBossBar(steves);
        verify(alex).hideBossBar(alexs);
        verify(sam, never()).hideBossBar(any());
        assertThat(scheduled).allSatisfy(task -> verify(task.task()).cancel());
        assertThat(view.bars()).isZero();
    }
}
