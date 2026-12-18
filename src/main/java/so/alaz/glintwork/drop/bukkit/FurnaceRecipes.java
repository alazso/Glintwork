package so.alaz.glintwork.drop.bukkit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.jspecify.annotations.Nullable;

/**
 * The furnace recipes of the server, read once and kept until the next rebuild. Only {@link FurnaceRecipe}s count;
 * blasting, smoking and campfire recipes do not. Rebuild on the global thread; {@link #result} may be called from any
 * thread and reads one snapshot that a rebuild never changes.
 */
public final class FurnaceRecipes {

    /** One recipe: its place in the server's order, its key, what it accepts and a copy of what it makes. */
    private record Candidate(int order, String key, RecipeChoice choice, ItemStack result) {
    }

    /** The recipes of one rebuild, filed by the input types they name. */
    private record Book(Map<Material, List<Candidate>> byType, List<Candidate> other, int size) {

        static final Book EMPTY = new Book(Map.of(), List.of(), 0);
    }

    private final Supplier<Iterator<Recipe>> recipes;
    private final BiConsumer<String, Throwable> errors;
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private volatile Book book = Book.EMPTY;

    /**
     * @param recipes gives the recipes of the server in the server's order
     * @param errors receives the first exception of each recipe that cannot be read, with its source
     */
    public FurnaceRecipes(Supplier<Iterator<Recipe>> recipes, BiConsumer<String, Throwable> errors) {
        this.recipes = Objects.requireNonNull(recipes, "recipes");
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    /**
     * Reads the recipes again and publishes them in one step. A recipe whose reading fails is reported and skipped.
     * Reading stops, keeping the recipes read so far, when the iterator cannot be made or asked, or when it fails
     * twice in a row.
     */
    public void rebuild() {
        Map<Material, List<Candidate>> byType = new HashMap<>();
        List<Candidate> other = new ArrayList<>();
        int order = 0;
        Iterator<Recipe> iterator;
        try {
            iterator = recipes.get();
        } catch (RuntimeException | LinkageError error) {
            report("the recipes of the server", error);
            iterator = Collections.emptyIterator();
        }
        boolean failed = false;
        while (hasNext(iterator)) {
            Recipe next;
            try {
                next = iterator.next();
                failed = false;
            } catch (RuntimeException | LinkageError error) {
                report("a recipe of the server", error);
                if (failed) {
                    break;
                }
                failed = true;
                continue;
            }
            if (!(next instanceof FurnaceRecipe recipe)) {
                continue;
            }
            try {
                RecipeChoice choice = recipe.getInputChoice();
                ItemStack result = recipe.getResult();
                if (result.isEmpty()) {
                    continue;
                }
                List<Material> types = types(choice);
                Candidate candidate = new Candidate(order++, key(recipe), choice, result);
                if (types == null) {
                    other.add(candidate);
                } else {
                    for (Material type : types) {
                        List<Candidate> filed = byType.computeIfAbsent(type, key -> new ArrayList<>());
                        if (filed.isEmpty() || filed.getLast() != candidate) {
                            filed.add(candidate);
                        }
                    }
                }
            } catch (RuntimeException | LinkageError error) {
                report("furnace recipe " + key(recipe), error);
            }
        }
        Map<Material, List<Candidate>> filed = new HashMap<>();
        byType.forEach((type, list) -> filed.put(type, List.copyOf(list)));
        book = new Book(Map.copyOf(filed), List.copyOf(other), order);
    }

    private boolean hasNext(Iterator<Recipe> iterator) {
        try {
            return iterator.hasNext();
        } catch (RuntimeException | LinkageError error) {
            report("the recipes of the server", error);
            return false;
        }
    }

    /** The types {@code choice} names, or {@code null} when it is a kind that is tested on every input. */
    private static @Nullable List<Material> types(RecipeChoice choice) {
        if (choice instanceof RecipeChoice.MaterialChoice materials) {
            return materials.getChoices();
        }
        if (choice instanceof RecipeChoice.ExactChoice exact) {
            return exact.getChoices().stream().map(ItemStack::getType).toList();
        }
        return null;
    }

    private static String key(Recipe recipe) {
        return recipe instanceof Keyed keyed ? String.valueOf(keyed.getKey()) : recipe.getClass().getSimpleName();
    }

    /** A copy of the result of the first furnace recipe that accepts {@code input}, or {@code null}. */
    public @Nullable ItemStack result(ItemStack input) {
        Book current = book;
        List<Candidate> typed = current.byType().getOrDefault(input.getType(), List.of());
        List<Candidate> other = current.other();
        int nextTyped = 0;
        int nextOther = 0;
        while (nextTyped < typed.size() || nextOther < other.size()) {
            Candidate candidate;
            if (nextOther >= other.size()
                || nextTyped < typed.size() && typed.get(nextTyped).order() < other.get(nextOther).order()) {
                candidate = typed.get(nextTyped++);
            } else {
                candidate = other.get(nextOther++);
            }
            if (accepts(candidate, input)) {
                return candidate.result().clone();
            }
        }
        return null;
    }

    private boolean accepts(Candidate candidate, ItemStack input) {
        try {
            return candidate.choice().test(input);
        } catch (RuntimeException | LinkageError error) {
            report("furnace recipe " + candidate.key(), error);
            return false;
        }
    }

    private void report(String source, Throwable error) {
        if (reported.add(source)) {
            errors.accept(source, error);
        }
    }

    /** How many furnace recipes the last rebuild read. */
    public int size() {
        return book.size();
    }
}
