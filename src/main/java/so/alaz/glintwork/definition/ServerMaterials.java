package so.alaz.glintwork.definition;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;

/**
 * The item and block types and tags of the running server. Needs a server; call it on the thread that loads files.
 * Tags are looked up by key, so a tag this server version lacks is reported as unknown.
 */
public final class ServerMaterials implements MaterialSource {

    private final Set<String> items = Arrays.stream(Material.values())
        .filter(material -> !material.isLegacy() && material.isItem() && !material.isAir())
        .map(ServerMaterials::id)
        .collect(Collectors.toUnmodifiableSet());

    private final Set<String> blocks = Arrays.stream(Material.values())
        .filter(material -> !material.isLegacy() && material.isBlock() && !material.isAir())
        .map(ServerMaterials::id)
        .collect(Collectors.toUnmodifiableSet());

    @Override
    public Set<String> items() {
        return items;
    }

    @Override
    public Optional<Set<String>> tag(String name) {
        return tag(Tag.REGISTRY_ITEMS, name);
    }

    @Override
    public Set<String> blocks() {
        return blocks;
    }

    @Override
    public Optional<Set<String>> blockTag(String name) {
        return tag(Tag.REGISTRY_BLOCKS, name);
    }

    private static Optional<Set<String>> tag(String registry, String name) {
        NamespacedKey key = NamespacedKey.fromString(name);
        Tag<Material> tag = key == null ? null : Bukkit.getTag(registry, key, Material.class);
        return Optional.ofNullable(tag)
            .map(found -> found.getValues().stream().map(ServerMaterials::id).collect(Collectors.toUnmodifiableSet()));
    }

    /** The id of {@code material} as {@link MaterialSource} writes it. */
    public static String id(Material material) {
        return material.getKey().getKey();
    }
}
