package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;

/** Enchantments, item groups, the policy and items for the tests of the blacksmith. */
public final class BlacksmithFixtures {

    /** A player without any permission. */
    public static final Applicant STEVE = Applicant.of("Steve", permission -> false);
    /** The prices of the tests: 3 for each level, 10 for each enchantment gained, in money. */
    public static final BlacksmithSettings PRICES = new BlacksmithSettings("money", 3, 10);
    /**
     * Viper, rekt and blindness for swords, wither for swords that excludes viper, a switched off enchantment
     * and venom for bows.
     */
    public static final EnchantmentRegistry ENCHANTMENTS = EnchantmentRegistry.of(List.of(
        definition("viper", true, 3, "sword"), definition("wither", true, 3, "sword", "viper"),
        definition("rekt", true, 3, "sword"), definition("blindness", true, 2, "sword"),
        definition("off", false, 1, "sword"), definition("venom", true, 5, "bow")));

    private BlacksmithFixtures() {
    }

    private static EnchantmentDefinition definition(String id, boolean enabled, int max, String group,
                                                    String... conflicts) {
        return new EnchantmentDefinition(id, enabled, max, Set.of(group), Set.of(), Set.of("common"),
            Set.of(conflicts), List.of(), List.of(), null);
    }

    /** The groups {@code sword} of the iron sword and {@code bow} of the bow. */
    public static ItemGroups groups() {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString("groups:\n  sword: {materials: [iron_sword]}\n  bow: {materials: [bow]}\n");
            Set<String> items = Set.of("iron_sword", "bow", "dirt", "book");
            return ItemGroups.read(yaml, "groups.yml", new MaterialSource() {
                @Override
                public Set<String> items() {
                    return items;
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
            });
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** The policy over {@link #ENCHANTMENTS} and {@link #groups} with the rules {@code settings} gives. */
    public static Eligibility eligibility(Supplier<EnchantSettings> settings) {
        ItemGroups groups = groups();
        return new Eligibility(() -> ENCHANTMENTS, () -> groups, settings, line -> { });
    }

    /** The rules of a player without any permission, with a limit of {@code limit} enchantments. */
    public static BlacksmithPlan.Rules rules(int limit) {
        return new BlacksmithPlan.Rules(eligibility(() -> new EnchantSettings(limit, limit, false, false, false)),
            ENCHANTMENTS, PRICES, STEVE, true);
    }

    /** A state with the enchantments of {@code idsAndLevels}, an id followed by its level, in their order. */
    public static ItemState state(Object... idsAndLevels) {
        Map<String, Integer> levels = new LinkedHashMap<>();
        for (int index = 0; index < idsAndLevels.length; index += 2) {
            levels.put((String) idsAndLevels[index], (Integer) idsAndLevels[index + 1]);
        }
        return new ItemState(levels, 0, false, false);
    }

    /** A single iron sword with {@code state}. */
    public static BlacksmithPlan.Piece sword(ItemState state) {
        return new BlacksmithPlan.Piece(null, false, true, state, "iron_sword", 0, 1, false);
    }

    /** A single enchantment book. */
    public static BlacksmithPlan.Piece book(@Nullable Book book) {
        return new BlacksmithPlan.Piece(book, false, true, ItemState.EMPTY, "book", 0, 1, false);
    }

    /** A stack of {@code amount} equal enchantment books. */
    public static BlacksmithPlan.Piece books(@Nullable Book book, int amount) {
        return new BlacksmithPlan.Piece(book, false, true, ItemState.EMPTY, "book", 0, amount, false);
    }
}
