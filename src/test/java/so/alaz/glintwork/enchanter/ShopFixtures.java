package so.alaz.glintwork.enchanter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.StrictYaml;

/** Categories, enchantments and scripted random sources for the tests of the shop. */
public final class ShopFixtures {

    private ShopFixtures() {
    }

    /** The categories of a {@code categories.yml} with this text. */
    public static Categories categories(String yaml) {
        try {
            return Categories.read(StrictYaml.parse(yaml, "categories.yml"), "categories.yml");
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** The categories of the shipped {@code categories.yml}. */
    public static Categories shipped() {
        try {
            return categories(Files.readString(Path.of("src/main/resources/categories.yml")));
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** The text of one category entry, indented for the {@code categories} group. */
    public static String entry(String id, int cost, String currency, String success, String destroy, String levels) {
        return "  " + id + ":\n    rarity: 1\n    cost: " + cost + "\n    currency: " + currency + "\n    success: "
            + success + "\n    destroy: " + destroy + "\n    levels: " + levels + "\n";
    }

    /** The category {@code id} of the categories made of {@code entries}. */
    public static Category category(String id, String... entries) {
        return categories("categories:\n" + String.join("", entries)).find(id).orElseThrow();
    }

    /** An enchantment for swords that the categories {@code categories} offer. */
    public static EnchantmentDefinition enchantment(String id, boolean enabled, int maxLevel, String... categories) {
        return new EnchantmentDefinition(id, enabled, maxLevel, Set.of("sword"), Set.of(), Set.of(categories),
            Set.of(), List.of(), List.of(), null);
    }

    /** A snapshot of {@code definitions}. */
    public static EnchantmentRegistry registry(EnchantmentDefinition... definitions) {
        return EnchantmentRegistry.of(List.of(definitions));
    }

    /** A random source whose bounded draws are {@code draws}, in order. A draw at or above its bound fails. */
    public static RandomGenerator scripted(Integer... draws) {
        Deque<Integer> left = new ArrayDeque<>(Arrays.asList(draws));
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new IllegalStateException("only bounded draws are scripted");
            }

            @Override
            public int nextInt(int bound) {
                int draw = left.remove();
                if (draw >= bound) {
                    throw new IllegalStateException("the draw " + draw + " is not under the bound " + bound);
                }
                return draw;
            }
        };
    }

    /** A random source whose every bounded draw is the greatest one. */
    public static RandomGenerator highest() {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new IllegalStateException("only bounded draws are answered");
            }

            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        };
    }
}
