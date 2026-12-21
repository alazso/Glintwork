package so.alaz.glintwork.drop;

import java.util.Set;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DeathBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Types;

/**
 * Registers the effects that change the drops and the XP of a death. They answer {@code kill} only and change its
 * event, so they run when it fires and a later cancel of the death voids them. They only write requests into the
 * {@link DeathBox} of the activation; the trigger adds the head and sets the XP after every enchantment of the kill
 * ran.
 */
public final class DeathEffects {

    /** The id of the effect that adds a head to the drops. */
    public static final String HEAD = "drop_head";
    /** The id of the effect that multiplies the XP of the death. */
    public static final String XP = "kill_xp";
    /** The most points {@code most} accepts. */
    public static final int MOST = 100_000;

    private DeathEffects() {
    }

    /**
     * Registers {@code drop_head} and {@code kill_xp} in {@code types}.
     *
     * @param random rolls the odds of a head
     * @param heads gives the heads of {@code heads.yml} in effect, read each time an effect runs
     */
    public static void register(EngineTypes types, RandomGenerator random, Supplier<HeadTable> heads) {
        types.effects().register(Types.eventEffect(HEAD, "Adds the head heads.yml lists for the entity killed to the"
                + " drops of the death, with the odds the file gives. One head per death at most, and none when the"
                + " drops already hold that head.", OptionSchema.NONE, Set.of(BuiltInTriggers.KILL),
            (activation, options) -> {
                DeathBox box = box(activation);
                if (box == null) {
                    return;
                }
                String type = box.victimType();
                HeadTable.Head head = heads.get().find(type);
                if (head == null) {
                    activation.note("heads.yml lists no head for " + type + ".");
                    return;
                }
                if (box.holds(head.head())) {
                    activation.note("The drops already hold this head, so " + HEAD + " adds none.");
                    return;
                }
                if (head.odds() < HeadTable.ALWAYS && random.nextDouble() * HeadTable.ALWAYS >= head.odds()) {
                    activation.note("Missed the " + OptionTypes.plain(head.odds()) + "% odds heads.yml gives " + type
                        + ".");
                    return;
                }
                if (!box.head(head.head())) {
                    activation.note("Another enchantment already added a head to this death.");
                    return;
                }
                activation.note("Added a " + head.head() + " to the drops.");
            }));

        Option<Scaled> factor = Option.required("factor", OptionTypes.scaled(1, 100),
            "What the XP of the death is multiplied by.");
        Option<Boolean> players = Option.optional("players", OptionTypes.bool(), false,
            "Whether the XP of a player killed is multiplied too.");
        Option<Integer> most = Option.optional("most", OptionTypes.integer(1, MOST), 1000,
            "The most XP points it adds to one death.");
        types.effects().register(Types.eventEffect(XP, "Multiplies the XP the entity killed drops, adding at most"
                + " most points. Two uses on one death do not add up: the one that gives the most XP wins.",
            OptionSchema.of(factor, players, most), Set.of(BuiltInTriggers.KILL), (activation, options) -> {
                DeathBox box = box(activation);
                if (box == null) {
                    return;
                }
                if (box.player() != null && !options.get(players)) {
                    activation.note("The victim is a player and players is off, so its XP stays as it is.");
                    return;
                }
                int base = box.baseXp();
                if (base == 0) {
                    activation.note("The death drops no XP, so there is nothing to multiply.");
                    return;
                }
                int before = box.xp();
                double by = options.get(factor).at(activation.level());
                if (!box.xp(by, options.get(most))) {
                    activation.note(before > base ? "Another enchantment already raised the XP of the death to "
                        + before + "." : "A factor of " + OptionTypes.plain(by) + " adds nothing to the " + base
                        + " XP of the death.");
                    return;
                }
                activation.note("The death drops " + box.xp() + " XP instead of " + base + ".");
            }));
    }

    /** The box of {@code activation}, or {@code null} after a note when the kill runs after the death. */
    private static @Nullable DeathBox box(Activation activation) {
        DeathBox box = activation.get(Keys.DEATH).orElse(null);
        if (box == null) {
            activation.note("The kill was handled on the killer's thread after the death, so its drops and XP could"
                + " not change.");
        }
        return box;
    }
}
