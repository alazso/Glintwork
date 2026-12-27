package so.alaz.glintwork.definition;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.entity.EntityType;

/**
 * The item, block and entity types and tags of the running server. Needs a server; call it on the thread that loads
 * files. Tags are looked up by key, so a tag this server version lacks is reported as unknown.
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

    private final Set<String> entities = Registry.ENTITY_TYPE.keyStream().map(key -> key.getKey())
        .collect(Collectors.toUnmodifiableSet());

    @Override
    public Set<String> items() {
        return items;
    }

    @Override
    public Optional<Set<String>> tag(String name) {
        return tag(Tag.REGISTRY_ITEMS, name, Material.class);
    }

    @Override
    public Set<String> blocks() {
        return blocks;
    }

    @Override
    public Optional<Set<String>> blockTag(String name) {
        return tag(Tag.REGISTRY_BLOCKS, name, Material.class);
    }

    @Override
    public Set<String> entities() {
        return entities;
    }

    @Override
    public Optional<Set<String>> entityTag(String name) {
        return tag(Tag.REGISTRY_ENTITY_TYPES, name, EntityType.class);
    }

    private static <T extends Keyed> Optional<Set<String>> tag(String registry, String name, Class<T> type) {
        NamespacedKey key = NamespacedKey.fromString(name);
        Tag<T> tag = key == null ? null : Bukkit.getTag(registry, key, type);
        return Optional.ofNullable(tag).map(found -> found.getValues().stream()
            .map(value -> value.getKey().getKey()).collect(Collectors.toUnmodifiableSet()));
    }

    /** The id of {@code material} as {@link MaterialSource} writes it. */
    public static String id(Material material) {
        return material.getKey().getKey();
    }
}
