package so.alaz.glintwork.info;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;

/**
 * The enabled enchantments of one snapshot, by item group. An enchantment is listed once under each group its file
 * names and under each group those include in {@code groups.yml}, directly or through other groups, since it goes
 * on the items of those as well. A disabled enchantment is listed nowhere. Immutable.
 */
public final class InfoIndex {

    private final List<EnchantmentDefinition> enabled;
    private final Map<String, List<EnchantmentDefinition>> byGroup;

    private InfoIndex(List<EnchantmentDefinition> enabled, Map<String, List<EnchantmentDefinition>> byGroup) {
        this.enabled = enabled;
        this.byGroup = byGroup;
    }

    /**
     * The index of {@code registry}. The groups come in the order of {@code groups}, followed by any group a file
     * names that {@code groups} lacks, in the order of their ids. A group that lists no enabled enchantment is left
     * out.
     */
    public static InfoIndex of(ItemGroups groups, EnchantmentRegistry registry) {
        List<EnchantmentDefinition> enabled = registry.all().stream().filter(EnchantmentDefinition::enabled).toList();
        Map<String, List<EnchantmentDefinition>> byGroup = new LinkedHashMap<>();
        groups.ids().forEach(group -> byGroup.put(group, new ArrayList<>()));
        TreeSet<String> others = new TreeSet<>();
        enabled.forEach(definition -> definition.groups().stream().filter(group -> !byGroup.containsKey(group))
            .forEach(others::add));
        others.forEach(group -> byGroup.put(group, new ArrayList<>()));
        for (EnchantmentDefinition definition : enabled) {
            Set<String> shownUnder = new LinkedHashSet<>();
            for (String group : definition.groups()) {
                shownUnder.add(group);
                shownUnder.addAll(groups.included(group));
            }
            shownUnder.forEach(group -> byGroup.get(group).add(definition));
        }
        Map<String, List<EnchantmentDefinition>> listed = new LinkedHashMap<>();
        byGroup.forEach((group, members) -> {
            if (!members.isEmpty()) {
                listed.put(group, List.copyOf(members));
            }
        });
        return new InfoIndex(enabled, Collections.unmodifiableMap(listed));
    }

    /** The ids of the groups that list an enabled enchantment, in the order {@link #of} gives. */
    public List<String> groups() {
        return List.copyOf(byGroup.keySet());
    }

    /**
     * The enabled enchantments listed under {@code group}, in the order of their ids; empty for a group that lists
     * none.
     */
    public List<EnchantmentDefinition> under(String group) {
        return byGroup.getOrDefault(group, List.of());
    }

    /** Every enabled enchantment, in the order of the ids. */
    public List<EnchantmentDefinition> enabled() {
        return enabled;
    }
}
