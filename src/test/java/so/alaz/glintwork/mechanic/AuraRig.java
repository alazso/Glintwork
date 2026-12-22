package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

/**
 * The aura effects over a world of entities around a wearer, read as a server reads them: each entity is measured from
 * the nearest point of its box, its standing is read from what it is, and a wall the test sets stops the line of
 * sight. A test sets the potion effects and the fire each entity has, the friends, the non-player characters, the
 * players with the bypass and what protection answers. A definition of the enchantment {@value #ID}, worn on the
 * chest, runs under the trigger interval with a cooldown of 5 seconds through a pipeline, as a shipped aura key does.
 */
final class AuraRig {

    /** The enchantment the definitions are read under. */
    static final String ID = "aura";
    /** The potion effects a definition may name. */
    private static final List<String> POTIONS = List.of("slowness", "poison", "weakness", "blindness", "glowing",
        "speed", "instant_damage", "instant_health", "bad_omen", "raid_omen", "trial_omen");
    /** The potion effects of {@link #POTIONS} the server counts as beneficial. */
    private static final Set<String> BENEFICIAL = Set.of("speed", "instant_health");

    /** What protection was asked and what the host did, in order. */
    final List<String> calls = new ArrayList<>();
    /** The names of the entities whose standing was read, in order. */
    final List<String> standings = new ArrayList<>();
    /** The entities of the world around the wearer, living or not. */
    final List<Entity> around = new ArrayList<>();
    final Set<LivingEntity> walled = new HashSet<>();
    final Set<LivingEntity> friends = new HashSet<>();
    final Set<LivingEntity> characters = new HashSet<>();
    final Set<LivingEntity> bypassing = new HashSet<>();
    final Set<LivingEntity> resisting = new HashSet<>();
    final Set<LivingEntity> wet = new HashSet<>();
    /** The entities whose every potion effect the server refuses. */
    final Set<LivingEntity> refusing = new HashSet<>();
    /** The reason protection gives for each question it denies, by {@code aura name} or {@code burn name}. */
    final Map<String, String> denied = new HashMap<>();
    /** The potion effect each entity has, by {@code name type}. */
    final Map<String, Has> effects = new HashMap<>();
    /** The potion effects entities never take, by {@code name type}. */
    final Set<String> ignoring = new HashSet<>();
    /** The burning time of each entity; 1 when not listed. */
    final Map<LivingEntity, Double> burning = new HashMap<>();
    /** The ticks each entity is still on fire for; 0 when not listed. */
    final Map<LivingEntity, Integer> fire = new HashMap<>();
    final AuraStats stats = new AuraStats();
    final Player wearer = mob(Player.class, "Steve");
    final EngineTypes types = EngineTypes.empty();
    /** The targets of the budget of each attempt. */
    int targets = 16;
    private final List<String> errors = new ArrayList<>();
    private final DefinitionParser parser;
    private EnchantmentRegistry registry;
    private Pipeline pipeline;

    /**
     * A potion effect an entity has.
     *
     * @param amplifier 0 for level one
     * @param ticks the ticks it has left, {@link Integer#MAX_VALUE} for one without end
     */
    record Has(int amplifier, int ticks) {
    }

    AuraRig() {
        at(wearer, 0);
        BuiltInTriggers.register(types.triggers());
        Host host = (Host) Proxy.newProxyInstance(AuraRig.class.getClassLoader(), new Class<?>[] {Host.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "owned" -> true;
                case "spectating", "hidden", "vanished" -> false;
                case "beneficial" -> BENEFICIAL.contains(arguments[0]);
                case "standing" -> {
                    LivingEntity found = (LivingEntity) arguments[1];
                    standings.add(found.getName());
                    yield Nearby.standing((LivingEntity) arguments[0], found);
                }
                case "near" -> Nearby.within(arguments[0] instanceof Location place ? place
                    : middle((Entity) arguments[0]), (Double) arguments[1], around, entity -> true);
                case "middle" -> middle((Entity) arguments[0]);
                case "clear" -> !walled.contains(arguments[1]);
                case "character" -> characters.contains(arguments[0]);
                case "permitted" -> Aura.BYPASS.equals(arguments[1]) && bypassing.contains(arguments[0]);
                case "potionLeft" -> {
                    Has has = effects.get(name(arguments[0]) + " " + arguments[1]);
                    yield has != null && has.amplifier() >= (Integer) arguments[2] ? has.ticks() : 0;
                }
                case "ignores" -> ignoring.contains(name(arguments[0]) + " " + arguments[1]);
                case "potion" -> {
                    calls.add("potion " + name(arguments[0]) + " " + arguments[1] + " " + arguments[2] + " "
                        + arguments[3]);
                    yield !refusing.contains(arguments[0]);
                }
                case "burnTicks" -> (int) Math.ceil((Integer) arguments[1] * burning.getOrDefault(arguments[0], 1.0));
                case "fireTicks" -> fire.getOrDefault(arguments[0], 0);
                case "fireResistant" -> resisting.contains(arguments[0]);
                case "wet" -> wet.contains(arguments[0]);
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Protection protection = (Protection) Proxy.newProxyInstance(AuraRig.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "aura" -> {
                    calls.add("aura " + name(arguments[1]));
                    yield answer("aura " + name(arguments[1]));
                }
                case "burn" -> {
                    Protection.Decision decision = answer("burn " + name(arguments[1]));
                    calls.add("burn " + name(arguments[1]) + " " + arguments[2] + (decision.allowed() ? ""
                        : " denied"));
                    yield decision;
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Relations relations = (actor, other) -> friends.contains(other) ? Relations.Relation.FRIENDLY
            : Relations.Relation.NEUTRAL;
        AuraEffects.register(types, new Names(() -> POTIONS, List::of, List::of, List::of, List::of, List::of,
            List::of), new AuraEffects.Context(host, protection, relations, stats));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("armor"), Set.of(), Set.of("common")));
    }

    /** A living entity of {@code type} named {@code name}; a hostile one despawns when far away, as most do. */
    @SuppressWarnings("deprecation")
    static <T extends LivingEntity> T mob(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(entity.toString()).thenReturn(name);
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    /** {@code entity}, standing {@code distance} blocks east of the side of the wearer, added to the world. */
    <T extends Entity> T at(T entity, double distance) {
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(0.6 + distance, 64, 0.2, 1.2 + distance, 65.8,
            0.8));
        around.add(entity);
        return entity;
    }

    /** A player named {@code name}, standing {@code distance} blocks east of the side of the wearer. */
    Player player(String name, double distance) {
        return at(mob(Player.class, name), distance);
    }

    /** The middle of the bounding box of {@code entity}, as the server gives it. */
    private static Location middle(Entity entity) {
        return entity.getBoundingBox().getCenter().toLocation(null);
    }

    private static String name(Object entity) {
        return ((Entity) entity).getName();
    }

    private Protection.Decision answer(String question) {
        String reason = denied.get(question);
        return reason == null ? Protection.Decision.allow(Protection.Action.APPLY_EFFECT)
            : Protection.Decision.deny(Protection.Action.APPLY_EFFECT, reason);
    }

    /** Reads the definition of {@value #ID} whose interval binding runs {@code effects}, a list of effects in YAML. */
    void load(String effects) throws Exception {
        registry = EnchantmentRegistry.of(List.of(parser.parse(ID, ID + ".yml", yaml(effects)).entry()));
        pipeline = new Pipeline(() -> registry, types, new Random(7), (who, id) -> false,
            () -> new Budget(targets, 64), (source, error) -> errors.add(source + ": " + error),
            new ProjectileStats());
    }

    /** The problems of a definition whose interval binding runs {@code effects}, which must fail to load. */
    List<ConfigProblem> problems(String effects) throws Exception {
        YamlConfiguration yaml = yaml(effects);
        ConfigLoadException failure =
            catchThrowableOfType(ConfigLoadException.class, () -> parser.parse(ID, ID + ".yml", yaml));
        assertThat(failure).as("the file should fail").isNotNull();
        return failure.problems();
    }

    private static YamlConfiguration yaml(String effects) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 3\ngroups: [armor]\ntriggers:\n  - trigger: interval\n"
            + "    cooldown: 5s\n    effects: [" + effects + "]\n");
        return yaml;
    }

    /**
     * One check of the interval trigger for the wearer, who wears the enchantment on the chest at {@code level};
     * clears the calls and the standings read before it and gives the attempt.
     */
    Attempt check(int level) {
        calls.clear();
        standings.clear();
        pipeline.fire(BuiltInTriggers.INTERVAL, wearer, List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with(ID, level), registry))), activation -> { });
        assertThat(errors).isEmpty();
        return pipeline.trace().checks(wearer.getUniqueId()).getLast().latest();
    }

    /** The value of the line of the diagnostics on auras labelled {@code label}. */
    String line(String label) {
        return stats.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow().value();
    }
}
