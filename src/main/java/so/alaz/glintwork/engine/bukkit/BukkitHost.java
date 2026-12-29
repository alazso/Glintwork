package so.alaz.glintwork.engine.bukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.taffy.platform.Scheduler;

/** Does what the built-in effects ask for on the running server. */
public final class BukkitHost implements Host {

    /** How far below the top of a bounding box the upper line of sight ends, so a ceiling above does not stop it. */
    private static final double TOP_MARGIN = 0.05;
    /** How far beyond the radius the search box reaches before each entity's box is measured. */
    private static final double SEARCH_MARGIN = 2;
    /** The volume of the sound of an explosion, as the server plays it for one. */
    private static final float EXPLOSION_VOLUME = 4;
    /** The metadata key plugins such as Citizens set on an entity that stands for a non-player character. */
    private static final String NPC = "NPC";
    /** How many riders deep the riders of a mount are read. */
    private static final int DEEPEST_RIDE = 8;
    /**
     * The blocks that light a fire again on an entity inside them on every tick. The server ties that to these blocks
     * themselves, not to the {@code fire} block tag a data pack may change.
     */
    private static final Set<Material> IGNITING =
        EnumSet.of(Material.FIRE, Material.SOUL_FIRE, Material.LAVA, Material.LAVA_CAULDRON);
    /** How far a bounding box must reach into a block space for the entity to be inside its block, in blocks. */
    private static final double INSIDE = 1.0e-5;
    /**
     * For each potion effect type, the keys of the entity type tags that can list the types never taking it, in the
     * order they are tried. Paper 26.3 has {@code ignores_poison_and_regen} for poison and regeneration; Paper 26.4.1
     * has {@code immune_to_poison}, {@code immune_to_regeneration}, {@code immune_to_weakness} and
     * {@code immune_to_freezing} and no {@code ignores_poison_and_regen}. Wither has no entry: a world setting of
     * Paper can give it to the types {@code immune_to_wither} lists.
     */
    private static final Map<String, List<String>> IMMUNITY_TAGS = Map.of(
        "poison", List.of("immune_to_poison", "ignores_poison_and_regen"),
        "regeneration", List.of("immune_to_regeneration", "ignores_poison_and_regen"),
        "weakness", List.of("immune_to_weakness"),
        "freezing", List.of("immune_to_freezing"),
        "infested", List.of("immune_to_infested"),
        "oozing", List.of("immune_to_oozing"));

    private final Scheduler scheduler;
    private final Supplier<ItemGroups> groups;
    private final Function<UUID, @Nullable UUID> summoned;
    private final Function<NamespacedKey, @Nullable Tag<EntityType>> entityTags;
    /** The immunity tag of each potion effect type read so far, empty for a type the server has none for. */
    private final Map<String, Optional<Tag<EntityType>>> immunities = new ConcurrentHashMap<>();

    /**
     * @param scheduler runs a change of velocity on the tick after the event
     * @param groups gives the item groups in effect
     * @param summoned the id of the player the entity with an id fights for as an ally a summon called, or
     *     {@code null} for any other entity; callable from any thread
     */
    public BukkitHost(Scheduler scheduler, Supplier<ItemGroups> groups, Function<UUID, @Nullable UUID> summoned) {
        this(scheduler, groups, summoned, key -> Bukkit.getTag(Tag.REGISTRY_ENTITY_TYPES, key, EntityType.class));
    }

    /**
     * @param entityTags the server's entity type tag of a key, or {@code null} when the server has none; callable
     *     from any thread
     */
    BukkitHost(Scheduler scheduler, Supplier<ItemGroups> groups, Function<UUID, @Nullable UUID> summoned,
               Function<NamespacedKey, @Nullable Tag<EntityType>> entityTags) {
        this.scheduler = scheduler;
        this.groups = groups;
        this.summoned = summoned;
        this.entityTags = entityTags;
    }

    private static @Nullable PotionEffectType potionType(String id) {
        return Registry.MOB_EFFECT.get(NamespacedKey.minecraft(id));
    }

    @Override
    public boolean owned(LivingEntity entity) {
        return Bukkit.isOwnedByCurrentRegion(entity);
    }

    @Override
    public boolean potion(LivingEntity target, String type, int amplifier, int ticks) {
        PotionEffectType potion = potionType(type);
        return potion != null && give(target, new PotionEffect(potion, ticks, amplifier));
    }

    /**
     * Gives {@code target} {@code effect} and tells whether its effect of that type changed, a hidden weaker one
     * included. {@code addPotionEffect} returns true on 26.1.2 whatever the server did, so the effect is read before
     * and after. An effect given while {@code target} ticks its own effects is added after that tick and reads as
     * unchanged.
     */
    static boolean give(LivingEntity target, PotionEffect effect) {
        PotionEffect before = target.getPotionEffect(effect.getType());
        target.addPotionEffect(effect);
        return !Objects.equals(before, target.getPotionEffect(effect.getType()));
    }

    @Override
    public int potionLeft(LivingEntity target, String type, int amplifier) {
        PotionEffectType potion = potionType(type);
        return potion == null ? 0 : left(target.getPotionEffect(potion), amplifier);
    }

    /**
     * The ticks left of {@code effect} and the effects it hides at {@code amplifier} or higher, the most of them;
     * {@link Integer#MAX_VALUE} for one without end, and 0 when none is.
     */
    static int left(@Nullable PotionEffect effect, int amplifier) {
        int most = 0;
        for (PotionEffect each = effect; each != null; each = each.getHiddenPotionEffect()) {
            if (each.getAmplifier() >= amplifier) {
                most = Math.max(most, each.isInfinite() ? Integer.MAX_VALUE : each.getDuration());
            }
        }
        return most;
    }

    /**
     * The undead and the other types a tag of the server lists never take the effects that tag names. The tag of a
     * type is read from the server once, as the first of its keys the server has.
     */
    @Override
    public boolean ignores(LivingEntity target, String type) {
        return immunities.computeIfAbsent(type, each -> Optional.ofNullable(immunity(each, entityTags)))
            .map(tag -> tag.isTagged(target.getType())).orElse(false);
    }

    /**
     * The entity type tag that lists the types never taking the potion effect {@code type}: the first of its keys
     * {@code tags} has, or {@code null} when it has none or {@code type} has no such tag.
     */
    static @Nullable Tag<EntityType> immunity(String type, Function<NamespacedKey, @Nullable Tag<EntityType>> tags) {
        for (String key : IMMUNITY_TAGS.getOrDefault(type, List.of())) {
            Tag<EntityType> tag = tags.apply(NamespacedKey.minecraft(key));
            if (tag != null) {
                return tag;
            }
        }
        return null;
    }

    @Override
    public boolean beneficial(String type) {
        PotionEffectType potion = potionType(type);
        return potion != null && potion.getEffectCategory() == PotionEffectType.Category.BENEFICIAL;
    }

    @Override
    public void cleanse(LivingEntity target, Collection<String> types) {
        for (String type : types) {
            PotionEffectType potion = potionType(type);
            if (potion != null) {
                target.removePotionEffect(potion);
            }
        }
    }

    @Override
    public double heal(LivingEntity target, double amount) {
        if (target.isDead() || amount <= 0 || full(target)) {
            return 0;
        }
        double before = target.getHealth();
        target.heal(amount);
        return Math.max(0, target.getHealth() - before);
    }

    /**
     * Whether {@code entity} is at its maximum health. The server keeps health as a float, at most the float of the
     * maximum, so the maximum is compared as a float too.
     */
    private static boolean full(LivingEntity entity) {
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        return entity.getHealth() >= (float) (health == null ? 0 : health.getValue());
    }

    @Override
    public boolean feed(LivingEntity target, int food, double saturation) {
        if (!(target instanceof Player player)) {
            return false;
        }
        int hunger = player.getFoodLevel();
        float filled = player.getSaturation();
        player.setFoodLevel(Math.min(20, hunger + food));
        player.setSaturation((float) Math.min(player.getFoodLevel(), filled + saturation));
        return player.getFoodLevel() > hunger || player.getSaturation() > filled;
    }

    @Override
    public void damage(LivingEntity target, double amount, LivingEntity cause, @Nullable Location from) {
        if (!target.isDead() && amount > 0) {
            if (from == null) {
                target.damage(amount, cause);
            } else {
                target.damage(amount, attack(cause, from));
            }
        }
    }

    /**
     * The damage of an attack of {@code cause}, a player's or a mob's as the server makes it for a hit, whose damage
     * location is {@code from}: the knockback of the hit points away from it.
     */
    public static DamageSource attack(LivingEntity cause, Location from) {
        return DamageSource.builder(cause instanceof HumanEntity ? DamageType.PLAYER_ATTACK : DamageType.MOB_ATTACK)
            .withCausingEntity(cause).withDirectEntity(cause).withDamageLocation(from).build();
    }

    @Override
    public void ignite(LivingEntity target, int ticks) {
        target.setFireTicks(Math.max(target.getFireTicks(), ticks));
    }

    @Override
    public int burnTicks(LivingEntity target, int ticks) {
        AttributeInstance burning = target.getAttribute(Attribute.BURNING_TIME);
        return burned(ticks, burning == null ? 1 : burning.getValue());
    }

    /** {@code ticks} times {@code burning}, the burning time of an entity, rounded up. */
    static int burned(int ticks, double burning) {
        return (int) Math.ceil(ticks * burning);
    }

    @Override
    public int fireTicks(LivingEntity target) {
        return target.getFireTicks();
    }

    @Override
    public boolean fireResistant(LivingEntity target) {
        return target.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE);
    }

    @Override
    public boolean wet(LivingEntity target) {
        return target.isInWaterOrRainOrBubbleColumn() || target.isInPowderedSnow();
    }

    @Override
    public boolean inFire(LivingEntity target) {
        if (target.isInLava()) {
            return true;
        }
        World world = target.getWorld();
        return fireIn(world, target.getBoundingBox(),
            (cx, cz) -> Bukkit.isOwnedByCurrentRegion(world, cx, cz) && world.isChunkLoaded(cx, cz));
    }

    /**
     * Whether a block of {@link #IGNITING} takes up a block space that {@code box} reaches more than {@link #INSIDE}
     * into, so a space the box only touches on a face does not count.
     *
     * @param usable whether the chunk at the chunk coordinates x and z may be read; the spaces of a chunk it refuses
     *     count as none
     */
    static boolean fireIn(World world, BoundingBox box, BiPredicate<Integer, Integer> usable) {
        int fromX = Location.locToBlock(box.getMinX() + INSIDE);
        int toX = Location.locToBlock(box.getMaxX() - INSIDE);
        int fromY = Location.locToBlock(box.getMinY() + INSIDE);
        int toY = Location.locToBlock(box.getMaxY() - INSIDE);
        int fromZ = Location.locToBlock(box.getMinZ() + INSIDE);
        int toZ = Location.locToBlock(box.getMaxZ() - INSIDE);
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                if (!usable.test(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = fromY; y <= toY; y++) {
                    if (IGNITING.contains(world.getType(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void extinguish(LivingEntity target) {
        target.setFireTicks(0);
    }

    /**
     * The velocity is set on the next tick of the target: the knockback of the hit that is being handled would
     * replace a velocity set now.
     */
    @Override
    public void knock(LivingEntity target, @Nullable LivingEntity from, double away, double up) {
        Vector push = new Vector();
        if (from != null && away != 0) {
            push = target.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
            if (push.lengthSquared() < 1.0e-6) {
                push = from.getLocation().getDirection().setY(0);
            }
            if (push.lengthSquared() >= 1.0e-6) {
                push.normalize().multiply(away);
            }
        }
        Vector horizontal = push;
        scheduler.entity(target, () -> {
            Vector velocity = target.getVelocity();
            velocity.setX(horizontal.getX()).setZ(horizontal.getZ());
            if (up != 0) {
                velocity.setY(up);
            }
            target.setVelocity(velocity);
        });
    }

    @Override
    public void lightning(LivingEntity target) {
        target.getWorld().strikeLightningEffect(target.getLocation());
    }

    @Override
    public void lightning(Location place) {
        place.getWorld().strikeLightningEffect(place);
    }

    /** The pitch varies as the server varies it for an explosion. */
    @Override
    public void explosion(Location place) {
        World world = place.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        world.spawnParticle(Particle.EXPLOSION_EMITTER, place, 1);
        world.playSound(place, "entity.generic.explode", SoundCategory.BLOCKS, EXPLOSION_VOLUME,
            (1 + (random.nextFloat() - random.nextFloat()) * 0.2f) * 0.7f);
    }

    @Override
    public Location middle(LivingEntity entity) {
        return entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
    }

    /**
     * On Folia the nearby search may return entities of a neighbouring region; those are tested for ownership before
     * anything else of them is read, and are appended unread.
     */
    @Override
    public Collection<LivingEntity> near(LivingEntity center, double radius) {
        Location middle = center.getLocation();
        double widest = radius * radius;
        List<Found> owned = new ArrayList<>();
        List<LivingEntity> foreign = new ArrayList<>();
        for (LivingEntity entity : middle.getNearbyLivingEntities(radius)) {
            if (!Bukkit.isOwnedByCurrentRegion(entity)) {
                foreign.add(entity);
            } else if (!entity.isDead()) {
                double distance = entity.getLocation().distanceSquared(middle);
                if (distance <= widest) {
                    owned.add(new Found(entity, distance));
                }
            }
        }
        owned.sort(Comparator.comparingDouble(Found::distance));
        List<LivingEntity> near = new ArrayList<>(owned.size() + foreign.size());
        for (Found found : owned) {
            near.add(found.entity());
        }
        near.addAll(foreign);
        return near;
    }

    /**
     * The search asks the world for the living entities in a box {@link #SEARCH_MARGIN} wider than the radius, then
     * {@link Nearby#within} measures the owned ones.
     */
    @Override
    public Collection<LivingEntity> near(Location place, double radius) {
        return Nearby.within(place, radius, place.getWorld().getNearbyLivingEntities(place, radius + SEARCH_MARGIN),
            Bukkit::isOwnedByCurrentRegion);
    }

    /** An ally a summon called for {@code actor} is its own, whatever else it is; of it, only the id is read. */
    @Override
    public Standing standing(LivingEntity actor, LivingEntity found) {
        return actor.getUniqueId().equals(summoned.apply(found.getUniqueId())) ? new Standing(Standing.Kind.OWN, false)
            : Nearby.standing(actor, found);
    }

    @Override
    public boolean clear(Location from, LivingEntity to) {
        World world = from.getWorld();
        if (world == null || !world.equals(to.getWorld())) {
            return false;
        }
        BoundingBox box = to.getBoundingBox();
        Vector start = from.toVector();
        Vector middle = box.getCenter();
        Vector top = new Vector(middle.getX(), box.getMaxY() - TOP_MARGIN, middle.getZ());
        return free(world, start, middle) || free(world, start, top);
    }

    /**
     * Whether the line from {@code start} to {@code end} crosses only loaded chunks the calling thread owns and no
     * block that has a collision box.
     */
    private static boolean free(World world, Vector start, Vector end) {
        int fromX = (int) Math.floor(Math.min(start.getX(), end.getX())) >> 4;
        int toX = (int) Math.floor(Math.max(start.getX(), end.getX())) >> 4;
        int fromZ = (int) Math.floor(Math.min(start.getZ(), end.getZ())) >> 4;
        int toZ = (int) Math.floor(Math.max(start.getZ(), end.getZ())) >> 4;
        for (int cx = fromX; cx <= toX; cx++) {
            for (int cz = fromZ; cz <= toZ; cz++) {
                if (!Bukkit.isOwnedByCurrentRegion(world, cx, cz) || !world.isChunkLoaded(cx, cz)) {
                    return false;
                }
            }
        }
        Vector direction = end.clone().subtract(start);
        double length = direction.length();
        return length < 1.0e-6 || world.rayTraceBlocks(start.toLocation(world), direction.multiply(1 / length),
            length, FluidCollisionMode.NEVER, true) == null;
    }

    @Override
    public boolean spectating(LivingEntity entity) {
        return entity instanceof Player player && player.getGameMode() == GameMode.SPECTATOR;
    }

    @Override
    public boolean hidden(LivingEntity viewer, LivingEntity entity) {
        return viewer instanceof Player player && !player.canSee(entity);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean vanished(LivingEntity entity) {
        return entity instanceof Player
            && entity.getMetadata("vanished").stream().anyMatch(MetadataValue::asBoolean);
    }

    @Override
    public boolean character(LivingEntity entity) {
        return entity.hasMetadata(NPC);
    }

    @Override
    public boolean permitted(LivingEntity entity, String node) {
        return entity instanceof Player player && player.isPermissionSet(node) && player.hasPermission(node);
    }

    @Override
    public void message(LivingEntity target, String text, boolean actionBar, Map<String, String> placeholders) {
        TagResolver[] tags = placeholders.entrySet().stream()
            .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toArray(TagResolver[]::new);
        Component message = MiniMessage.miniMessage().deserialize(text, tags);
        if (actionBar) {
            target.sendActionBar(message);
        } else {
            target.sendMessage(message);
        }
    }

    @Override
    public void sound(LivingEntity target, String sound, double volume, double pitch) {
        target.getWorld().playSound(target.getLocation(), sound, (float) volume, (float) pitch);
    }

    @Override
    public void particle(LivingEntity target, String particle, int count) {
        for (Particle known : Particle.values()) {
            if (known.getDataType() == Void.class && known.getKey().getKey().equals(particle)) {
                target.getWorld().spawnParticle(known, target.getLocation().add(0, target.getHeight() / 2, 0), count,
                    0.3, 0.4, 0.3, 0.02);
                return;
            }
        }
    }

    @Override
    public double health(LivingEntity entity) {
        return entity.getHealth();
    }

    @Override
    public double healthPercent(LivingEntity entity) {
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        return percent(entity.getHealth(), health == null ? 0 : health.getValue());
    }

    /**
     * {@code health} as a percentage of {@code maximum}, 0 for a maximum of 0 or less. The server keeps health as a
     * float, at most the float of the maximum, so the maximum is taken as a float and full health is exactly 100.
     */
    static double percent(double health, double maximum) {
        double most = (float) maximum;
        return most <= 0 ? 0 : 100 * health / most;
    }

    @Override
    public boolean sneaking(LivingEntity entity) {
        return entity.isSneaking();
    }

    @Override
    public boolean crouching(LivingEntity entity) {
        return entity.isSneaking() && entity.getPose() == Pose.SNEAKING && !entity.isInsideVehicle();
    }

    @Override
    public double fallDistance(LivingEntity entity) {
        return entity.getFallDistance();
    }

    @Override
    public int food(LivingEntity entity) {
        return entity instanceof Player player ? player.getFoodLevel() : -1;
    }

    @Override
    public String type(LivingEntity entity) {
        return typeOf(entity);
    }

    /** The id of the entity type of {@code entity} without its namespace, such as {@code zombie}. */
    static String typeOf(LivingEntity entity) {
        return entity.getType().getKey().getKey();
    }

    @Override
    public String world(LivingEntity entity) {
        return entity.getWorld().getName();
    }

    @Override
    public boolean holds(LivingEntity entity, Slot slot, Collection<String> names) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) {
            return false;
        }
        ItemStack item = equipment.getItem(EquipmentReader.bukkit(slot));
        return !item.isEmpty() && groups.get().matches(names, ServerMaterials.id(item.getType()));
    }

    @Override
    public boolean itemIn(String type, Collection<String> names) {
        NamespacedKey key = NamespacedKey.fromString(type);
        return key != null && groups.get().matches(names, key.getKey());
    }

    @Override
    public boolean blockIn(Block block, Collection<String> names) {
        return typeIn(ServerMaterials.id(block.getType()), names);
    }

    @Override
    public boolean typeIn(String type, Collection<String> names) {
        ItemGroups current = groups.get();
        return names.stream().anyMatch(group -> current.holdsBlock(group, type));
    }

    @Override
    public boolean entityIn(String type, Collection<String> names) {
        ItemGroups current = groups.get();
        return names.stream().anyMatch(group -> current.holdsEntity(group, type));
    }

    @Override
    public List<String> riderTypes(LivingEntity entity) {
        List<String> types = new ArrayList<>();
        addRiders(entity, 1, types);
        return types;
    }

    /**
     * Adds to {@code types} the type id of each rider of {@code mount}, each followed by those of its own riders, down
     * to {@link #DEEPEST_RIDE} riders deep.
     *
     * @param depth how many riders deep the riders of {@code mount} are, 1 for the riders of the entity asked about
     */
    private static void addRiders(Entity mount, int depth, List<String> types) {
        for (Entity rider : mount.getPassengers()) {
            types.add(rider.getType().getKey().getKey());
            if (depth < DEEPEST_RIDE) {
                addRiders(rider, depth + 1, types);
            }
        }
    }

    /** An entity found nearby and its squared distance from the center. */
    private record Found(LivingEntity entity, double distance) {
    }
}
