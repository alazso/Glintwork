package so.alaz.glintwork.api;

import org.jspecify.annotations.Nullable;

/** One enchantment an item stores. Implemented by Glintwork. */
public interface StoredEnchantment {

    /** The id, such as {@code lifesteal}. */
    String id();

    /** The level, 1 or more. */
    int level();

    /** The enchantment as the files in effect define it, or {@code null} when no file defines {@link #id()}. */
    @Nullable EnchantmentInfo info();
}
