package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.config.LoreSettings;

/**
 * Writes the enchantment lines and the glint of an item. The place of the lines is kept under
 * {@code glintwork:lore}, and {@code glintwork:glint} marks a glint this class set.
 */
public final class ItemPresenter implements Presentation {

    private static final NamespacedKey LORE = new NamespacedKey(ItemData.NAMESPACE, "lore");
    private static final NamespacedKey GLINT = new NamespacedKey(ItemData.NAMESPACE, "glint");

    private final LoreLines lines;
    private final Supplier<LoreSettings> settings;

    /**
     * @param lines makes the lines
     * @param settings gives the lore settings in effect
     */
    public ItemPresenter(LoreLines lines, Supplier<LoreSettings> settings) {
        this.lines = lines;
        this.settings = settings;
    }

    @Override
    public void clear(ItemStack item, ItemState shown) {
        LoreBlock.Marker marker = LoreBlock.Marker.of(
            item.getPersistentDataContainer().get(LORE, PersistentDataType.INTEGER_ARRAY));
        List<Component> existing = item.lore() == null ? List.of() : item.lore();
        if (marker != null && LoreBlock.place(existing, marker, List.of(), true).lore().size() == existing.size()) {
            List<String> own = lines.render(shown).stream().map(ItemPresenter::plain).toList();
            List<Component> kept = existing.stream().filter(line -> !own.contains(plain(line))).toList();
            item.lore(kept.isEmpty() ? null : kept);
        }
        present(item, ItemState.EMPTY);
    }

    private static String plain(Component line) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(line);
    }

    @Override
    public void present(ItemStack item, ItemState state) {
        LoreSettings lore = settings.get();
        LoreBlock.Marker marker = LoreBlock.Marker.of(
            item.getPersistentDataContainer().get(LORE, PersistentDataType.INTEGER_ARRAY));
        List<Component> existing = item.lore() == null ? List.of() : item.lore();
        LoreBlock.Placed placed = LoreBlock.place(existing, marker, lines.render(state), lore.top());
        if (!placed.lore().equals(existing)) {
            item.lore(placed.lore().isEmpty() ? null : placed.lore());
        }

        boolean marked = item.getPersistentDataContainer().has(GLINT);
        boolean wanted = lore.glint() && !state.enchants().isEmpty();
        boolean set = wanted && !marked && !item.isDataOverridden(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        if (set) {
            item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        } else if (marked && !wanted) {
            item.resetData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        }
        boolean keepMark = wanted && (marked || set);
        item.editPersistentDataContainer(data -> {
            if (placed.marker() == null) {
                data.remove(LORE);
            } else {
                data.set(LORE, PersistentDataType.INTEGER_ARRAY, placed.marker().toArray());
            }
            if (keepMark) {
                data.set(GLINT, PersistentDataType.BYTE, (byte) 1);
            } else {
                data.remove(GLINT);
            }
        });
    }
}
