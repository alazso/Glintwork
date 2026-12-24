package so.alaz.glintwork.hook.bukkit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.enchanter.KitServer;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemView;
import so.alaz.taffy.platform.ItemSource;

/**
 * The {@link KitServer} of the running server: its item types, its enchantment and trim registries, the item flags
 * of the API and the server's reading of an item text. Needs a server, from the enable of the plugin on. Every
 * lookup reads registries and item data only, so it may be asked from any thread.
 */
public final class BukkitKitServer {

    private BukkitKitServer() {
    }

    /**
     * @param items reads whether the item of an item text holds Glintwork enchantment data
     */
    public static KitServer of(ItemAccess items) {
        Set<String> flags = Arrays.stream(ItemFlag.values()).map(flag -> flag.name().toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());
        return new KitServer(BukkitKitServer::material, key -> has(RegistryKey.ENCHANTMENT, key),
            key -> has(RegistryKey.TRIM_MATERIAL, key), key -> has(RegistryKey.TRIM_PATTERN, key), flags,
            text -> item(items, text));
    }

    /**
     * Whether the server has the banner pattern {@code key}, such as {@code minecraft:creeper}. Reads the registry
     * only, so it may be asked from any thread.
     */
    public static boolean bannerPattern(String key) {
        return has(RegistryKey.BANNER_PATTERN, key);
    }

    private static Optional<KitServer.ItemType> material(String id) {
        Material material = Material.getMaterial(id.toUpperCase(Locale.ROOT));
        return material == null || material.isLegacy() || !material.isItem() || material.isAir() ? Optional.empty()
            : Optional.of(new KitServer.ItemType(id, material.getMaxStackSize(), material.getMaxDurability()));
    }

    private static <T extends Keyed> boolean has(RegistryKey<T> registry, String text) {
        NamespacedKey key = NamespacedKey.fromString(text);
        return key != null && RegistryAccess.registryAccess().getRegistry(registry).get(key) != null;
    }

    private static KitServer.ItemText item(ItemAccess items, String text) {
        ItemSource.Lookup lookup = ItemSource.vanilla().lookup(text);
        ItemStack stack = lookup.item();
        if (stack != null) {
            Integer durability = stack.getData(DataComponentTypes.MAX_DAMAGE);
            return KitServer.ItemText.found(new KitServer.ItemType(stack.getType().getKey().getKey(),
                Math.max(1, stack.getMaxStackSize()), durability == null ? 0 : Math.max(0, durability)),
                items.view(stack).source() != ItemView.Source.NONE);
        }
        ItemSource.Miss miss = lookup.miss();
        if (miss == ItemSource.Miss.UNKNOWN_ID) {
            return KitServer.ItemText.refused("names no item of this server");
        }
        if (miss == ItemSource.Miss.INVALID) {
            String detail = lookup.detail() == null ? "" : lookup.detail().lines().findFirst().orElse("").strip();
            detail = detail.endsWith(".") ? detail.substring(0, detail.length() - 1) : detail;
            return KitServer.ItemText.refused("the server does not read as an item"
                + (detail.isEmpty() ? "" : ": " + detail));
        }
        return KitServer.ItemText.refused("is not an item as the give command writes it, such as minecraft:potion");
    }
}
