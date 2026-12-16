package so.alaz.glintwork.enchanter;

import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.definition.Price;

/**
 * One item the shop sells besides the books of the categories, as a button showed it. Two offers are equal when
 * the button would sell the same item for the same price.
 *
 * @param item what the button sells
 * @param category the id of the category of a lost book, or empty for any other item
 * @param percent the percent of a dust, or 0 for an item that holds no percent
 * @param price the price of one item
 */
public record ShopOffer(ShopItem item, String category, int percent, Price price) {
}
