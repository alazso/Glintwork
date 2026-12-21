package so.alaz.glintwork.mechanic;

import java.util.Objects;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Names;

/** Registers the effects on the player a hit struck. */
public final class PvpEffects {

    /**
     * What the effects on the player a hit struck work with.
     *
     * @param server reads the entities and the hit, writes and wears the victim's items, and moves experience
     * @param groups gives the item groups in effect, read at each hit
     * @param random picks among the pieces that qualify, and the order of a shuffled hotbar
     * @param stats counts what the effects did
     */
    public record Context(PvpServer server, Supplier<ItemGroups> groups, RandomGenerator random, PvpStats stats) {

        /** Checks that every part is set. */
        public Context {
            Objects.requireNonNull(server, "server");
            Objects.requireNonNull(groups, "groups");
            Objects.requireNonNull(random, "random");
            Objects.requireNonNull(stats, "stats");
        }
    }

    private PvpEffects() {
    }

    /**
     * Registers {@value Disarm#ID}, {@value HotbarShuffle#ID}, {@value ArmorWear#ID} and {@value XpSteal#ID} in
     * {@code types}.
     */
    public static void register(EngineTypes types, Names names, Context context) {
        types.effects().register(Disarm.create(names, context));
        types.effects().register(HotbarShuffle.create(context));
        types.effects().register(ArmorWear.create(names, context));
        types.effects().register(XpSteal.create(context));
    }
}
