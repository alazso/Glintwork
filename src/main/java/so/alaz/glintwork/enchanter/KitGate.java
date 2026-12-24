package so.alaz.glintwork.enchanter;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import so.alaz.glintwork.hook.Refusal;

/**
 * Decides whether a player may claim a kit now. It reads the kits in effect and the waits in memory, and changes
 * nothing. Every method may be called from any thread, as far as the permissions of the claimer may be read there.
 */
public final class KitGate {

    /** The start of the permission of a kit, followed by the id of the kit. */
    public static final String PERMISSION = "glintwork.kit.";
    /** The permission that answers for the permission of each kit that is not set for a player. */
    public static final String ALL = PERMISSION + "*";
    /**
     * The permission that skips the wait between two claims. The claim still starts a wait, which replaces the
     * one that was running, also where that one ended later.
     */
    public static final String BYPASS = "glintwork.bypass.kit-cooldown";
    /** The key of the message for a kit that is not in effect or is switched off. */
    public static final String GONE = "kits.refused.gone";
    /** The key of the message for a kit whose file changed since the items of a claim were made. */
    public static final String CHANGED = "kits.refused.changed";
    /** The key of the message for a claimer without the permission of the kit. */
    public static final String NO_PERMISSION = "kits.refused.permission";
    /** The key of the message for a kit with a cooldown while the waits cannot be kept. */
    public static final String UNAVAILABLE = "kits.refused.unavailable";
    /** The start of the key of the message for a running wait, followed by the unit of the time left. */
    public static final String COOLDOWN = "kits.refused.cooldown.";

    private final Supplier<Map<String, Kit>> kits;
    private final KitCooldowns cooldowns;
    private final Clock clock;

    /**
     * Who claims.
     *
     * @param id the id of the player
     * @param permission whether the player holds a permission
     */
    public record Claimer(UUID id, Predicate<String> permission) {
    }

    /**
     * @param kits the kits in effect, by id
     * @param cooldowns the waits
     * @param clock the clock the time left of a wait is measured against
     */
    public KitGate(Supplier<Map<String, Kit>> kits, KitCooldowns cooldowns, Clock clock) {
        this.kits = Objects.requireNonNull(kits, "kits");
        this.cooldowns = Objects.requireNonNull(cooldowns, "cooldowns");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * The permissions of a player as a claim reads them, where {@link #ALL} answers for the permission of one kit
     * that is not set. Nothing else is granted: an operator holds {@link #BYPASS} only where it is given.
     *
     * @param set whether a permission is set for the player, by a grant, a denial or a declared default
     * @param has whether the player holds a permission
     */
    public static Predicate<String> permissions(Predicate<String> set, Predicate<String> has) {
        return permission -> permission.startsWith(PERMISSION) && !set.test(permission)
            ? has.test(ALL) : has.test(permission);
    }

    /**
     * Why {@code claimer} cannot claim the kit {@code kitId} now, or empty. The first of these that holds: the kit
     * is not in effect or is switched off; the claimer lacks the permission of the kit; and, only for a kit with a
     * cooldown, the waits cannot be kept now, or a wait is running and the claimer lacks {@link #BYPASS}. A kit
     * without a cooldown is not refused for a wait held for it.
     *
     * @return a refusal by {@link Refusal.Reason#POLICY} with one of the keys of this class; the refusal of a
     *     running wait carries the tags of {@link TimeLeft#tags()}
     */
    public Optional<Refusal> refusal(Claimer claimer, String kitId) {
        Kit kit = kits.get().get(kitId);
        if (kit == null || !kit.enabled()) {
            return Optional.of(Refusal.policy(GONE, Map.of()));
        }
        if (!claimer.permission().test(PERMISSION + kit.id())) {
            return Optional.of(Refusal.policy(NO_PERMISSION, Map.of()));
        }
        if (kit.cooldown().isZero()) {
            return Optional.empty();
        }
        if (!cooldowns.ready()) {
            return Optional.of(Refusal.policy(UNAVAILABLE, Map.of()));
        }
        if (claimer.permission().test(BYPASS)) {
            return Optional.empty();
        }
        return left(claimer.id(), kit).map(left -> Refusal.policy(COOLDOWN + left.unit().key(), left.tags()));
    }

    /**
     * Why {@code claimer} cannot claim {@code built} now, or empty: {@link #replaced(Kit)} first, then as
     * {@link #refusal(Claimer, String)} for its id.
     *
     * @param built the kit as it was when the items of a claim were made
     */
    public Optional<Refusal> refusal(Claimer claimer, Kit built) {
        Optional<Refusal> replaced = replaced(built);
        return replaced.isPresent() ? replaced : refusal(claimer, built.id());
    }

    /**
     * Why the items made for {@code built} cannot be given now, or empty: the kit of its id is not in effect or
     * is switched off, with {@link #GONE}, or no longer equals {@code built}, with {@link #CHANGED}.
     *
     * @param built the kit as it was when the items were made
     */
    public Optional<Refusal> replaced(Kit built) {
        Kit current = kits.get().get(built.id());
        if (current == null || !current.enabled()) {
            return Optional.of(Refusal.policy(GONE, Map.of()));
        }
        return built.equals(current) ? Optional.empty() : Optional.of(Refusal.policy(CHANGED, Map.of()));
    }

    /**
     * How long {@code player} still waits for {@code kit}, or empty when no wait is running or the kit has no
     * cooldown. A bypass is not asked.
     */
    public Optional<TimeLeft> left(UUID player, Kit kit) {
        if (kit.cooldown().isZero()) {
            return Optional.empty();
        }
        OptionalLong end = cooldowns.endsAt(player, kit.id());
        return end.isPresent() ? Optional.of(TimeLeft.of(end.getAsLong() - clock.millis())) : Optional.empty();
    }
}
