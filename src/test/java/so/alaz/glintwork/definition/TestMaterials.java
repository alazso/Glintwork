package so.alaz.glintwork.definition;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Material;

/** The item names of the Paper API on the test classpath, with two item tags. */
final class TestMaterials implements MaterialSource {

    private static final Set<String> ITEMS = Arrays.stream(Material.values())
        .map(Material::name)
        .filter(name -> !name.startsWith("LEGACY_"))
        .map(name -> name.toLowerCase(Locale.ROOT))
        .collect(Collectors.toUnmodifiableSet());

    private static final Map<String, Set<String>> TAGS = Map.of(
        "swords", Set.of("wooden_sword", "stone_sword", "iron_sword", "golden_sword", "diamond_sword",
            "netherite_sword"),
        "empty", Set.of());

    @Override
    public Set<String> items() {
        return ITEMS;
    }

    @Override
    public Optional<Set<String>> tag(String name) {
        return Optional.ofNullable(TAGS.get(name));
    }
}
