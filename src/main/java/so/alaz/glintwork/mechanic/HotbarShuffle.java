package so.alaz.glintwork.mechanic;

import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.OptionSchema;

/**
 * The effect {@value #ID}: puts the items of the hotbar of the player a hit struck in a random order in which each of
 * the nine slots takes the item of another, the slot in the hand included, while the slot the player holds stays
 * selected, so what they hold changes unless the slot it takes from is empty too or holds the same item. Empty slots
 * take part, the off hand stays as it is, and a use of the main hand stops. A hotbar with no item is left as it is. It
 * follows the rules of {@link PvpEffect} for an effect that moves items.
 */
public final class HotbarShuffle extends PvpEffect {

    /** The id definition files use. */
    public static final String ID = "hotbar_shuffle";

    private final PvpEffects.Context context;

    private HotbarShuffle(PvpEffects.Context context) {
        super(ID, "Shuffles the hotbar of the player a hit struck: each of its nine slots takes the item of another,"
            + " the slot in the hand included.", OptionSchema.NONE, context.server(), true);
        this.context = context;
    }

    /** The effect. */
    static HotbarShuffle create(PvpEffects.Context context) {
        return new HotbarShuffle(context);
    }

    @Override
    protected void leftAlone() {
        context.stats().shuffleLeftAlone();
    }

    @Override
    protected void run(Hit hit) {
        Activation activation = hit.activation();
        LivingEntity victim = hit.victim();
        PvpServer.Snapshot before = server.snapshot(victim);
        if (!server.storage(victim).empty().subList(0, PvpServer.HOTBAR).contains(false)) {
            activation.note("The victim's hotbar is empty, so nothing was shuffled.");
            context.stats().emptyHotbar();
            return;
        }
        if (!server.shuffle(victim, Cycle.of(PvpServer.HOTBAR, context.random()), before)) {
            activation.note("The hotbar changed before the shuffle, so nothing moved.");
            return;
        }
        context.stats().shuffled();
    }
}
