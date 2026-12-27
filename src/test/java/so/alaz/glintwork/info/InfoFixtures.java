package so.alaz.glintwork.info;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.taffy.config.StrictYaml;

/** Definitions, groups and categories the tests of this package share. */
final class InfoFixtures {

    static final MaterialSource MATERIALS = new MaterialSource() {
        @Override
        public Set<String> items() {
            return Arrays.stream(Material.values()).map(Material::name).filter(name -> !name.startsWith("LEGACY_"))
                .map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        }

        @Override
        public Optional<Set<String>> tag(String name) {
            return Optional.empty();
        }

        @Override
        public Set<String> blocks() {
            return Set.of();
        }

        @Override
        public Optional<Set<String>> blockTag(String name) {
            return Optional.empty();
        }

        @Override
        public Set<String> entities() {
            return Set.of();
        }

        @Override
        public Optional<Set<String>> entityTag(String name) {
            return Optional.empty();
        }
    };

    private InfoFixtures() {
    }

    static ItemGroups groups() throws Exception {
        YamlConfiguration yaml = StrictYaml.parse("""
            groups:
              sword: {materials: [iron_sword]}
              axe: {materials: [iron_axe]}
              boots: {materials: [iron_boots]}
            """, "groups.yml");
        return ItemGroups.read(yaml, "groups.yml", MATERIALS);
    }

    static Categories categories() throws Exception {
        return Categories.read(StrictYaml.parse("""
            categories:
              common: {rarity: 1, cost: 1, currency: xp_levels, success: 50, destroy: 5, levels: 1, color: gray}
              rare: {rarity: 2, cost: 2, currency: xp_levels, success: 50, destroy: 5, levels: 1, color: aqua}
            """, "categories.yml"), "categories.yml");
    }

    static TriggerBinding trigger(String trigger, Scaled chance) {
        return new TriggerBinding(trigger, chance, Duration.ZERO, false, false, Options.NONE, List.of(), List.of());
    }

    static EnchantmentDefinition definition(String id, boolean enabled, int maxLevel, Set<String> groups,
                                            Set<String> categories, Set<String> conflicts,
                                            List<TriggerBinding> triggers) {
        return new EnchantmentDefinition(id, enabled, maxLevel, groups, Set.of(), categories, conflicts, triggers,
            List.of(), null);
    }

    static EnchantmentDefinition definition(String id, boolean enabled, Set<String> groups) {
        return definition(id, enabled, 1, groups, Set.of("common"), Set.of(), List.of());
    }
}
