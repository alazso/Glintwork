package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.definition.Slot;

/** A host that writes down what it was asked to do and answers from what a test set. */
final class RecordingHost implements Host {

    final List<String> calls = new ArrayList<>();
    final Map<String, Double> health = new HashMap<>();
    final Map<String, Double> points = new HashMap<>();
    final Set<String> sneaking = new HashSet<>();
    final Map<String, String> types = new HashMap<>();
    final Set<String> blockGroups = new HashSet<>();
    /** The block groups each block type id is in, for {@link #typeIn}. */
    final Map<String, Set<String>> typeGroups = new HashMap<>();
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

    @Override
    public boolean owned(LivingEntity entity) {
        return !foreign.contains(entity.getName());
    }

    @Override
    public void potion(LivingEntity target, String type, int amplifier, int ticks) {
        calls.add("potion " + target.getName() + " " + type + " " + amplifier + " " + ticks);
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
    public void heal(LivingEntity target, double amount) {
        calls.add("heal " + target.getName() + " " + amount);
        if (healRaisesHealth) {
            points.put(target.getName(), health(target) + amount);
        }
    }

    @Override
    public void feed(LivingEntity target, int food, double saturation) {
        calls.add("feed " + target.getName() + " " + food + " " + saturation);
    }

    @Override
    public void damage(LivingEntity target, double amount, LivingEntity cause) {
        calls.add("damage " + target.getName() + " " + amount + " by " + cause.getName());
    }

    @Override
    public void ignite(LivingEntity target, int ticks) {
        calls.add("ignite " + target.getName() + " " + ticks);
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
    public Collection<LivingEntity> near(LivingEntity center, double radius) {
        calls.add("near " + center.getName() + " " + radius);
        return nearby;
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
}
