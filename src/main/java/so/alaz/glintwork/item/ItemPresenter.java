package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.config.LoreSettings;

/**
 * Writes the enchantment lines and the glint of an item. The place of the lines is kept under
 * {@code glintwork:lore}, and {@code glintwork:glint} marks a glint this class set. The plain text of the count
 * suffix a transmog scroll appended to the name is kept under {@code glintwork:suffix}, and
 * {@code glintwork:suffix_own} marks a suffix that follows the item's own name. Once an item holds the suffix,
 * {@link #recount} keeps its number in step with the enchantments of the item.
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
    public boolean arrange(ItemStack item, ItemState state) {
        Transmog.Shown before = shown(item);
        Component own = own(item);
        Transmog.Shown after = Transmog.arrange(before, lines.render(state), settings.get().top(), own, count(state),
            lines.anyCount());
        if (after == null) {
            return false;
        }
        if (Transmog.arranged(before, after, own)) {
            if (!Objects.equals(before.suffix(), after.suffix())) {
                name(item, before, after);
            }
            return false;
        }
        item.lore(after.lore().isEmpty() ? null : after.lore());
        LoreBlock.Marker marker = after.marker();
        item.editPersistentDataContainer(container -> {
            if (marker == null) {
                container.remove(LORE);
            } else {
                container.set(LORE, PersistentDataType.INTEGER_ARRAY, marker.toArray());
            }
        });
        name(item, before, after);
        return true;
    }

    @Override
    public void recount(ItemStack item, ItemState state) {
        Transmog.Shown before = shown(item);
        if (before.suffix() == null) {
            return;
        }
        Transmog.Shown after = Transmog.follow(before, own(item), count(state), lines.anyCount());
        if (!Objects.equals(before.name(), after.name()) || !Objects.equals(before.suffix(), after.suffix())) {
            name(item, before, after);
        }
    }

    @Override
    public LoreBlock.@Nullable Marker marker(ItemStack item) {
        return LoreBlock.Marker.of(item.getPersistentDataContainer().get(LORE, PersistentDataType.INTEGER_ARRAY));
    }

    @Override
    public boolean edited(ItemStack item) {
        return Transmog.edited(shown(item));
    }

    private Transmog.Shown shown(ItemStack item) {
        PersistentDataContainerView data = item.getPersistentDataContainer();
        String text = data.get(ItemData.SUFFIX, PersistentDataType.STRING);
        return new Transmog.Shown(item.lore() == null ? List.of() : item.lore(),
            LoreBlock.Marker.of(data.get(LORE, PersistentDataType.INTEGER_ARRAY)),
            item.hasData(DataComponentTypes.CUSTOM_NAME) ? item.getData(DataComponentTypes.CUSTOM_NAME) : null,
            text == null ? null : new Transmog.Suffix(text, data.has(ItemData.SUFFIX_OWN)));
    }

    private static Component own(ItemStack item) {
        return Objects.requireNonNullElseGet(item.getData(DataComponentTypes.ITEM_NAME),
            () -> Component.translatable(item)).decoration(TextDecoration.ITALIC, false);
    }

    private @Nullable Component count(ItemState state) {
        int count = state.enchants().size();
        return count == 0 ? null : lines.count(count);
    }

    /** Writes the custom name of {@code after} when it differs from that of {@code before}, and its suffix. */
    private static void name(ItemStack item, Transmog.Shown before, Transmog.Shown after) {
        Component name = after.name();
        if (!Objects.equals(name, before.name())) {
            if (name == null) {
                item.resetData(DataComponentTypes.CUSTOM_NAME);
            } else {
                item.setData(DataComponentTypes.CUSTOM_NAME, name);
            }
        }
        Transmog.Suffix suffix = after.suffix();
        item.editPersistentDataContainer(container -> {
            if (suffix == null) {
                container.remove(ItemData.SUFFIX);
                container.remove(ItemData.SUFFIX_OWN);
            } else {
                container.set(ItemData.SUFFIX, PersistentDataType.STRING, suffix.text());
                if (suffix.own()) {
                    container.set(ItemData.SUFFIX_OWN, PersistentDataType.BYTE, (byte) 1);
                } else {
                    container.remove(ItemData.SUFFIX_OWN);
                }
            }
        });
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
