package so.alaz.glintwork.mechanic;

import java.util.Objects;
import so.alaz.glintwork.engine.EngineTypes;

/** Registers the effect {@value Repair#ID} and the condition {@value Repair#REPAIRABLE}. */
public final class RepairEffects {

    /**
     * What the repair types work with.
     *
     * @param server reads and writes the items of the wearer
     * @param stats counts what the effect did
     */
    public record Context(RepairServer server, RepairStats stats) {

        /** Checks that every part is set. */
        public Context {
            Objects.requireNonNull(server, "server");
            Objects.requireNonNull(stats, "stats");
        }
    }

    private RepairEffects() {
    }

    /** Registers {@value Repair#ID} and {@value Repair#REPAIRABLE} in {@code types}. */
    public static void register(EngineTypes types, Context context) {
        types.effects().register(new Repair(context.server(), context.stats()));
        types.conditions().register(Repair.repairable(context.server()));
    }
}
