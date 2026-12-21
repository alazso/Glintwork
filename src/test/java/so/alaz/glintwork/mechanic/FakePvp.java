package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.hook.XpMath;

/**
 * The server of the effects on the player a hit struck, for tests without a server. It answers for an entity by its
 * name: {@code victim} and {@code self} are players in survival mode with no screen open and nothing carried, and an
 * entity of any other name is no player, unless {@link #people} says otherwise. The current thread owns every entity
 * but those {@link #foreign} names, and a hit is neither blocked by a shield nor lethal unless {@link #blocked} or
 * {@link #lethal} says so.
 *
 * <p>{@code victim} wears an iron helmet, chestplate, leggings and boots, holds a stone sword in hotbar slot 0, which
 * it has selected, has every other inventory slot empty and shows level 10 with an empty bar. {@code self} wears
 * nothing, holds nothing and shows level 0. Each write is written down in the calls, such as
 * {@code disarm victim feet > 9}, {@code shuffle victim 8 0 1 2 3 4 5 6 7}, {@code wear victim head 5} or
 * {@code xp victim 160 > 155}, the points before and after; reads are not. A piece worn becomes what {@link #wearing}
 * says.
 */
public final class FakePvp implements PvpServer {

    /** A player in survival mode with no screen open and nothing carried. */
    public static final Person SURVIVOR = new Person(true, false, GameMode.SURVIVAL, false, false);

    /** What each entity is, by name. */
    public final Map<String, Person> people = new HashMap<>(Map.of("victim", SURVIVOR, "self", SURVIVOR));
    /** The names of the entities another thread owns. */
    public final Set<String> foreign = new HashSet<>();
    /** Whether a shield blocked the hit. */
    public boolean blocked;
    /** Whether the hit takes the victim's last health. */
    public boolean lethal;
    /** The pieces each entity wears, by name and armor slot. */
    public final Map<String, Map<Slot, Piece>> armor = new HashMap<>();
    /** The item types in the inventory slots of each entity, by name, hotbar first; {@code null} for an empty slot. */
    public final Map<String, String[]> storage = new HashMap<>();
    /** The hotbar slot each entity holds, by name; 0 when not set. */
    public final Map<String, Integer> selected = new HashMap<>();
    /** The item type each entity holds in its off hand, by name, which no write changes. */
    public final Map<String, String> offHand = new HashMap<>();
    /** The experience bar of each player, by name; an entity without one has no bar. */
    public final Map<String, XpBars.Bar> xp = new HashMap<>(Map.of("victim", new XpBars.Bar(10, 0),
        "self", new XpBars.Bar(0, 0)));
    /** Runs at the start of each write, as a plugin that changes the inventory right before it would. */
    public Runnable meanwhile = () -> { };
    /** What becomes of a piece worn; a piece that breaks leaves its slot. */
    public Wear wearing = Wear.WORN;
    private final List<String> calls;

    /** A server that writes its calls down in a list of its own. */
    public FakePvp() {
        this(new ArrayList<>());
    }

    /** A server that writes its calls down in {@code calls}. */
    public FakePvp(List<String> calls) {
        this.calls = calls;
        List<String> iron = List.of("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots");
        for (int index = 0; index < ARMOR.size(); index++) {
            wear("victim", new Piece(ARMOR.get(index), iron.get(index), false, false, true));
        }
        stored("victim")[0] = "stone_sword";
    }

    /** Puts {@code piece} on the entity named {@code name}, in its slot. */
    public void wear(String name, Piece piece) {
        armor.computeIfAbsent(name, key -> new EnumMap<>(Slot.class)).put(piece.slot(), piece);
    }

    /** The inventory slots of the entity named {@code name}, which a test may change. */
    public String[] stored(String name) {
        return storage.computeIfAbsent(name, key -> new String[STORAGE]);
    }

    /** Fills every empty inventory slot of the entity named {@code name} but {@code free} with dirt. */
    public void fill(String name, int... free) {
        String[] slots = stored(name);
        for (int slot = 0; slot < STORAGE; slot++) {
            int index = slot;
            if (slots[slot] == null && Arrays.stream(free).noneMatch(open -> open == index)) {
                slots[slot] = "dirt";
            }
        }
    }

    /** Every item the entity named {@code name} wears, keeps in its inventory or holds in its off hand, sorted. */
    public List<String> items(String name) {
        return Stream.of(armor.getOrDefault(name, Map.of()).values().stream().map(Piece::type),
            Arrays.stream(stored(name)).filter(Objects::nonNull), Stream.ofNullable(offHand.get(name)))
            .flatMap(items -> items).sorted().toList();
    }

    @Override
    public boolean owned(LivingEntity entity) {
        return !foreign.contains(entity.getName());
    }

    @Override
    public Person person(LivingEntity entity) {
        return people.getOrDefault(entity.getName(), Person.NONE);
    }

    @Override
    public boolean shieldBlocked(Event event) {
        return blocked;
    }

    @Override
    public boolean lethal(Event event, LivingEntity victim) {
        return lethal;
    }

    @Override
    public Snapshot snapshot(LivingEntity player) {
        return new Copy(Map.copyOf(armor.getOrDefault(player.getName(), Map.of())),
            Collections.unmodifiableList(Arrays.asList(Arrays.copyOf(stored(player.getName()), HOTBAR))));
    }

    @Override
    public List<Piece> pieces(LivingEntity player) {
        Map<Slot, Piece> worn = armor.getOrDefault(player.getName(), Map.of());
        return ARMOR.stream().filter(worn::containsKey).map(worn::get).toList();
    }

    @Override
    public Storage storage(LivingEntity player) {
        return new Storage(Arrays.stream(stored(player.getName())).map(Objects::isNull).toList(),
            selected.getOrDefault(player.getName(), 0));
    }

    @Override
    public boolean move(LivingEntity player, Slot from, int to, Snapshot before) {
        meanwhile.run();
        String name = player.getName();
        Map<Slot, Piece> worn = armor.getOrDefault(name, Map.of());
        Piece piece = worn.get(from);
        String[] slots = stored(name);
        if (piece == null || !piece.equals(((Copy) before).armor().get(from)) || slots[to] != null) {
            return false;
        }
        worn.remove(from);
        slots[to] = piece.type();
        calls.add("disarm " + name + " " + from.id() + " > " + to);
        return true;
    }

    @Override
    public boolean shuffle(LivingEntity player, int[] from, Snapshot before) {
        meanwhile.run();
        String name = player.getName();
        String[] slots = stored(name);
        List<String> was = ((Copy) before).hotbar();
        if (!Arrays.asList(slots).subList(0, HOTBAR).equals(was)) {
            return false;
        }
        for (int slot = 0; slot < HOTBAR; slot++) {
            slots[slot] = was.get(from[slot]);
        }
        calls.add("shuffle " + name + " " + Arrays.stream(from).mapToObj(String::valueOf)
            .collect(Collectors.joining(" ")));
        return true;
    }

    @Override
    public Wear wear(LivingEntity player, Slot slot, int amount, Snapshot before) {
        meanwhile.run();
        String name = player.getName();
        Map<Slot, Piece> worn = armor.getOrDefault(name, Map.of());
        Piece piece = worn.get(slot);
        if (piece == null || !piece.equals(((Copy) before).armor().get(slot))) {
            return Wear.CHANGED;
        }
        calls.add("wear " + name + " " + slot.id() + " " + amount);
        if (wearing == Wear.BROKE) {
            worn.remove(slot);
        }
        return wearing;
    }

    @Override
    public XpBars.Bar xp(LivingEntity player) {
        return xp.get(player.getName());
    }

    @Override
    public boolean xp(LivingEntity player, XpBars.Bar before, XpBars.Bar after) {
        meanwhile.run();
        String name = player.getName();
        if (!before.equals(xp.get(name))) {
            return false;
        }
        xp.put(name, after);
        calls.add("xp " + name + " " + XpMath.points(before.level(), before.progress()) + " > "
            + XpMath.points(after.level(), after.progress()));
        return true;
    }

    /**
     * What the armor and hotbar slots of an entity held when the copy was taken.
     *
     * @param armor the pieces worn, by armor slot
     * @param hotbar the item type in each hotbar slot, {@code null} for an empty one
     */
    private record Copy(Map<Slot, Piece> armor, List<String> hotbar) implements Snapshot {
    }
}
