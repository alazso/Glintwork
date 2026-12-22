package so.alaz.glintwork.info;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.engine.BuiltInTriggers;

/**
 * What players are told about one enchantment, read from one definition snapshot.
 *
 * @param id the id of the enchantment
 * @param maxLevel the highest level
 * @param groups the item groups its file names, in the order of {@code groups.yml}, then those it lacks by id
 * @param categories the categories that offer it, in the order of {@code categories.yml}
 * @param conflicts the ids that cannot share an item with it, whichever file lists the conflict, by id
 * @param chances the chance of each of its triggers, in file order, without an {@code interval} trigger whose
 *     chance is 100 at every level; empty for an enchantment without triggers
 * @param passive whether it gives something for as long as its item is worn or held, as its {@code passive} key
 *     or an {@code interval} trigger whose chance is 100 at every level says
 */
public record InfoDetail(String id, int maxLevel, List<String> groups, List<Category> categories,
                         List<String> conflicts, List<Chance> chances, boolean passive) {

    /**
     * The chance of one trigger at each level.
     *
     * @param trigger the id of the trigger
     * @param percents the chance in percent at level 1, 2 and so on up to the highest level
     */
    public record Chance(String trigger, List<Double> percents) {

        /** Copies the list. */
        public Chance {
            percents = List.copyOf(percents);
        }
    }

    /** Copies every list. */
    public InfoDetail {
        groups = List.copyOf(groups);
        categories = List.copyOf(categories);
        conflicts = List.copyOf(conflicts);
        chances = List.copyOf(chances);
    }

    /** The details of {@code definition}, with the conflicts {@code registry} knows in both directions. */
    public static InfoDetail of(EnchantmentDefinition definition, EnchantmentRegistry registry, ItemGroups groups,
                                Categories categories) {
        List<String> named = new ArrayList<>(groups.ids().stream()
            .filter(definition.groups()::contains).toList());
        new TreeSet<>(definition.groups()).stream().filter(group -> !named.contains(group)).forEach(named::add);
        List<Category> offering = categories.all().stream()
            .filter(category -> definition.categories().contains(category.id())).toList();
        List<Chance> chances = new ArrayList<>();
        boolean always = !definition.passives().isEmpty();
        for (TriggerBinding binding : definition.triggers()) {
            List<Double> percents = new ArrayList<>();
            for (int level = 1; level <= definition.maxLevel(); level++) {
                percents.add(binding.chance().at(level));
            }
            if (BuiltInTriggers.INTERVAL.equals(binding.trigger())
                && percents.stream().allMatch(percent -> percent >= 100)) {
                always = true;
            } else {
                chances.add(new Chance(binding.trigger(), percents));
            }
        }
        return new InfoDetail(definition.id(), definition.maxLevel(), named, offering,
            List.copyOf(new TreeSet<>(registry.conflictsOf(definition.id()))), chances, always);
    }
}
