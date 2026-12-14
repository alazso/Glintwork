package so.alaz.glintwork.definition;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;

/** The item types and item tags of the running server. Needs a server; call it on the thread that loads files. */
public final class ServerMaterials implements MaterialSource {

    private final Set<String> items = Arrays.stream(Material.values())
        .filter(material -> !material.isLegacy() && material.isItem() && !material.isAir())
        .map(ServerMaterials::id)
        .collect(Collectors.toUnmodifiableSet());

    @Override
    public Set<String> items() {
        return items;
    }

    @Override
    public Optional<Set<String>> tag(String name) {
        NamespacedKey key = NamespacedKey.fromString(name);
        Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
        return Optional.ofNullable(tag)
            .map(found -> found.getValues().stream().map(ServerMaterials::id).collect(Collectors.toUnmodifiableSet()));
    }

    /** The id of {@code material} as {@link MaterialSource} writes it. */
    public static String id(Material material) {
        return material.getKey().getKey();
    }
}
