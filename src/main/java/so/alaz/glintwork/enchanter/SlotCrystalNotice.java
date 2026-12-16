package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.SlotLimit;

/**
 * What a player is told about one try to use a slot crystal on an item.
 *
 * @param done whether one slot crystal was taken and the item has one more slot
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 */
public record SlotCrystalNotice(boolean done, String key, Map<String, String> tags) {

    /** The key of the message for a slot crystal that gave an item a slot beyond its base. */
    public static final String ADDED = "slot-crystal.applied.added";
    /** The key of the message for a slot crystal that gave back a slot a failed book took. */
    public static final String RESTORED = "slot-crystal.applied.restored";
    /**
     * The key of the message for a slot crystal that gave back a slot a failed book took while the item still has
     * no place.
     */
    public static final String STILL_NONE = "slot-crystal.applied.still-none";
    /** The key of the message for an item that could not be changed when the slot crystal was to be used. */
    public static final String UNCHANGED = "slot-crystal.refused.unchanged";
    /** The key of the message for a slot crystal that was not used because the player has an exchange in flight. */
    public static final String BUSY = "slot-crystal.busy";

    /** Copies the map. */
    public SlotCrystalNotice {
        tags = Map.copyOf(tags);
    }

    /**
     * The notice for {@code result}, the end of the exchange that carried out {@code plan}. The message of a slot
     * crystal that was used is {@link #STILL_NONE} when the base adjusted by the new slot value is still 0 or less,
     * {@link #RESTORED} when the item had lost slots and {@link #ADDED} otherwise. It names the limit of the item
     * afterwards and the maximum, and for {@link #STILL_NONE} also, as {@code needed}, how many more slot crystals
     * give the item its first place.
     *
     * @throws NullPointerException when the exchange went through and the plan has no limit before
     */
    public static SlotCrystalNotice applied(ExchangeResult result, SlotCrystalApply.Plan plan) {
        if (!result.success()) {
            Map<String, String> tags = new LinkedHashMap<>(result.tags());
            tags.putIfAbsent("reason", "");
            return new SlotCrystalNotice(false, result.messageKey(), tags);
        }
        SlotLimit before = Objects.requireNonNull(plan.before(), "before");
        SlotLimit after = new SlotLimit(before.base(), before.baseSource(), before.value() + 1, before.maximum(),
            before.maximumSource());
        long adjusted = (long) after.base() + after.value();
        if (adjusted <= 0) {
            Map<String, String> tags = new LinkedHashMap<>(numbers(after));
            tags.put("needed", Long.toString(1 - adjusted));
            return new SlotCrystalNotice(true, STILL_NONE, tags);
        }
        return new SlotCrystalNotice(true, before.value() < 0 ? RESTORED : ADDED, numbers(after));
    }

    /**
     * The notice for a slot crystal that is not used on the clicked item. Nothing was taken. A refusal at the
     * maximum names the limit of the item and the maximum.
     *
     * @throws NullPointerException when the plan has no message
     */
    public static SlotCrystalNotice refused(SlotCrystalApply.Plan plan) {
        SlotLimit before = plan.before();
        return new SlotCrystalNotice(false, Objects.requireNonNull(plan.message(), "message"),
            before == null ? Map.of() : numbers(before));
    }

    /** The notice for an item that could not be changed when the slot crystal was to be used. Nothing was taken. */
    public static SlotCrystalNotice unchanged() {
        return new SlotCrystalNotice(false, UNCHANGED, Map.of());
    }

    /** The notice for a slot crystal that was not used because the player has an exchange in flight. */
    public static SlotCrystalNotice busy() {
        return new SlotCrystalNotice(false, BUSY, Map.of());
    }

    /** The notice for a try that failed before anything was taken. */
    public static SlotCrystalNotice error() {
        return new SlotCrystalNotice(false, Refusal.Reason.ERROR.key(), Map.of());
    }

    private static Map<String, String> numbers(SlotLimit limit) {
        return Map.of("limit", Integer.toString(limit.limit()), "max", Integer.toString(limit.maximum()));
    }
}
