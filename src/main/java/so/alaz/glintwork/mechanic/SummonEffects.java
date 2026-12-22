package so.alaz.glintwork.mechanic;

import java.util.Objects;
import java.util.function.Supplier;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Protection;

/** Registers the effect {@value Summon#ID}. */
public final class SummonEffects {

    /**
     * The most allies that may be out.
     *
     * @param perPlayer the most allies of one player, from every enchantment together
     * @param perChunk the most allies of every player together that were called from one square of 3 by 3 chunks
     */
    public record Caps(int perPlayer, int perChunk) {
    }

    /**
     * What a summon works with.
     *
     * @param host tells which entities the calling thread owns
     * @param protection spawns each ally where the player may, through the spawn event of the server
     * @param guard tells whether allies may fight the target of a summon
     * @param allies reserves the slots of a summon and keeps the allies it called
     * @param server reads the world around the player, and prepares each ally and sends it to fight
     * @param caps the caps as they are now
     * @param stats counts what the summons did
     */
    public record Context(Host host, Protection protection, AllyGuard guard, Allies allies, AllyServer server,
                          Supplier<Caps> caps, AllyStats stats) {

        /** Checks that every part is set. */
        public Context {
            Objects.requireNonNull(host, "host");
            Objects.requireNonNull(protection, "protection");
            Objects.requireNonNull(guard, "guard");
            Objects.requireNonNull(allies, "allies");
            Objects.requireNonNull(server, "server");
            Objects.requireNonNull(caps, "caps");
            Objects.requireNonNull(stats, "stats");
        }
    }

    private SummonEffects() {
    }

    /** Registers {@value Summon#ID}, whose target is one of the targets of {@code types}, in {@code types}. */
    public static void register(EngineTypes types, Context context) {
        types.effects().register(new Summon(types.targets(), context));
    }
}
