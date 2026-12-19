package so.alaz.glintwork.drop.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import so.alaz.glintwork.drop.DropList;

class EventDropsTest {

    private final List<Item> items = new ArrayList<>();
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final World world = mock(World.class);
    private final Location location = new Location(world, 1, 64, 1);
    private final List<Item> created = new ArrayList<>();
    private final ItemStack ingot = mock(ItemStack.class, "iron_ingot");
    private final Map<Integer, ItemStack> ingots = new HashMap<>();
    private final FurnaceRecipes recipes;
    private final EventDrops drops;

    EventDropsTest() {
        RecipeChoice.MaterialChoice rawIron = mock(RecipeChoice.MaterialChoice.class);
        when(rawIron.getChoices()).thenReturn(List.of(Material.RAW_IRON));
        when(rawIron.test(any(ItemStack.class))).thenAnswer(call ->
            call.<ItemStack>getArgument(0).getType() == Material.RAW_IRON);
        FurnaceRecipe recipe = mock(FurnaceRecipe.class);
        when(recipe.getInputChoice()).thenReturn(rawIron);
        when(recipe.getResult()).thenReturn(ingot);
        when(ingot.clone()).thenReturn(ingot);
        when(ingot.getAmount()).thenReturn(1);
        when(ingot.getMaxStackSize()).thenReturn(64);
        when(ingot.asQuantity(anyInt())).thenAnswer(call ->
            ingots.computeIfAbsent(call.getArgument(0), amount -> mock(ItemStack.class, "iron_ingot x" + amount)));
        FurnaceRecipes recipes = new FurnaceRecipes(() -> List.<Recipe>of(recipe).iterator(), (source, error) -> { });
        recipes.rebuild();
        when(world.createEntity(any(Location.class), ArgumentMatchers.<Class<Item>>any()))
            .thenAnswer(call -> {
                Item item = mock(Item.class);
                created.add(item);
                return item;
            });
        this.recipes = recipes;
        drops = new EventDrops(items, inventory, recipes, List.of());
    }

    private static ItemStack stack(Material type, int amount) {
        ItemStack stack = mock(ItemStack.class, type.name().toLowerCase(Locale.ROOT) + " x" + amount);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        when(stack.getMaxStackSize()).thenReturn(64);
        return stack;
    }

    private Item item(ItemStack stack, boolean valid) {
        Item item = mock(Item.class);
        when(item.getItemStack()).thenReturn(stack);
        when(item.isValid()).thenReturn(valid);
        when(item.getWorld()).thenReturn(world);
        when(item.getLocation()).thenReturn(location);
        items.add(item);
        return item;
    }

    @Test
    void givingPassesACopyAndRemovesAnItemThatFitWhole() {
        ItemStack stone = stack(Material.COBBLESTONE, 3);
        ItemStack copy = stack(Material.COBBLESTONE, 3);
        when(stone.clone()).thenReturn(copy);
        when(inventory.addItem(copy)).thenReturn(new HashMap<>());
        item(stone, false);

        assertThat(drops.give(0)).isEqualTo(new DropList.Given(3, 0, true));
        assertThat(items).isEmpty();
        verify(inventory, never()).addItem(stone);
    }

    @Test
    void aLeftoverStaysInTheListOnItsItem() {
        ItemStack stone = stack(Material.COBBLESTONE, 10);
        ItemStack copy = stack(Material.COBBLESTONE, 10);
        ItemStack rest = stack(Material.COBBLESTONE, 4);
        when(stone.clone()).thenReturn(copy);
        when(inventory.addItem(copy)).thenReturn(new HashMap<>(Map.of(0, rest)));
        Item item = item(stone, false);

        assertThat(drops.give(0)).isEqualTo(new DropList.Given(6, 4, false));
        assertThat(items).containsExactly(item);
        verify(item).setItemStack(rest);
    }

    @Test
    void anItemAlreadyInTheWorldIsNeitherGivenNorRemoved() {
        Item item = item(stack(Material.COBBLESTONE, 5), true);

        assertThat(drops.spawned(0)).isTrue();
        assertThat(drops.amount(0)).isEqualTo(5);
        assertThat(drops.give(0)).isEqualTo(new DropList.Given(0, 5, false));
        assertThat(items).containsExactly(item);
        verifyNoInteractions(inventory);
    }

    @Test
    void smeltingSetsTheResultWithTheAmountAndSplitsPastAFullStack() {
        Item small = item(stack(Material.RAW_IRON, 3), false);
        assertThat(drops.smelt(0)).isEqualTo(3);
        verify(small).setItemStack(ingots.get(3));
        assertThat(created).isEmpty();

        Item large = item(stack(Material.RAW_IRON, 64), false);
        when(ingot.getAmount()).thenReturn(2);
        assertThat(drops.smelt(1)).isEqualTo(128);
        verify(large).setItemStack(ingots.get(64));
        assertThat(created).singleElement().satisfies(extra -> {
            verify(extra).setItemStack(ingots.get(64));
            verify(extra).setPickupDelay(10);
        });
        assertThat(items).hasSize(3).endsWith(created.getFirst());
    }

    @Test
    void aStackWithItemMetaOrWithoutARecipeIsNotSmelted() {
        ItemStack dressed = stack(Material.RAW_IRON, 2);
        when(dressed.hasItemMeta()).thenReturn(true);
        Item named = item(dressed, false);
        Item coal = item(stack(Material.COAL, 2), false);

        assertThat(drops.smelt(0)).isZero();
        assertThat(drops.smelt(1)).isZero();
        verify(named, never()).setItemStack(any());
        verify(coal, never()).setItemStack(any());
    }

    @Test
    void growingFillsTheStackAndAppendsTheRest() {
        ItemStack base = stack(Material.IRON_INGOT, 62);
        ItemStack full = stack(Material.IRON_INGOT, 64);
        ItemStack three = stack(Material.IRON_INGOT, 3);
        when(base.asQuantity(64)).thenReturn(full);
        when(base.asQuantity(3)).thenReturn(three);
        Item item = item(base, false);

        assertThat(drops.grow(0, 5)).isEqualTo(5);
        verify(item).setItemStack(full);
        assertThat(created).singleElement().satisfies(extra -> verify(extra).setItemStack(three));
        assertThat(drops.size()).isEqualTo(2);
        assertThat(drops.grow(0, 0)).isZero();
    }

    /** An item equal to every other item, as an entity that compares by its id could be. */
    private static Item twin() {
        return (Item) Proxy.newProxyInstance(EventDropsTest.class.getClassLoader(), new Class<?>[] {Item.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "equals" -> arguments[0] instanceof Item;
                case "hashCode" -> 1;
                default -> throw new UnsupportedOperationException(method.getName());
            });
    }

    @Test
    void offeredComparesByIdentity() {
        Item kept = twin();
        Item added = twin();
        List<Item> list = new ArrayList<>(List.of(kept, added));
        assertThat(Set.of(kept)).contains(added);

        EventDrops offered = new EventDrops(list, inventory, recipes, Set.of(kept));

        assertThat(offered.offered(0)).isTrue();
        assertThat(offered.offered(1)).isFalse();
    }
}
