package so.alaz.glintwork.definition;

import net.kyori.adventure.text.format.TextColor;

/**
 * One tier of enchantments, as {@code categories.yml} describes it.
 *
 * @param id the id definition files use
 * @param rarity the weight of the tier in an ordering, 0 or more; a higher number is rarer
 * @param cost what one book of the tier costs, 0 or more
 * @param currency the id of the currency the cost is in
 * @param success the range a book's success rate is drawn from, in percent
 * @param destroy the range a book's destroy rate is drawn from, in percent
 * @param levels the range a book's level is drawn from, before the maximum of the enchantment caps it
 * @param color the color of the tier's books and lore lines
 */
public record Category(
    String id,
    int rarity,
    int cost,
    String currency,
    IntRange success,
    IntRange destroy,
    IntRange levels,
    TextColor color) {

    /** The lang key of the display name. */
    public String nameKey() {
        return nameKey(id);
    }

    /** The lang key of the display name of the category {@code id}. */
    public static String nameKey(String id) {
        return "category." + id + ".name";
    }
}
