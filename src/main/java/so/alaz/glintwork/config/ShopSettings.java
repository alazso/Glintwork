package so.alaz.glintwork.config;

import java.util.EnumMap;
import java.util.Map;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Price;

/**
 * The settings of the shop.
 *
 * @param enchantingTable whether a right click on an enchanting table opens the shop in place of the table
 * @param items the price of each item of {@link ShopItem#CONFIGURED}
 */
public record ShopSettings(boolean enchantingTable, Map<ShopItem, ShopItemSettings> items) {

    /** The settings of the shipped {@code config.yml}. */
    public static final ShopSettings DEFAULTS = new ShopSettings(false, defaults());

    /** Copies the items. */
    public ShopSettings {
        items = Map.copyOf(items);
    }

    private static Map<ShopItem, ShopItemSettings> defaults() {
        Map<ShopItem, ShopItemSettings> items = new EnumMap<>(ShopItem.class);
        items.put(ShopItem.SUCCESS_DUST, levels(15, ShopItem.SUCCESS_DUST.percent()));
        items.put(ShopItem.DESTROY_DUST, levels(15, ShopItem.DESTROY_DUST.percent()));
        items.put(ShopItem.MYSTERY_DUST, levels(10, ShopItem.MYSTERY_DUST.percent()));
        items.put(ShopItem.WHITE_SCROLL, levels(30, 0));
        items.put(ShopItem.BLACK_SCROLL, levels(30, 0));
        items.put(ShopItem.TRANSMOG_SCROLL, levels(5, 0));
        items.put(ShopItem.SLOT_CRYSTAL, levels(50, 0));
        items.put(ShopItem.PROTECTION_CRYSTAL, levels(40, 0));
        items.put(ShopItem.SCRAMBLER, levels(25, 0));
        return items;
    }

    private static ShopItemSettings levels(int cost, int percent) {
        return new ShopItemSettings(new Price(true, cost, Categories.XP_LEVELS), percent);
    }
}
