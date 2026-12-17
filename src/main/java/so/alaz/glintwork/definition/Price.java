package so.alaz.glintwork.definition;

/**
 * What the shop asks for one item.
 *
 * @param enabled whether the shop sells the item
 * @param cost the price, 0 or more; 0 gives the item for free
 * @param currency the id of the currency the price is in, one of {@link Categories#CURRENCIES}
 */
public record Price(boolean enabled, int cost, String currency) {
}
