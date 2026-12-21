package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.Options;

/**
 * An effect on the player a hit struck. It acts only under {@code melee_hit} and {@code projectile_hit}, once the hit
 * stands, and only on the entity the hit struck. It leaves alone a hit an enchantment caused, a hit the activation's
 * own cancel stopped, the holder struck by its own projectile, a victim another thread runs, a hit a shield blocked,
 * and a victim that is not a player, is a non-player character or is in creative or spectator mode. An effect that
 * moves items also leaves alone a victim with a container open or an item on the cursor or in the crafting grid, and a
 * hit that takes the victim's last health. Each of these writes its reason for explain and counts as left alone. It
 * asks no protection, since the hit already let the holder act on its victim, and takes nothing from the budget.
 */
public abstract class PvpEffect implements Effect {

    private final String id;
    private final String description;
    private final OptionSchema schema;
    private final boolean movesItems;
    /** Reads the entities and the hit. */
    protected final PvpServer server;

    /**
     * A hit that passed the common checks.
     *
     * @param activation the activation
     * @param victim the player the hit struck
     * @param options the options of the use
     */
    protected record Hit(Activation activation, LivingEntity victim, Options options) {
    }

    /**
     * @param id the id definition files use
     * @param description one sentence for the generated reference
     * @param schema the options of the effect
     * @param server reads the entities and the hit
     * @param movesItems whether the effect moves items of the victim
     */
    protected PvpEffect(String id, String description, OptionSchema schema, PvpServer server, boolean movesItems) {
        this.id = id;
        this.description = description;
        this.schema = schema;
        this.server = server;
        this.movesItems = movesItems;
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final String description() {
        return description;
    }

    @Override
    public final OptionSchema options() {
        return schema;
    }

    @Override
    public final Set<String> triggers() {
        return Set.of(BuiltInTriggers.MELEE_HIT, BuiltInTriggers.PROJECTILE_HIT);
    }

    @Override
    public final boolean onGenerated() {
        return false;
    }

    @Override
    public final Stage stage() {
        return Stage.OUTCOME;
    }

    /**
     * Whether the effect moves items of the victim, so that it also leaves alone a victim with a container open or an
     * item on the cursor or in the crafting grid, and a hit that takes the victim's last health.
     */
    public final boolean movesItems() {
        return movesItems;
    }

    /** Counts a hit the common checks left alone. */
    protected abstract void leftAlone();

    /** Acts on the player a hit that passed the common checks struck. */
    protected abstract void run(Hit hit);

    @Override
    public final void apply(Activation activation, Options options) {
        Execution.Frame frame = Execution.current();
        if (frame != null && frame.depth() > 0) {
            leave(activation, id + " does not run on a hit an enchantment caused.");
            return;
        }
        LivingEntity victim = BuiltInEffects.direct(activation).orElse(null);
        if (victim == null) {
            leave(activation, id + " acts only on the entity a hit that stands struck.");
            return;
        }
        if (victim.equals(activation.actor())) {
            leave(activation, "The hit struck the holder, so " + id + " did nothing.");
            return;
        }
        if (!server.owned(victim)) {
            leave(activation, "The victim is in a part of the world another thread runs, so " + id + " did nothing.");
            return;
        }
        Event event = activation.get(Keys.EVENT).orElse(null);
        if (event != null && server.shieldBlocked(event)) {
            leave(activation, "The victim's shield blocked the hit, so " + id + " did nothing.");
            return;
        }
        String person = refusal(server.person(victim));
        if (person != null) {
            leave(activation, "The victim " + person + ", so " + id + " did nothing.");
            return;
        }
        if (movesItems && event != null && server.lethal(event, victim)) {
            leave(activation, "The hit takes the victim's last health, so " + id + " moved nothing.");
            return;
        }
        run(new Hit(activation, victim, options));
    }

    /**
     * Whether an item group {@code named} lists is not among {@code groups}, as after a reload that removed it; it
     * then writes for explain which one.
     */
    protected static boolean gone(Activation activation, ItemGroups groups, List<String> named) {
        for (String name : named) {
            if (!groups.ids().contains(name)) {
                activation.note("The item group " + name + " no longer exists, so nothing changed.");
                return true;
            }
        }
        return false;
    }

    /** Writes {@code note} for explain and counts the hit as left alone. */
    private void leave(Activation activation, String note) {
        activation.note(note);
        leftAlone();
    }

    /**
     * Why the effect leaves {@code person} alone, as the end of a sentence that starts with "The victim", or
     * {@code null} when it does not.
     */
    private @Nullable String refusal(PvpServer.Person person) {
        if (!person.player()) {
            return "is not a player";
        }
        if (person.character()) {
            return "is a non-player character";
        }
        if (person.mode() == GameMode.CREATIVE) {
            return "is in creative mode";
        }
        if (person.mode() == GameMode.SPECTATOR) {
            return "is in spectator mode";
        }
        if (movesItems && person.viewing()) {
            return "has a container open";
        }
        if (movesItems && person.carrying()) {
            return "holds an item on the cursor or in the crafting grid";
        }
        return null;
    }
}
