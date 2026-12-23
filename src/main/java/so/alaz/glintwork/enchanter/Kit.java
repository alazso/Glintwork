package so.alaz.glintwork.enchanter;

import java.time.Duration;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * One kit, as its file in the {@code kits} folder gives it. Immutable.
 *
 * @param id the file name without {@code .yml}
 * @param enabled whether the kit is shown, claimed and given
 * @param order where the kit stands in the kit menu, lower numbers first
 * @param cooldown how long a player waits between two claims, zero for no wait
 * @param autoEquip whether a claim puts armor pieces on the player where that armor slot is empty
 * @param icon the item of the kit in the menu
 * @param items what a claim gives, in file order
 * @param previewItems what the preview shows after the items and a claim never gives
 * @param commands the commands a claim runs from the console, each without a leading slash
 * @param setAside what {@code bypass-policy} sets aside on the items of this kit, one phrase for each rule and
 *     enchantment with the number of items, such as {@code the highest level of hulk on 4 items}; empty when it
 *     sets nothing aside
 */
public record Kit(String id, boolean enabled, int order, Duration cooldown, boolean autoEquip, Icon icon,
                  List<KitItem> items, List<KitItem> previewItems, List<String> commands, List<String> setAside) {

    /** The inventory slots a claim can fill. */
    public static final int STORAGE = 36;

    /** The order of the kit menu: by {@link #order()}, then by id. */
    public static final Comparator<Kit> MENU_ORDER = Comparator.comparingInt(Kit::order).thenComparing(Kit::id);

    /**
     * The item of a kit in the menu.
     *
     * @param material the id of the item type, such as {@code chest}
     * @param glow whether the item glints
     * @param itemModel the item model as {@code namespace:key}, or {@code null}
     * @param customModelData the floats of the custom model data
     */
    public record Icon(String material, boolean glow, @Nullable String itemModel, List<Float> customModelData) {

        /** Copies the list. */
        public Icon {
            Objects.requireNonNull(material, "material");
            customModelData = List.copyOf(customModelData);
        }
    }

    /** Copies the lists. */
    public Kit {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(cooldown, "cooldown");
        Objects.requireNonNull(icon, "icon");
        items = List.copyOf(items);
        previewItems = List.copyOf(previewItems);
        commands = List.copyOf(commands);
        setAside = List.copyOf(setAside);
    }

    /**
     * The inventory slots a claim needs when the player holds nothing the items stack onto. With
     * {@link #autoEquip()}, the first single piece for each armor slot counts for none.
     */
    public int slots() {
        Set<KitItem.Armor> worn = EnumSet.noneOf(KitItem.Armor.class);
        int slots = 0;
        for (KitItem item : items) {
            if (autoEquip && item.armor().filter(worn::add).isPresent()) {
                continue;
            }
            slots += item.stacks();
        }
        return slots;
    }
}
