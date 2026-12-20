package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Husk;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.TestActivations;

/**
 * The shipped projectile enchantment files and {@code groups.yml}, loaded through the catalog, against player builds
 * around the spot an arrow struck.
 */
class ProjectileCatalogTest {

    @TempDir
    Path folder;

    private final EngineTypes types = EngineTypes.empty();
    /** What the host and protection did, in order. */
    private final List<String> calls = new ArrayList<>();
    /** The entities of the world around the landing spot, living or not. */
    private final List<Entity> around = new ArrayList<>();
    /** The entities a block hides from the landing spot. */
    private final Set<LivingEntity> walled = new HashSet<>();
    private final Location landing = new Location(null, 0.5, 64, 0.5);
    private final Player steve = mob(Player.class, "Steve");
    private final Player alex = mob(Player.class, "Alex");
    private Catalog catalog;

    /**
     * The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only Boom's and
     * Lightning's.
     */
    private static InputStream projectiles(String name) {
        return name.startsWith("enchantments/") && !Set.of("enchantments/index.txt", "enchantments/boom.yml",
            "enchantments/lightning.yml").contains(name)
            ? null : ProjectileCatalogTest.class.getResourceAsStream("/" + name);
    }

    /** A living entity of {@code type} named {@code name}; a hostile one despawns when far away, as most do. */
    @SuppressWarnings("deprecation")
    private static <T extends LivingEntity> T mob(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(entity.toString()).thenReturn(name);
        if (entity instanceof Enemy) {
            when(entity.getRemoveWhenFarAway()).thenReturn(true);
        }
        return entity;
    }

    /** {@code entity}, standing {@code distance} blocks east of the landing spot, added to the world. */
    private <T extends Entity> T at(T entity, double distance) {
        when(entity.getBoundingBox()).thenReturn(new BoundingBox(landing.getX() + distance, 64, 0.2,
            landing.getX() + distance + 0.6, 65.8, 0.8));
        around.add(entity);
        return entity;
    }

    private void load() throws Exception {
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        Names names = new Names(List::of, List::of, List::of, List::of, List::of,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        Host host = (Host) Proxy.newProxyInstance(ProjectileCatalogTest.class.getClassLoader(),
            new Class<?>[] {Host.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "owned" -> true;
                case "spectating", "hidden", "vanished" -> false;
                case "standing" -> Nearby.standing((LivingEntity) arguments[0], (LivingEntity) arguments[1]);
                case "near" -> Nearby.within((Location) arguments[0], (Double) arguments[1], around, entity -> true);
                case "clear" -> !walled.contains(arguments[1]);
                case "damage" -> calls.add("struck " + ((LivingEntity) arguments[0]).getName());
                case "explosion", "lightning" -> calls.add(method.getName());
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Protection protection = (Protection) Proxy.newProxyInstance(ProjectileCatalogTest.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "damage" -> {
                    calls.add("damage " + ((LivingEntity) arguments[1]).getName());
                    yield Protection.Decision.allow(Protection.Action.DAMAGE_ENTITY);
                }
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        Relations relations = (actor, other) -> other == alex ? Relations.Relation.FRIENDLY
            : Relations.Relation.NEUTRAL;
        BuiltInEffects.register(types, host, names, protection, relations, new ProjectileStats());
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog = Catalog.load(folder, ProjectileCatalogTest::projectiles, types, new TestMaterials(), logger);
    }

    /**
     * Runs the effects of the shipped {@code id} at level 1 for an arrow Steve shot that struck {@code struck} at the
     * landing spot, as the hit of the aimed arrow of a shot, whose damage is 6; returns the calls, then
     * {@code hit <struck> <damage>} when an effect changed the damage of the hit, and then the notes.
     */
    private List<String> shoot(String id, LivingEntity struck) {
        TriggerBinding binding = catalog.enchantments().find(id).orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
        assertThat(binding.options().get(BuiltInTriggers.PER_HIT)).isEqualTo("shot");
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.PROJECTILE_HIT, steve, id, 1, null)
            .set(Keys.PLACE, landing.clone()).set(Keys.VICTIM, struck), new Budget(16, 64));
        calls.clear();
        DamageBox hit = new DamageBox(6);
        activation.set(Keys.DAMAGE, hit);
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        List<String> lines = new ArrayList<>(calls);
        if (hit.changed()) {
            lines.add("hit " + struck.getName() + " " + hit.result());
        }
        lines.addAll(TestActivations.notes(activation));
        return lines;
    }

    @Test
    void boomAndLightningHurtOnlyTheLivingFoesInTheOpenAroundADisplayRoomAVillageAndACureStation() throws Exception {
        load();
        Zombie struck = at(mob(Zombie.class, "struck"), 0);
        at(mob(ArmorStand.class, "stand"), 0.5);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        for (Class<? extends Entity> type : List.of(ItemFrame.class, Painting.class, EnderCrystal.class, Item.class,
            ExperienceOrb.class, Boat.class, Minecart.class)) {
            at(mock(type), 0.5);
        }
        at(mob(Villager.class, "farmer"), 1);
        at(mob(Cow.class, "cow"), 1);
        at(mob(IronGolem.class, "golem"), 1);
        ZombieVillager patient = at(mob(ZombieVillager.class, "patient"), 1);
        when(patient.isConverting()).thenReturn(true);
        Husk named = at(mob(Husk.class, "named"), 1);
        when(named.customName()).thenReturn(Component.text("Bob"));
        Wolf pet = at(mob(Wolf.class, "pet"), 1);
        UUID owner = steve.getUniqueId();
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        at(alex, 1);
        walled.add(at(mob(Zombie.class, "walled"), 1.2));
        at(mob(Zombie.class, "open"), 1.5);
        at(mob(Player.class, "Bob"), 1.8);
        at(mob(Zombie.class, "far"), 2.5);
        String kept = "area_damage left 2 mobs near the landing spot that are named, leashed, in a boat or minecart,"
            + " converting or kept from despawning.";
        String friend = "1 friend near the landing spot was spared.";
        String behind = "1 entity near the landing spot was behind a block, so area_damage did not reach it.";

        assertThat(shoot("boom", struck)).containsExactly("explosion", "damage open", "damage Bob", "damage far",
            "hit struck 11.0", kept, friend, behind);
        assertThat(shoot("lightning", struck)).containsExactly("lightning", "damage open", "damage Bob",
            "hit struck 11.0", kept, friend, behind);
    }

    @Test
    void anArrowInAnArmorStandHurtsNothing() throws Exception {
        load();
        ArmorStand stand = at(mob(ArmorStand.class, "stand"), 0);
        at(mob(Mannequin.class, "mannequin"), 0.5);
        at(mock(ItemFrame.class), 0.5);
        at(mob(Villager.class, "librarian"), 1);

        assertThat(shoot("boom", stand)).containsExactly("explosion", "The entity struck is not one area_damage"
            + " reaches with foes: hostile, so it took no area damage.", "No entity within 3 blocks of the landing"
            + " spot was reached besides the one struck.");
    }
}
