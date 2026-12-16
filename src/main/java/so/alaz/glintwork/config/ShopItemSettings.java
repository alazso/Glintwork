package so.alaz.glintwork.config;

import so.alaz.glintwork.definition.Price;

/**
 * What the shop asks for one item of {@code shop.items} and what it sells.
 *
 * @param price the price of one item
 * @param percent the percent of a dust, 1 to 100, or 0 for an item that holds no percent
 */
public record ShopItemSettings(Price price, int percent) {
}
