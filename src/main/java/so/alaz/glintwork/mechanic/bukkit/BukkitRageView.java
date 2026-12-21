package so.alaz.glintwork.mechanic.bukkit;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.RageView;
import so.alaz.taffy.platform.Scheduler;

/**
 * Shows the rage of a player with the line {@value #BAR} of the language file. Under {@code display: action_bar} the
 * line shows above the hotbar once for each hit that built the rage, and nothing when the line is empty; when damage
 * ends the rage, the line {@value #LOST} shows there. Under {@code display: boss_bar} it is the title of a red boss bar
 * that fills with the hits built and hides when the rage runs out, ends or shows elsewhere; one delayed task per
 * player, which follows the player, hides it once the rage runs out. It shows nothing to a mob and nothing under
 * {@code display: none}. It has no way to write in chat.
 *
 * <p>The bar of a player is shown, changed and hidden on the thread that owns the player. {@link #forget} and
 * {@link #bars} are callable from any thread.
 */
public final class BukkitRageView implements RageView {

    /** The key of the line that shows the rage of a player. */
    public static final String BAR = "combat.rage.bar";
    /** The key of the line that shows above the hotbar that damage ended the rage of a player. */
    public static final String LOST = "combat.rage.lost";

    /** Gives the lines of the language file. */
    @FunctionalInterface
    public interface Lines {

        /**
         * The line {@code key} in the language of {@code player}, with {@code tags} put in, or {@code null} when the
         * language file leaves it empty.
         */
        @Nullable Component line(Player player, String key, Map<String, String> tags);
    }

    /** The boss bar of one player and the task that hides it once the rage runs out. */
    private static final class Bar {

        private final BossBar bar;
        private volatile @Nullable ScheduledTask task;

        private Bar(BossBar bar) {
            this.bar = bar;
        }
    }

    private final Scheduler scheduler;
    private final RageStore rages;
    private final Lines lines;
    private final Map<UUID, Bar> bars = new ConcurrentHashMap<>();

    /**
     * @param scheduler runs the task that hides a boss bar on the thread that owns its player
     * @param rages tells how long the rage of a player lasts
     * @param lines gives the lines of the language file
     */
    public BukkitRageView(Scheduler scheduler, RageStore rages, Lines lines) {
        this.scheduler = scheduler;
        this.rages = rages;
        this.lines = lines;
    }

    @Override
    public void shown(LivingEntity holder, Shown shown) {
        if (!(holder instanceof Player player)) {
            return;
        }
        if (Rage.BOSS_BAR.equals(shown.display())) {
            bar(player, shown);
            return;
        }
        hide(player);
        if (Rage.ACTION_BAR.equals(shown.display())) {
            Component line = lines.line(player, BAR, shown.tags());
            if (line != null) {
                player.sendActionBar(line);
            }
        }
    }

    @Override
    public void lost(LivingEntity holder, String display) {
        if (!(holder instanceof Player player)) {
            return;
        }
        hide(player);
        if (Rage.ACTION_BAR.equals(display)) {
            Component line = lines.line(player, LOST, Map.of());
            if (line != null) {
                player.sendActionBar(line);
            }
        }
    }

    @Override
    public void ended(LivingEntity holder) {
        if (holder instanceof Player player) {
            hide(player);
        }
    }

    @Override
    public void forget(UUID holder) {
        Bar kept = bars.remove(holder);
        if (kept != null) {
            cancel(kept);
        }
    }

    /**
     * Hides the boss bar of each player of {@code online}, then drops every bar and cancels its task. Runs on the
     * main thread of Paper, where it may touch every player.
     */
    public void close(Collection<? extends Player> online) {
        online.forEach(this::hide);
        bars.values().forEach(BukkitRageView::cancel);
        bars.clear();
    }

    /** The number of boss bars that show rage. */
    public int bars() {
        return bars.size();
    }

    /** Shows the rage of {@code player} in its boss bar, made and timed on the first hit. */
    private void bar(Player player, Shown shown) {
        UUID id = player.getUniqueId();
        Component title = lines.line(player, BAR, shown.tags());
        Component name = title == null ? Component.empty() : title;
        float progress = Math.clamp((float) shown.hits() / shown.most(), 0f, 1f);
        Bar kept = bars.get(id);
        if (kept == null) {
            kept = new Bar(BossBar.bossBar(name, progress, BossBar.Color.RED, BossBar.Overlay.PROGRESS));
            bars.put(id, kept);
            if (!schedule(player, kept)) {
                return;
            }
        } else {
            kept.bar.name(name);
            kept.bar.progress(progress);
        }
        player.showBossBar(kept.bar);
    }

    /**
     * Schedules the task that looks at the rage of {@code player} when it would run out. Drops {@code kept} when
     * nothing could be scheduled, as for a player who is gone.
     *
     * @return whether the task was scheduled
     */
    private boolean schedule(Player player, Bar kept) {
        UUID id = player.getUniqueId();
        ScheduledTask task = scheduler.delayedEntity(player, () -> due(player, kept), () -> bars.remove(id, kept),
            rages.left(id));
        kept.task = task;
        if (task == null) {
            bars.remove(id, kept);
            return false;
        }
        return true;
    }

    /** Hides the bar {@code kept} once the rage of {@code player} ran out, or waits for what is left of it. */
    private void due(Player player, Bar kept) {
        UUID id = player.getUniqueId();
        if (bars.get(id) != kept) {
            return;
        }
        if (rages.left(id).isZero()) {
            if (bars.remove(id, kept)) {
                player.hideBossBar(kept.bar);
            }
            return;
        }
        if (!schedule(player, kept)) {
            player.hideBossBar(kept.bar);
        }
    }

    /** Hides the boss bar of {@code player} and cancels its task, when it has one. */
    private void hide(Player player) {
        Bar kept = bars.remove(player.getUniqueId());
        if (kept != null) {
            cancel(kept);
            player.hideBossBar(kept.bar);
        }
    }

    private static void cancel(Bar kept) {
        ScheduledTask task = kept.task;
        if (task != null) {
            task.cancel();
        }
    }
}
