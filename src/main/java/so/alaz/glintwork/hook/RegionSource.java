package so.alaz.glintwork.hook;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** The regions of a region plugin, as the protection check asks about them. */
public interface RegionSource {

    /** No region plugin: every question abstains. */
    RegionSource NONE = new RegionSource() {
        @Override
        public String name() {
            return "Regions";
        }

        @Override
        public HookStatus status() {
            return new HookStatus(name(), HookState.SWITCHED_OFF, null, null);
        }

        @Override
        public long failures() {
            return 0;
        }

        @Override
        public @Nullable String lastFailure() {
            return null;
        }

        @Override
        public Answer build(Player player, Location place) {
            return Answer.ABSTAIN;
        }

        @Override
        public Answer pvp(LivingEntity actor, LivingEntity target) {
            return Answer.ABSTAIN;
        }

        @Override
        public List<String> regionsAt(Location place) {
            return List.of();
        }
    };

    /** The answer of a region plugin. */
    enum Answer {
        /** It allows. */
        ALLOW,
        /** It denies. */
        DENY,
        /** It has nothing to say: not hooked, or it cannot answer the question. */
        ABSTAIN,
        /** The call failed, so the action is denied. */
        FAILED
    }

    /** The name of the region plugin, such as {@code WorldGuard}. */
    String name();

    /** The state of the hook, {@link HookState#FAILED} after a call failed. Callable from any thread. */
    HookStatus status();

    /** How many calls failed. Callable from any thread. */
    long failures();

    /** The class of the last failure and when it happened, or {@code null} before the first. */
    @Nullable String lastFailure();

    /** Whether {@code player} may build at {@code place}. Runs on the thread that owns the player. */
    Answer build(Player player, Location place);

    /** Whether {@code actor} may harm {@code target}: {@link Answer#DENY}, {@link Answer#FAILED} or abstain. */
    Answer pvp(LivingEntity actor, LivingEntity target);

    /**
     * The ids of the regions at {@code place}, compared without regard to case.
     *
     * @return the ids, empty when not hooked, or {@code null} when the lookup failed
     */
    @Nullable List<String> regionsAt(Location place);
}
