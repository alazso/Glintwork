package so.alaz.glintwork.drop.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.CampfireRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.SmokingRecipe;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class FurnaceRecipesTest {

    private final List<Recipe> recipes = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final FurnaceRecipes book = new FurnaceRecipes(() -> List.copyOf(recipes).iterator(),
        (source, error) -> errors.add(source + ": " + error.getMessage()));

    private static ItemStack stack(Material type) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        return stack;
    }

    /** A result whose every copy is a new stack that names it. */
    private static ItemStack result(String name) {
        ItemStack result = mock(ItemStack.class, name);
        when(result.clone()).thenAnswer(call -> mock(ItemStack.class, name + " copy"));
        return result;
    }

    private static <T extends CookingRecipe<T>> T recipe(Class<T> kind, String key, RecipeChoice choice,
                                                         ItemStack result) {
        T recipe = mock(kind);
        when(recipe.getKey()).thenReturn(new NamespacedKey("test", key));
        when(recipe.getInputChoice()).thenReturn(choice);
        when(recipe.getResult()).thenReturn(result);
        return recipe;
    }

    private static RecipeChoice.MaterialChoice materials(Material... types) {
        RecipeChoice.MaterialChoice choice = mock(RecipeChoice.MaterialChoice.class);
        when(choice.getChoices()).thenReturn(List.of(types));
        when(choice.test(any(ItemStack.class))).thenAnswer(call ->
            List.of(types).contains(call.<ItemStack>getArgument(0).getType()));
        return choice;
    }

    private static RecipeChoice.ExactChoice exact(ItemStack accepted) {
        RecipeChoice.ExactChoice choice = mock(RecipeChoice.ExactChoice.class);
        when(choice.getChoices()).thenReturn(List.of(accepted));
        when(choice.test(any(ItemStack.class))).thenAnswer(call -> call.getArgument(0) == accepted);
        return choice;
    }

    private static RecipeChoice other(Predicate<ItemStack> test) {
        RecipeChoice choice = mock(RecipeChoice.class);
        when(choice.test(any(ItemStack.class))).thenAnswer(call -> test.test(call.getArgument(0)));
        return choice;
    }

    private static String named(ItemStack stack) {
        return stack == null ? "none" : stack.toString();
    }

    @Test
    void onlyFurnaceRecipesCount() {
        ItemStack ingot = result("iron_ingot");
        recipes.add(recipe(BlastingRecipe.class, "blasting", materials(Material.RAW_IRON), ingot));
        recipes.add(recipe(SmokingRecipe.class, "smoking", materials(Material.RAW_IRON), ingot));
        recipes.add(recipe(CampfireRecipe.class, "campfire", materials(Material.RAW_IRON), ingot));
        book.rebuild();

        assertThat(book.result(stack(Material.RAW_IRON))).isNull();
        assertThat(book.size()).isZero();

        recipes.add(recipe(FurnaceRecipe.class, "furnace", materials(Material.RAW_IRON), ingot));
        book.rebuild();
        assertThat(named(book.result(stack(Material.RAW_IRON)))).isEqualTo("iron_ingot copy");
        assertThat(book.size()).isEqualTo(1);
    }

    @Test
    void theFirstRecipeInTheServersOrderThatAcceptsTheInputWins() {
        ItemStack special = stack(Material.RAW_IRON);
        ItemStack tagged = stack(Material.RAW_IRON);
        recipes.add(recipe(FurnaceRecipe.class, "exact", exact(special), result("exact")));
        recipes.add(recipe(FurnaceRecipe.class, "other", other(input -> input == tagged), result("other")));
        recipes.add(recipe(FurnaceRecipe.class, "material", materials(Material.RAW_IRON, Material.RAW_IRON),
            result("material")));
        recipes.add(recipe(FurnaceRecipe.class, "gold", materials(Material.RAW_GOLD), result("gold")));
        book.rebuild();

        assertThat(named(book.result(special))).isEqualTo("exact copy");
        assertThat(named(book.result(tagged))).isEqualTo("other copy");
        assertThat(named(book.result(stack(Material.RAW_IRON)))).isEqualTo("material copy");
        assertThat(named(book.result(stack(Material.RAW_GOLD)))).isEqualTo("gold copy");
        assertThat(book.result(stack(Material.COAL))).isNull();
        assertThat(book.size()).isEqualTo(4);
    }

    @Test
    void eachLookupGivesANewCopy() {
        recipes.add(recipe(FurnaceRecipe.class, "furnace", materials(Material.RAW_IRON), result("iron_ingot")));
        book.rebuild();

        assertThat(book.result(stack(Material.RAW_IRON))).isNotSameAs(book.result(stack(Material.RAW_IRON)));
    }

    @Test
    void aRecipeThatCannotBeReadIsSkippedAndReportedOnce() {
        FurnaceRecipe broken = mock(FurnaceRecipe.class);
        when(broken.getKey()).thenReturn(new NamespacedKey("test", "broken"));
        when(broken.getInputChoice()).thenThrow(new IllegalStateException("no input"));
        ItemStack empty = result("air");
        when(empty.isEmpty()).thenReturn(true);
        recipes.add(broken);
        recipes.add(recipe(FurnaceRecipe.class, "empty", materials(Material.RAW_COPPER), empty));
        recipes.add(recipe(FurnaceRecipe.class, "copper", materials(Material.RAW_COPPER), result("copper")));

        book.rebuild();
        book.rebuild();

        assertThat(errors).containsExactly("furnace recipe test:broken: no input");
        assertThat(named(book.result(stack(Material.RAW_COPPER)))).isEqualTo("copper copy");
        assertThat(book.size()).isEqualTo(1);
    }

    @Test
    void aChoiceThatThrowsAcceptsNothingAndIsReportedOnce() {
        recipes.add(recipe(FurnaceRecipe.class, "odd", other(input -> {
            throw new IllegalStateException("odd input");
        }), result("odd")));
        recipes.add(recipe(FurnaceRecipe.class, "iron", materials(Material.RAW_IRON), result("iron")));
        book.rebuild();

        assertThat(named(book.result(stack(Material.RAW_IRON)))).isEqualTo("iron copy");
        assertThat(named(book.result(stack(Material.RAW_IRON)))).isEqualTo("iron copy");
        assertThat(errors).containsExactly("furnace recipe test:odd: odd input");
    }

    @Test
    void aRebuildReplacesTheRecipesAndAnEmptyServerHasNone() {
        assertThat(book.result(stack(Material.RAW_IRON))).isNull();
        recipes.add(recipe(FurnaceRecipe.class, "furnace", materials(Material.RAW_IRON), result("iron_ingot")));
        book.rebuild();
        assertThat(book.result(stack(Material.RAW_IRON))).isNotNull();

        recipes.clear();
        book.rebuild();
        assertThat(book.result(stack(Material.RAW_IRON))).isNull();
        assertThat(book.size()).isZero();
    }

    /** An iterator over {@code items} whose {@code next} throws instead of giving each {@code null}. */
    private static Iterator<Recipe> failing(List<Recipe> items) {
        Iterator<Recipe> source = new ArrayList<>(items).iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return source.hasNext();
            }

            @Override
            public Recipe next() {
                Recipe next = source.next();
                if (next == null) {
                    throw new IllegalStateException("unreadable");
                }
                return next;
            }
        };
    }

    @Test
    void aRecipeTheIteratorCannotGiveIsSkipped() {
        List<Recipe> items = new ArrayList<>();
        items.add(null);
        items.add(recipe(FurnaceRecipe.class, "iron", materials(Material.RAW_IRON), result("iron")));
        FurnaceRecipes skipping = new FurnaceRecipes(() -> failing(items),
            (source, error) -> errors.add(source + ": " + error.getMessage()));
        skipping.rebuild();

        assertThat(errors).containsExactly("a recipe of the server: unreadable");
        assertThat(named(skipping.result(stack(Material.RAW_IRON)))).isEqualTo("iron copy");
        assertThat(skipping.size()).isEqualTo(1);
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void anIteratorThatKeepsFailingStopsTheRebuildWithTheRecipesReadSoFar() {
        Recipe iron = recipe(FurnaceRecipe.class, "iron", materials(Material.RAW_IRON), result("iron"));
        FurnaceRecipes stuck = new FurnaceRecipes(() -> new Iterator<>() {
            private boolean gave;

            @Override
            public boolean hasNext() {
                return true;
            }

            @Override
            public Recipe next() {
                if (gave) {
                    throw new IllegalStateException("changed while read");
                }
                gave = true;
                return iron;
            }
        }, (source, error) -> errors.add(source + ": " + error.getMessage()));
        stuck.rebuild();

        assertThat(errors).containsExactly("a recipe of the server: changed while read");
        assertThat(named(stuck.result(stack(Material.RAW_IRON)))).isEqualTo("iron copy");
        assertThat(stuck.size()).isEqualTo(1);
    }

    @Test
    void anIteratorThatCannotBeMadeOrAskedLeavesTheRecipesReadSoFar() {
        FurnaceRecipes none = new FurnaceRecipes(() -> {
            throw new IllegalStateException("no recipes");
        }, (source, error) -> errors.add(source + ": " + error.getMessage()));
        none.rebuild();
        assertThat(none.size()).isZero();

        Recipe iron = recipe(FurnaceRecipe.class, "iron", materials(Material.RAW_IRON), result("iron"));
        FurnaceRecipes asking = new FurnaceRecipes(() -> new Iterator<>() {
            private boolean gave;

            @Override
            public boolean hasNext() {
                if (gave) {
                    throw new IllegalStateException("cannot ask");
                }
                return true;
            }

            @Override
            public Recipe next() {
                gave = true;
                return iron;
            }
        }, (source, error) -> errors.add(source + ": " + error.getMessage()));
        asking.rebuild();

        assertThat(errors).containsExactly("the recipes of the server: no recipes",
            "the recipes of the server: cannot ask");
        assertThat(asking.size()).isEqualTo(1);
    }

    @Test
    void aRecipeWhoseChoicesCannotBeReadIsNotCounted() {
        RecipeChoice.MaterialChoice broken = mock(RecipeChoice.MaterialChoice.class);
        when(broken.getChoices()).thenThrow(new IllegalStateException("no choices"));
        recipes.add(recipe(FurnaceRecipe.class, "broken", broken, result("broken")));
        recipes.add(recipe(FurnaceRecipe.class, "iron", materials(Material.RAW_IRON), result("iron")));
        book.rebuild();

        assertThat(errors).containsExactly("furnace recipe test:broken: no choices");
        assertThat(book.size()).isEqualTo(1);
    }
}
