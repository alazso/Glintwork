package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;

/**
 * What a player is told about one try to use a protection crystal on an item.
 *
 * @param done whether one crystal was taken
 * @param kept whether the item is protected now
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 */
public record ProtectionCrystalNotice(boolean done, boolean kept, String key, Map<String, String> tags) {

    /** The key of the message for a crystal that protected an item. */
    public static final String APPLIED = "protection-crystal.applied";
    /** The key of the message for a crystal that was used up and failed to protect the item. */
    public static final String FAILED = "protection-crystal.failed";
    /** The key of the message for a crystal that was not used because the player has an exchange in flight. */
    public static final String BUSY = "protection-crystal.busy";
    /** The key of the message for an item that could not be changed when the crystal was to be used. */
    public static final String UNCHANGED = "protection-crystal.refused.unchanged";

    /** Copies the map. */
    public ProtectionCrystalNotice {
        tags = Map.copyOf(tags);
    }

    /**
     * The notice for {@code result}, the end of the exchange that carried out {@code plan}: {@link #APPLIED} for a
     * plan that protects the item, {@link #FAILED} for one that does not, and the message of the result when the
     * exchange did not go through.
     */
    public static ProtectionCrystalNotice applied(ExchangeResult result, ProtectionCrystalApply.Plan plan) {
        if (!result.success()) {
            Map<String, String> tags = new LinkedHashMap<>(result.tags());
            tags.putIfAbsent("reason", "");
            return new ProtectionCrystalNotice(false, false, result.messageKey(), tags);
        }
        boolean kept = plan.outcome() == ProtectionCrystalApply.Outcome.APPLIED;
        return new ProtectionCrystalNotice(true, kept, kept ? APPLIED : FAILED, Map.of());
    }

    /**
     * The notice for a crystal that is not used on the clicked item. Nothing was taken.
     *
     * @throws NullPointerException when the plan has no message
     */
    public static ProtectionCrystalNotice refused(ProtectionCrystalApply.Plan plan) {
        return new ProtectionCrystalNotice(false, false, Objects.requireNonNull(plan.message(), "message"), Map.of());
    }

    /** The notice for an item that could not be changed when the crystal was to be used. Nothing was taken. */
    public static ProtectionCrystalNotice unchanged() {
        return new ProtectionCrystalNotice(false, false, UNCHANGED, Map.of());
    }

    /** The notice for a crystal that was not used because the player has an exchange in flight. */
    public static ProtectionCrystalNotice busy() {
        return new ProtectionCrystalNotice(false, false, BUSY, Map.of());
    }

    /** The notice for a try that failed before anything was taken. */
    public static ProtectionCrystalNotice error() {
        return new ProtectionCrystalNotice(false, false, Refusal.Reason.ERROR.key(), Map.of());
    }
}
