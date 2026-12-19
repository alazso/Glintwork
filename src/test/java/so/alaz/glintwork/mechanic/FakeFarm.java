package so.alaz.glintwork.mechanic;

import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The items of one player and the farming rules of the server, for tests without a server. The tool in the main
 * hand is the hand of a {@link FakeWorld}, which {@link #wear} wears; each call of {@link #hoe} gives a new copy of
 * it. A crop survives on farmland, nether wart on soul sand and a sweet berry bush on farmland, grass or dirt, except
 * at a dark place; any other block survives anywhere.
 */
public final class FakeFarm implements FarmServer {

    /**
     * What a slot holds.
     *
     * @param item the name of the item
     * @param crop the id of the block the item places, {@code null} for an item that places none
     * @param amount how many
     * @param plain whether the stack holds no data beside what its type gives every stack
     */
    public record Stack(String item, @Nullable String crop, int amount, boolean plain) {
    }

    /**
     * A copy {@link #hoe} gave.
     *
     * @param item the copy
     * @param remaining the durability the tool in the main hand had left when it was given
     */
    record HoeCopy(ItemStack item, int remaining) {
    }

    private record Copy(@Nullable Stack stack) implements Snapshot {
    }

    final FakeWorld world;
    final Map<Integer, Stack> slots = new HashMap<>();
    final Map<Integer, ItemStack> items = new HashMap<>();
    final Set<Pos> dark = new HashSet<>();
    final List<Integer> wears = new ArrayList<>();
    final List<String> sounds = new ArrayList<>();
    final List<Pos> effects = new ArrayList<>();
    final List<HoeCopy> hoes = new ArrayList<>();
    boolean creative;
    boolean holdsHoe = true;
    boolean shield;
    int selected;
    int refreshes;

    public FakeFarm(FakeWorld world) {
        this.world = world;
    }

    /** Puts {@code amount} plain seeds of {@code crop} in {@code slot}. */
    public FakeFarm seeds(int slot, String crop, int amount) {
        slots.put(slot, new Stack(crop + " seeds", crop, amount, true));
        return this;
    }

    /** The item a source from {@code slot} carries into the place event. */
    ItemStack item(int slot) {
        return items.computeIfAbsent(slot, key -> mock(ItemStack.class, "slot " + key));
    }

    /** How many items {@code slot} holds. */
    int amount(int slot) {
        Stack stack = slots.get(slot);
        return stack == null ? 0 : stack.amount();
    }

    /** The durability the tool in the main hand had left when {@link #hoe} gave {@code item}, -1 for any other. */
    int remainingAt(ItemStack item) {
        return hoes.stream().filter(copy -> copy.item() == item).mapToInt(HoeCopy::remaining).findFirst().orElse(-1);
    }

    @Override
    public boolean creative(Player player) {
        return creative;
    }

    @Override
    public @Nullable ItemStack hoe(Player player) {
        if (!holdsHoe) {
            return null;
        }
        ItemStack item = mock(ItemStack.class, "hoe " + hoes.size());
        hoes.add(new HoeCopy(item, world.hand.state.remaining()));
        return item;
    }

    @Override
    public boolean shieldStopsTilling(Player player) {
        return shield;
    }

    @Override
    public BlockData farmland() {
        return FakeData.of("farmland", 0);
    }

    @Override
    public int selected(Player player) {
        return selected;
    }

    @Override
    public @Nullable Source source(Player player, int slot) {
        Stack stack = slots.get(slot);
        if (stack == null || stack.amount() <= 0 || !stack.plain() || stack.crop() == null) {
            return null;
        }
        return new Source(slot, stack.crop(), item(slot), FakeData.of(stack.crop(), 0));
    }

    @Override
    public boolean survives(Block target, BlockData data) {
        Pos pos = FakeWorld.pos(target);
        String soil = world.type(pos.offset(0, -1, 0));
        return !dark.contains(pos) && switch (FakeData.of(data).type()) {
            case "wheat", "carrots", "potatoes", "beetroots", "melon_stem", "pumpkin_stem", "torchflower_crop",
                 "pitcher_crop" -> soil.equals("farmland");
            case "nether_wart" -> soil.equals("soul_sand");
            case "sweet_berry_bush" -> Set.of("farmland", "grass_block", "dirt").contains(soil);
            default -> true;
        };
    }

    @Override
    public Snapshot snapshot(Player player, Source source) {
        return new Copy(slots.get(source.slot()));
    }

    @Override
    public boolean take(Player player, Source source, Snapshot before) {
        Stack now = slots.get(source.slot());
        if (now == null || !now.equals(((Copy) before).stack())) {
            return false;
        }
        if (now.amount() <= 1) {
            slots.remove(source.slot());
        } else {
            slots.put(source.slot(), new Stack(now.item(), now.crop(), now.amount() - 1, now.plain()));
        }
        return true;
    }

    @Override
    public void wear(Player player, int amount) {
        wears.add(amount);
        Hand.State state = world.hand.state;
        world.hand.state = new Hand.State(state.present(), state.same(), state.unbreakable(),
            state.remaining() - amount, state.perBlock(), state.level());
    }

    @Override
    public BlockData grown(Block block, int age) {
        return FakeData.of(world.type(FakeWorld.pos(block)), age);
    }

    @Override
    public int age(Block block, String crop) {
        Crops.Crop now = world.crop(FakeWorld.pos(block));
        return now != null && now.type().equals(crop) ? now.age() : -1;
    }

    @Override
    public void plantSound(Block block, BlockData data) {
        sounds.add(FakeWorld.pos(block) + " " + FakeData.of(data).type());
    }

    @Override
    public void growEffect(Block block) {
        effects.add(FakeWorld.pos(block));
    }

    @Override
    public void refresh(Player player) {
        refreshes++;
    }
}
