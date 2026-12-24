package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentRegistry;

/** What the shop sells besides the books of the categories, as the files in effect at one moment say. Immutable. */
public final class ShopOffers {

    private final List<Entry> entries;

    /**
     * One item for sale.
     *
     * @param offer the item and its price
     * @param available whether a click buys it: {@code false} only for the lost book of a category without an
     *     enabled enchantment
     */
    public record Entry(ShopOffer offer, boolean available) {
    }

    private ShopOffers(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    /**
     * The items for sale: one lost book for each category, in the order of {@code categories.yml}, then the other
     * items in the order of {@link ShopItem}. An item that is switched off is left out.
     */
    public static ShopOffers of(Categories categories, EnchantmentRegistry enchantments, ShopSettings settings) {
        List<Entry> entries = new ArrayList<>();
        for (Category category : categories.all()) {
            String id = category.id();
            categories.lostBook(id).filter(price -> price.enabled()).ifPresent(price -> entries.add(new Entry(
                new ShopOffer(ShopItem.LOST_BOOK, id, 0, price), !ShopDraw.pool(enchantments, id).isEmpty())));
        }
        for (ShopItem item : ShopItem.CONFIGURED) {
            ShopItemSettings sold = settings.items().get(item);
            if (sold != null && sold.price().enabled()) {
                entries.add(new Entry(new ShopOffer(item, "", sold.percent(), sold.price()), true));
            }
        }
        return new ShopOffers(entries);
    }

    /**
     * {@link #of(Categories, EnchantmentRegistry, ShopSettings)} while {@code chances} holds. Otherwise each item
     * that {@link ShopItem#needsChances needs book chances} is left out as well.
     *
     * @param chances whether books have percents
     */
    public static ShopOffers of(Categories categories, EnchantmentRegistry enchantments, ShopSettings settings,
                                boolean chances) {
        ShopOffers all = of(categories, enchantments, settings);
        return chances ? all
            : new ShopOffers(all.entries.stream().filter(entry -> !entry.offer().item().needsChances()).toList());
    }

    /** The items the shop button {@code group} sells, in order. */
    public List<Entry> group(String group) {
        return entries.stream().filter(entry -> entry.offer().item().group().equals(group)).toList();
    }

    /** The item for sale that is the item of {@code shown}, of the same category, at its price now. */
    public Optional<Entry> current(ShopOffer shown) {
        return entries.stream().filter(entry -> entry.offer().item() == shown.item()
            && entry.offer().category().equals(shown.category())).findFirst();
    }
}
