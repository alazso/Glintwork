package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;

/** A host that writes down what it was asked to do and answers from what a test set. */
final class RecordingHost implements Host {

    final List<String> calls = new ArrayList<>();
    final Map<String, Double> health = new HashMap<>();
    final Map<String, Double> points = new HashMap<>();
    final Set<String> sneaking = new HashSet<>();
    final Set<String> crouching = new HashSet<>();
    /** How far each entity has fallen by name, in blocks; one not listed has not fallen. */
    final Map<String, Double> falls = new HashMap<>();
    /** The food level of each entity by name; one not listed has 20 as a player and none, -1, otherwise. */
    final Map<String, Integer> food = new HashMap<>();
    final Map<String, String> types = new HashMap<>();
    final Set<String> blockGroups = new HashSet<>();
    /** The block groups each block type id is in, for {@link #typeIn}. */
    final Map<String, Set<String>> typeGroups = new HashMap<>();
    /** The entity groups each entity type id is in, for {@link #entityIn}. */
    final Map<String, Set<String>> entityGroups = new HashMap<>();
    /** The type ids of the riders of each entity by name, for {@link #riderTypes}; one not listed carries none. */
    final Map<String, List<String>> riders = new HashMap<>();
    final List<LivingEntity> nearby = new ArrayList<>();
    final Set<String> heldGroups = new HashSet<>();
    /** The item groups each item type key is in, for {@link #itemIn}. */
    final Map<String, Set<String>> itemGroups = new HashMap<>();
    final Set<String> foreign = new HashSet<>();
    final Set<String> beneficial = new HashSet<>();
    final Set<String> spectators = new HashSet<>();
    /** Pairs written as {@code viewer>entity}: the viewer cannot see the entity. */
    final Set<String> hiddenPairs = new HashSet<>();
    final Set<String> vanishedOnes = new HashSet<>();
    /** The questions about spectators, sight and vanish, kept apart from what the host was asked to do. */
    final List<String> reads = new ArrayList<>();
    String world = "world";
    /** Whether a heal raises the health {@link #health} reads, as on a server. */
    boolean healRaisesHealth;
    /** The names of the entities at full health, to which a heal restores nothing. */
    final Set<String> full = new HashSet<>();
    /** The names of the entities whose food and saturation a feed cannot raise. */
    final Set<String> fed = new HashSet<>();
    /** The names of the entities whose potion effects a potion never changes, as when a plugin cancels it. */
    final Set<String> refused = new HashSet<>();
    /** The potion effect each entity has, by {@code name type}; one not listed has none. */
    final Map<String, Active> active = new HashMap<>();
    /** The potion effects entities never take, by {@code name type}. */
    final Set<String> ignoring = new HashSet<>();
    /** The burning time of each entity by name, which the ticks of a fire are multiplied by; 1 when not listed. */
    final Map<String, Double> burning = new HashMap<>();
    /** The ticks each entity is still on fire for, by name; one not listed is not burning. */
    final Map<String, Integer> fire = new HashMap<>();
    /** The names of the entities with Fire Resistance. */
    final Set<String> resisting = new HashSet<>();
    final Set<String> wet = new HashSet<>();
    final Set<String> inFire = new HashSet<>();
    /** The names of the entities that stand for non-player characters. */
    final Set<String> characters = new HashSet<>();
    /** The permissions set to true, by {@code name node}. */
    final Set<String> permissions = new HashSet<>();
    /** The standing of each entity by name; one not listed stands as a player or as another living entity. */
    final Map<String, Standing> standings = new HashMap<>();
    /** Whether standings are read from the entities themselves, as on a server, instead of {@link #standings}. */
    boolean classify;
    /** The names of the entities whose standing was read, in order. */
    final List<String> standingsRead = new ArrayList<>();
    /** The names of the entities a block hides from every place. */
    final Set<String> behind = new HashSet<>();
    /** Each line of sight asked for, as {@code from > name}. */
    final List<String> rays = new ArrayList<>();
    /** The named places, each the middle of the entity of that name or a place a test named. */
    private final Map<String, Location> spots = new LinkedHashMap<>();

    /**
     * A potion effect an entity has.
     *
     * @param amplifier 0 for level one
     * @param ticks the ticks it has left, {@link Integer#MAX_VALUE} for one without end
     */
    record Active(int amplifier, int ticks) {
    }

    /** The place named {@code name}, made apart from every other named place on the first call. */
    Location spot(String name) {
        return spots.computeIfAbsent(name, key -> new Location(null, spots.size() * 100.0, 64, 0));
    }

    /** The name of {@code place}: the name it was made under, or its coordinates. */
    String place(Location place) {
        for (Map.Entry<String, Location> spot : spots.entrySet()) {
            if (spot.getValue().equals(place)) {
                return spot.getKey();
            }
        }
        return coordinates(place);
    }

    /** The coordinates of {@code place}, rounded to two decimals. */
    static String coordinates(Location place) {
        return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", place.getX(), place.getY(), place.getZ());
    }

    @Override
    public boolean owned(LivingEntity entity) {
        return !foreign.contains(entity.getName());
    }

    @Override
    public boolean potion(LivingEntity target, String type, int amplifier, int ticks) {
        calls.add("potion " + target.getName() + " " + type + " " + amplifier + " " + ticks);
        return !refused.contains(target.getName());
    }

    @Override
    public int potionLeft(LivingEntity target, String type, int amplifier) {
        Active has = active.get(target.getName() + " " + type);
        return has != null && has.amplifier() >= amplifier ? has.ticks() : 0;
    }

    @Override
    public boolean ignores(LivingEntity target, String type) {
        return ignoring.contains(target.getName() + " " + type);
    }

    @Override
    public boolean beneficial(String type) {
        return beneficial.contains(type);
    }

    @Override
    public void cleanse(LivingEntity target, Collection<String> potions) {
        calls.add("cleanse " + target.getName() + " " + potions);
    }

    @Override
    public double heal(LivingEntity target, double amount) {
        calls.add("heal " + target.getName() + " " + amount);
        if (full.contains(target.getName())) {
            return 0;
        }
        if (healRaisesHealth) {
            points.put(target.getName(), health(target) + amount);
        }
        return amount;
    }

    @Override
    public boolean feed(LivingEntity target, int food, double saturation) {
        calls.add("feed " + target.getName() + " " + food + " " + saturation);
        return !fed.contains(target.getName());
    }

    @Override
    public void damage(LivingEntity target, double amount, LivingEntity cause, @Nullable Location from) {
        calls.add("damage " + target.getName() + " " + amount + " by " + cause.getName()
            + (from == null ? "" : " from " + place(from)));
    }

    @Override
    public void ignite(LivingEntity target, int ticks) {
        calls.add("ignite " + target.getName() + " " + ticks);
    }

    @Override
    public int burnTicks(LivingEntity target, int ticks) {
        return (int) Math.ceil(ticks * burning.getOrDefault(target.getName(), 1.0));
    }

    @Override
    public int fireTicks(LivingEntity target) {
        return fire.getOrDefault(target.getName(), 0);
    }

    @Override
    public boolean fireResistant(LivingEntity target) {
        return resisting.contains(target.getName());
    }

    @Override
    public boolean wet(LivingEntity target) {
        return wet.contains(target.getName());
    }

    @Override
    public boolean inFire(LivingEntity target) {
        return inFire.contains(target.getName());
    }

    @Override
    public void extinguish(LivingEntity target) {
        calls.add("extinguish " + target.getName());
    }

    @Override
    public void knock(LivingEntity target, LivingEntity from, double away, double up) {
        calls.add("knock " + target.getName() + " from " + (from == null ? "nobody" : from.getName()) + " " + away
            + " " + up);
    }

    @Override
    public void lightning(LivingEntity target) {
        calls.add("lightning " + target.getName());
    }

    @Override
    public void lightning(Location place) {
        calls.add("lightning at " + place(place));
    }

    @Override
    public void explosion(Location place) {
        calls.add("explosion at " + place(place));
    }

    @Override
    public Location middle(LivingEntity entity) {
        return spot(entity.getName()).clone();
    }

    @Override
    public Collection<LivingEntity> near(LivingEntity center, double radius) {
        calls.add("near " + center.getName() + " " + radius);
        return nearby;
    }

    @Override
    public Collection<LivingEntity> near(Location place, double radius) {
        calls.add("near " + place(place) + " " + radius);
        return nearby;
    }

    @Override
    public Standing standing(LivingEntity actor, LivingEntity found) {
        standingsRead.add(found.getName());
        if (classify) {
            return Nearby.standing(actor, found);
        }
        return standings.getOrDefault(found.getName(),
            new Standing(found instanceof Player ? Standing.Kind.PLAYER : Standing.Kind.OTHER, false));
    }

    @Override
    public boolean clear(Location from, LivingEntity to) {
        rays.add(place(from) + " > " + to.getName());
        return !behind.contains(to.getName());
    }

    @Override
    public boolean spectating(LivingEntity entity) {
        reads.add("spectating " + entity.getName());
        return spectators.contains(entity.getName());
    }

    @Override
    public boolean hidden(LivingEntity viewer, LivingEntity entity) {
        reads.add("hidden " + viewer.getName() + ">" + entity.getName());
        return hiddenPairs.contains(viewer.getName() + ">" + entity.getName());
    }

    @Override
    public boolean vanished(LivingEntity entity) {
        reads.add("vanished " + entity.getName());
        return vanishedOnes.contains(entity.getName());
    }

    @Override
    public boolean character(LivingEntity entity) {
        return characters.contains(entity.getName());
    }

    @Override
    public boolean permitted(LivingEntity entity, String node) {
        return permissions.contains(entity.getName() + " " + node);
    }

    @Override
    public void message(LivingEntity target, String text, boolean actionBar, Map<String, String> placeholders) {
        calls.add("message " + target.getName() + " " + (actionBar ? "action_bar" : "chat") + " " + text + " "
            + new TreeMap<>(placeholders));
    }

    @Override
    public void sound(LivingEntity target, String sound, double volume, double pitch) {
        calls.add("sound " + target.getName() + " " + sound + " " + volume + " " + pitch);
    }

    @Override
    public void particle(LivingEntity target, String particle, int count) {
        calls.add("particle " + target.getName() + " " + particle + " " + count);
    }

    @Override
    public double health(LivingEntity entity) {
        return points.getOrDefault(entity.getName(), 20.0);
    }

    @Override
    public double healthPercent(LivingEntity entity) {
        return health.getOrDefault(entity.getName(), 100.0);
    }

    @Override
    public boolean sneaking(LivingEntity entity) {
        return sneaking.contains(entity.getName());
    }

    @Override
    public boolean crouching(LivingEntity entity) {
        return crouching.contains(entity.getName());
    }

    @Override
    public double fallDistance(LivingEntity entity) {
        return falls.getOrDefault(entity.getName(), 0.0);
    }

    @Override
    public int food(LivingEntity entity) {
        return food.getOrDefault(entity.getName(), entity instanceof Player ? 20 : -1);
    }

    @Override
    public String type(LivingEntity entity) {
        return types.getOrDefault(entity.getName(), "zombie");
    }

    @Override
    public String world(LivingEntity entity) {
        return world;
    }

    @Override
    public boolean holds(LivingEntity entity, Slot slot, Collection<String> groups) {
        return groups.stream().anyMatch(heldGroups::contains);
    }

    @Override
    public boolean itemIn(String type, Collection<String> groups) {
        calls.add("itemIn " + type + " " + groups);
        return groups.stream().anyMatch(itemGroups.getOrDefault(type, Set.of())::contains);
    }

    @Override
    public boolean blockIn(Block block, Collection<String> groups) {
        calls.add("blockIn " + groups);
        return groups.stream().anyMatch(blockGroups::contains);
    }

    @Override
    public boolean typeIn(String type, Collection<String> groups) {
        calls.add("typeIn " + type + " " + groups);
        return groups.stream().anyMatch(typeGroups.getOrDefault(type, Set.of())::contains);
    }

    @Override
    public boolean entityIn(String type, Collection<String> groups) {
        calls.add("entityIn " + type + " " + groups);
        return groups.stream().anyMatch(entityGroups.getOrDefault(type, Set.of())::contains);
    }

    @Override
    public List<String> riderTypes(LivingEntity entity) {
        calls.add("riders " + entity.getName());
        return riders.getOrDefault(entity.getName(), List.of());
    }
}
