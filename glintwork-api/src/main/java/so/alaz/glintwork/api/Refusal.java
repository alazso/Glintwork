package so.alaz.glintwork.api;

/** A rule of Glintwork that refuses an enchantment on an item. */
public enum Refusal {
    /** No file defines the enchantment. */
    UNKNOWN,
    /** The enchantment is switched off. */
    DISABLED,
    /** The item is in none of the item groups of the enchantment. */
    ITEM,
    /** An enchantment the item stores and this one cannot share an item. */
    CONFLICT,
    /** The level is below 1 or above the highest level of the enchantment. */
    LEVEL,
    /** The item stores as many enchantments as it may, and this one is new on it. */
    LIMIT,
    /** The applicant lacks {@code glintwork.enchant.<id>} while {@code enchanting.require-permission} is on. */
    PERMISSION
}
