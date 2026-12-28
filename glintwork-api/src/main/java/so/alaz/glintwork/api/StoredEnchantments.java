package so.alaz.glintwork.api;

import java.util.List;

/** The Glintwork enchantments one item stores, read at one moment. Implemented by Glintwork. */
public interface StoredEnchantments {

    /** Each enchantment the item stores, in the order the item holds them. */
    List<StoredEnchantment> all();

    /** The level of {@code id} on the item, or 0 when the item does not store it. */
    int level(String id);

    /** Whether the item stores {@code id}. */
    default boolean has(String id) {
        return level(id) > 0;
    }

    /** Where Glintwork read the enchantments from. */
    ItemSource source();
}
