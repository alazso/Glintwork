package so.alaz.glintwork.item;

import java.util.Map;

/**
 * Whether an enchantment may go on an item, and why not.
 *
 * @param reason why it may not, or {@link Reason#NONE}
 * @param bypassed whether the reason was set aside for an applicant with the bypass permission
 * @param details the values of the reason by the name the message uses, such as {@code other} for a conflict
 */
public record Verdict(Reason reason, boolean bypassed, Map<String, String> details) {

    /** Nothing stands in the way. */
    public static final Verdict ALLOWED = new Verdict(Reason.NONE, false, Map.of());

    /** Why an enchantment may not go on an item. */
    public enum Reason {
        /** Nothing stands in the way. */
        NONE,
        /** No enchantment has the id. */
        UNKNOWN,
        /** The enchantment is switched off. */
        DISABLED,
        /** The item belongs to none of the item groups of the enchantment. */
        ITEM,
        /** An enchantment on the item and this one exclude each other. */
        CONFLICT,
        /** The level is under 1 or above the highest level of the enchantment. */
        LEVEL,
        /** The item holds as many enchantments as it may. */
        LIMIT,
        /** The applicant lacks the permission for the enchantment. */
        PERMISSION
    }

    /** Copies the details. */
    public Verdict {
        details = Map.copyOf(details);
    }

    /** Whether the enchantment may go on the item, by the rules or by a bypass. */
    public boolean allowed() {
        return reason == Reason.NONE || bypassed;
    }

    /** The key of the message for the reason in the language file, such as {@code policy.conflict}. */
    public String messageKey() {
        return "policy." + reason.name().toLowerCase(java.util.Locale.ROOT);
    }
}
