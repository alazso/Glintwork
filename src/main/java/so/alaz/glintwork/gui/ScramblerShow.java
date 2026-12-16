package so.alaz.glintwork.gui;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.bukkit.entity.Player;
import so.alaz.glintwork.config.ScramblerSettings;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.item.Book;

/**
 * What a player sees once a scrambler gave a book new rates: a sound, and the animation of the new rates when the
 * settings turn it on and the player has only their own inventory open. A stack on the cursor is put back in the
 * inventory before the animation opens.
 */
public final class ScramblerShow {

    private final Supplier<ScramblerSettings> settings;
    private final RandomGenerator random;
    private final Consumer<Player> sound;
    private final Predicate<Player> ownInventory;
    private final BiConsumer<Player, ScramblerReel> open;

    /**
     * @param settings the settings of the scrambler, read at each notice
     * @param random draws the frames of the animation
     * @param sound plays the sound of a scrambler that was used
     * @param ownInventory whether the player has only their own inventory open
     * @param open opens the animation of a reel for a player
     */
    public ScramblerShow(Supplier<ScramblerSettings> settings, RandomGenerator random, Consumer<Player> sound,
                         Predicate<Player> ownInventory, BiConsumer<Player, ScramblerReel> open) {
        this.settings = settings;
        this.random = random;
        this.sound = sound;
        this.ownInventory = ownInventory;
        this.open = open;
    }

    /**
     * Shows {@code notice} to {@code online}, after its message was sent. Does nothing for a notice of a scrambler
     * that was not used. Call it on the thread of the player.
     */
    public void show(Player online, ScramblerNotice notice) {
        ScramblerApply.Plan plan = notice.plan();
        Book next = plan == null ? null : plan.next();
        Category category = plan == null ? null : plan.category();
        if (!notice.done() || next == null || category == null) {
            return;
        }
        sound.accept(online);
        ScramblerSettings scrambling = settings.get();
        if (!scrambling.animation() || !ownInventory.test(online)) {
            return;
        }
        if (!online.getItemOnCursor().isEmpty()) {
            // Opening a menu over the player's own inventory keeps the cursor stack on that inventory
            // out of sight; closing it first puts the stack back in the inventory.
            online.closeInventory();
        }
        open.accept(online, ScramblerReel.of(next, category, scrambling.animationTicks(), random));
    }
}
