package so.alaz.glintwork.ce;

import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.definition.TestMaterials;

/** The materials of {@link TestMaterials}, where some item types are no block types. */
final class TestBlocks implements MaterialSource {

    private final TestMaterials all = new TestMaterials();
    private final Set<String> blocks;

    /** @param items the item types that are no block types, besides {@code nether_brick} and {@code diamond_sword} */
    TestBlocks(String... items) {
        Set<String> blocks = new TreeSet<>(all.items());
        blocks.removeAll(Set.of("nether_brick", "diamond_sword"));
        blocks.removeAll(Set.of(items));
        this.blocks = Set.copyOf(blocks);
    }

    @Override
    public Set<String> items() {
        return all.items();
    }

    @Override
    public Optional<Set<String>> tag(String name) {
        return all.tag(name);
    }

    @Override
    public Set<String> blocks() {
        return blocks;
    }

    @Override
    public Optional<Set<String>> blockTag(String name) {
        return all.blockTag(name);
    }

    @Override
    public Set<String> entities() {
        return all.entities();
    }

    @Override
    public Optional<Set<String>> entityTag(String name) {
        return all.entityTag(name);
    }
}
