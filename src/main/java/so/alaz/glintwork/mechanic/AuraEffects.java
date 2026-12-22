package so.alaz.glintwork.mechanic;

import java.util.Objects;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;

/** Registers the effects {@value AuraPotion#ID} and {@value AuraFire#ID}. */
public final class AuraEffects {

    /**
     * What auras work with.
     *
     * @param host finds and reads the entities near the wearer, and gives them potion effects
     * @param protection answers for each entity an aura reaches, and sets it on fire
     * @param relations tells friends of the wearer, who are spared
     * @param stats counts what the auras did
     */
    public record Context(Host host, Protection protection, Relations relations, AuraStats stats) {

        /** Checks that every part is set. */
        public Context {
            Objects.requireNonNull(host, "host");
            Objects.requireNonNull(protection, "protection");
            Objects.requireNonNull(relations, "relations");
            Objects.requireNonNull(stats, "stats");
        }
    }

    private AuraEffects() {
    }

    /**
     * Registers {@value AuraPotion#ID}, whose potion effects are those of {@code names}, and {@value AuraFire#ID} in
     * {@code types}.
     */
    public static void register(EngineTypes types, Names names, Context context) {
        types.effects().register(AuraPotion.create(names, context));
        types.effects().register(new AuraFire(context));
    }
}
