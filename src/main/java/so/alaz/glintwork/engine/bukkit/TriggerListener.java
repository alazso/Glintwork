package so.alaz.glintwork.engine.bukkit;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.CatchBox;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.DeathBox;
import so.alaz.glintwork.engine.DigBox;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.OpenEvents;
import so.alaz.glintwork.engine.Pending;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.Scheduler;

/**
 * Turns server events into triggers. A cancelled event fires nothing, and neither does a subclass of
 * {@link BlockBreakEvent} or {@link BlockDamageEvent}, which plugins fire to test whether a player may break or dig a
 * block. On the damage triggers, projectile_launch, projectile_hit on a block, block_break, block_drop, block_use,
 * block_damage, kill and death, the effects that act on the world are held until Glintwork's MONITOR handler and run
 * only when the hit, the shot, the landing, the break, the drop, the use, the dig or the death stands. The held
 * effects of a shot from a bow or crossbow wait for the MONITOR handler of the launch event of its projectile. The
 * hits of a MultiArrow extra arrow on a block, and on an entity it does not strike, are cancelled before any other
 * plugin sees them, and so are the vibrations of one stuck in a block. Every handler runs on the thread of its event,
 * which owns the entities it reads. The kill trigger of a killer that thread does not own runs on the thread of the
 * killer once the death stands, and changes neither the drops nor the XP of the death. The item of a catch from the
 * water may be grown at HIGH, before the server adds it.
 */
public final class TriggerListener implements Listener {

    private static final String HIT = "hit";
    private static final String DAMAGE = "damage";
    private static final String LAUNCH = "launch";
    private static final String LANDING = "landing";
    private static final String BREAK = "break";
    private static final String DROP = "drop";
    private static final String USE = "use";
    private static final String DEATH = "death";
    private static final String DIG = "dig";
    private static final String CLICK = "click";
    private static final String SNEAK = "sneak";
    private static final String MOVE = "move";
    private static final String REEL = "reel";
    /** The states of a fishing event in which the line is reeled in. */
    private static final Set<PlayerFishEvent.State> REELS = EnumSet.of(PlayerFishEvent.State.CAUGHT_FISH,
        PlayerFishEvent.State.CAUGHT_ENTITY, PlayerFishEvent.State.IN_GROUND, PlayerFishEvent.State.FAILED_ATTEMPT,
        PlayerFishEvent.State.REEL_IN);
    /** The entity type of a player, as {@link BukkitHost#typeOf} gives it. */
    private static final String PLAYER = "player";
    /** How long a MultiArrow extra arrow stays after it lands on a block: one tick. */
    private static final Duration EXTRA_STAYS = Duration.ofMillis(50);
    /**
     * The age in ticks a MultiArrow extra arrow takes when it lands on a block. The server despawns an arrow in a block
     * once its age reaches the arrow despawn rate, and saves the age as a short.
     */
    private static final int EXTRA_AGE = Short.MAX_VALUE - 1;

    /**
     * What a trigger handler keeps for one event until its MONITOR handler.
     *
     * @param pending the activations of the event
     * @param damage the damage of a hit, or {@code null} for another event
     * @param drops what block_drop did to the drops, or {@code null} for another event
     */
    private record Open(Pending pending, @Nullable DamageBox damage, BukkitDrops.@Nullable Shaped drops) {

        private void abandon() {
            pending.abandon();
        }
    }

    /**
     * What projectile_launch keeps for one projectile until the MONITOR handler of its launch event.
     *
     * @param pending the activations of the launch
     * @param projectile the projectile the launch captured
     */
    private record Launch(Pending pending, AbstractArrow projectile) {

        private void abandon() {
            pending.abandon();
        }
    }

    /**
     * What move_block keeps for one move until its MONITOR handler.
     *
     * @param pending the activations of the move
     * @param into where the move went when the trigger fired
     * @param at where the player was when the trigger fired
     */
    private record Move(Pending pending, Location into, Location at) {

        private void abandon() {
            pending.abandon();
        }

        /**
         * Whether the move stood as the trigger fired for it: {@code to} is in the same world and block as
         * {@link #into}, and the player, now at {@code now}, was not moved by a plugin since.
         */
        private boolean stands(Location to, Location now) {
            return to.getWorld() == into.getWorld() && to.getBlockX() == into.getBlockX()
                && to.getBlockY() == into.getBlockY() && to.getBlockZ() == into.getBlockZ()
                && now.getWorld() == at.getWorld() && now.getX() == at.getX() && now.getY() == at.getY()
                && now.getZ() == at.getZ();
        }
    }

    /**
     * What kill and death keep for one death until its MONITOR handler.
     *
     * @param pending the activations of the death
     * @param box what the effects of the kill asked of the death, or {@code null} when no kill ran on this thread
     * @param far starts the kill trigger of a killer the thread of the death does not own on the thread of the
     *     killer, or {@code null} when there is none to start
     */
    private record Death(Pending pending, @Nullable DeathBox box, @Nullable Runnable far) {

        private void abandon() {
            pending.abandon();
        }
    }

    private final Pipeline pipeline;
    private final EquipmentReader equipment;
    private final Supplier<EnchantmentRegistry> registry;
    private final Scheduler scheduler;
    private final BiFunction<Player, Block, @Nullable BlockFace> digs;
    private final BukkitDrops drops;
    private final Extras extras;
    private final ProjectileStats stats;
    private final FriendTrace friends;
    private final BukkitDeaths deathDrops;
    private final DeathStats deaths;
    private final Predicate<UUID> summoned;
    private final OpenEvents<Open> open = new OpenEvents<>(Open::abandon, System::nanoTime);
    private final OpenEvents<Open> clicks = new OpenEvents<>(Open::abandon, System::nanoTime);
    private final OpenEvents<Move> moves = new OpenEvents<>(Move::abandon, System::nanoTime);
    private final OpenEvents<Launch> launches = new OpenEvents<>(Launch::abandon, System::nanoTime);
    private final OpenEvents<Death> dying = new OpenEvents<>(Death::abandon, System::nanoTime);
    private final ThreadLocal<Volleys> volleys = ThreadLocal.withInitial(Volleys::new);

    /**
     * @param pipeline runs the enchantments
     * @param equipment reads what an entity wears
     * @param registry gives the enchantments in effect
     * @param scheduler runs the kill trigger on the thread of a killer the thread of the death does not own once the
     *     death stands, and removes a MultiArrow extra arrow after it lands
     * @param digs takes the face a player was digging a block from, or gives {@code null} when the player did not
     *     dig it
     * @param drops reads the facts of a block drop, applies the drop transforms and counts them
     * @param extras tells whom a MultiArrow extra arrow strikes
     * @param stats counts the shots captured and left uncaptured, the hits and landings of the captured projectiles,
     *     and the hits and removals of the extra arrows
     * @param friends finds the friends the projectiles of a shot reach, for projectile_friend
     * @param deathDrops reads the facts of a death and adds the head and the XP the effects of a kill ask for
     * @param deaths counts what the effects of kills changed on deaths, and the kills of a killer another thread owns
     * @param summoned tells whether the entity with an id is an ally a summon called, whose death starts neither
     *     kill nor death
     */
    public TriggerListener(Pipeline pipeline, EquipmentReader equipment, Supplier<EnchantmentRegistry> registry,
                           Scheduler scheduler, BiFunction<Player, Block, @Nullable BlockFace> digs,
                           BukkitDrops drops, Extras extras, ProjectileStats stats, FriendTrace friends,
                           BukkitDeaths deathDrops, DeathStats deaths, Predicate<UUID> summoned) {
        this.pipeline = pipeline;
        this.equipment = equipment;
        this.registry = registry;
        this.scheduler = scheduler;
        this.digs = digs;
        this.drops = drops;
        this.extras = extras;
        this.stats = stats;
        this.friends = friends;
        this.deathDrops = deathDrops;
        this.deaths = deaths;
        this.summoned = summoned;
    }

    private void fire(String trigger, LivingEntity actor, Consumer<Activation> seed) {
        if (pipeline.wants(trigger)) {
            pipeline.fire(trigger, actor, equipment.held(actor), seed);
        }
    }

    private void fire(String trigger, LivingEntity actor, Pending pending, Consumer<Activation> seed) {
        if (pipeline.wants(trigger)) {
            pipeline.fire(trigger, actor, equipment.held(actor), pending, seed);
        }
    }

    /**
     * The events whose held effects wait for their MONITOR handler, on every thread, launches, deaths, clicks and
     * moves included.
     */
    public long held() {
        return open.held() + launches.held() + dying.held() + clicks.held() + moves.held();
    }

    /**
     * The damage {@code event} lands with before shields and armor: its damage less the part an earlier hit within
     * the hurt time already dealt.
     */
    @SuppressWarnings("deprecation")
    static double landed(EntityDamageEvent event) {
        double damage = event.getDamage();
        if (event.isApplicable(EntityDamageEvent.DamageModifier.INVULNERABILITY_REDUCTION)) {
            damage += event.getDamage(EntityDamageEvent.DamageModifier.INVULNERABILITY_REDUCTION);
        }
        return Math.max(0, damage);
    }

    /** Whether {@code shooter} left the server, died or was removed after it launched a projectile. */
    public static boolean gone(LivingEntity shooter) {
        return shooter instanceof Player player ? !player.isOnline() : !shooter.isValid();
    }

    private static @Nullable LivingEntity shooter(Projectile projectile) {
        return projectile.getShooter() instanceof LivingEntity shooter && Bukkit.isOwnedByCurrentRegion(shooter)
            && !gone(shooter) ? shooter : null;
    }

    /**
     * Counts a hit of {@code projectile} that starts nothing because it carries a shot record and another thread owns
     * its living shooter. Reads nothing of the shooter but who owns it.
     */
    private void countFar(Projectile projectile) {
        if (ShotData.has(projectile) && projectile.getShooter() instanceof LivingEntity shooter
            && !Bukkit.isOwnedByCurrentRegion(shooter)) {
            stats.farFromShooter();
        }
    }

    /** The middle of the bounding box of {@code entity}, as a new location. */
    private static Location middle(Entity entity) {
        return entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
    }

    /**
     * The damage triggers: melee_hit and projectile_hit for the attacker, then damage_taken for the victim. The
     * effects that change the hit run here and the event takes their result; the others wait for
     * {@link #onDamageOutcome}. A hit of a captured projectile whose shooter another thread owns starts no
     * projectile_hit and is counted.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event instanceof ProtectionProbe || !(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        DamageBox damage = new DamageBox(event.getDamage());
        String cause = event.getCause().name().toLowerCase(Locale.ROOT);
        Entity damager = event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        LivingEntity attacker = damager instanceof LivingEntity living ? living
            : damager instanceof Projectile projectile ? shooter(projectile) : null;
        Pending pending = pipeline.pending(event instanceof EntityDamageByEntityEvent ? HIT : DAMAGE);
        try {
            if (attacker != null && attacker == damager
                && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                fire("melee_hit", attacker, pending, activation -> activation.set(Keys.EVENT, (Event) event)
                    .set(Keys.VICTIM, victim).set(Keys.DAMAGE, damage).set(Keys.CAUSE, cause)
                    .set(Keys.PLACE, middle(victim)));
            }
            if (damager instanceof AbstractArrow projectile && pipeline.listens("projectile_hit")) {
                if (attacker == null) {
                    countFar(projectile);
                } else {
                    ShotData.Captured shot = ShotData.read(projectile, registry.get());
                    if (!shot.enchants().isEmpty()) {
                        pipeline.fire("projectile_hit", attacker, List.of(new Held(null, shot.enchants())), pending,
                            activation -> activation.set(Keys.EVENT, (Event) event).set(Keys.VICTIM, victim)
                                .set(Keys.DAMAGE, damage).set(Keys.CAUSE, cause).set(Keys.PROJECTILE, projectile)
                                .set(Keys.SHOT, shot.shot()).set(Keys.TURNS, ShotData.turns(projectile))
                                .set(Keys.PLACE, projectile.getLocation()));
                    }
                }
            }
            double finalShare = event.getDamage() <= 0 ? 1
                : Math.max(0, Math.min(1, event.getFinalDamage() / event.getDamage()));
            fire("damage_taken", victim, pending, activation -> {
                activation.set(Keys.EVENT, (Event) event).set(Keys.DAMAGE, damage).set(Keys.CAUSE, cause)
                    .set(Keys.FINAL_SHARE, finalShare);
                if (attacker != null) {
                    activation.set(Keys.ATTACKER, attacker);
                }
                if (damager != null) {
                    activation.set(Keys.DAMAGER, damager);
                }
            });

            if (damage.changed()) {
                event.setDamage(damage.result());
            }
            if (damage.cancelled()) {
                event.setCancelled(true);
            }
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, damage, null));
            }
        }
    }

    /**
     * Runs or drops what the damage triggers held for this hit, and lets the tamed animals of a player turn on a friend
     * again once a melee hit of the player on a living entity other than an armor stand stands, as the server then
     * counts the entity hit as the last one the player hurt. MONITOR runs after every plugin that may cancel the hit
     * and before the server applies it, and receives a cancelled hit too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDamageOutcome(EntityDamageEvent event) {
        if (event instanceof ProtectionProbe) {
            return;
        }
        if (event instanceof EntityDamageByEntityEvent hit) {
            friends.melee(hit);
        }
        Open kept = open.take(event);
        if (kept == null) {
            return;
        }
        Objects.requireNonNull(kept.damage(), "damage").settle(landed(event));
        kept.pending().settle(event.isCancelled());
    }

    /**
     * Whether a launch may be captured: nothing stands by and an enchantment in effect answers a shot, a hit or a
     * friend reached.
     */
    private boolean capturing() {
        return !pipeline.standingBy()
            && (pipeline.listens("projectile_launch") || pipeline.listens("projectile_hit")
                || pipeline.listens(BuiltInTriggers.PROJECTILE_FRIEND));
    }

    /**
     * projectile_launch for an arrow or spectral arrow a bow or crossbow shoots, and the capture of the launcher's
     * enchantments on it. A firework rocket a crossbow shoots carries nothing and is counted, and so is the shot of a
     * mob whose enchantments are left off because mobs use none. Its conditions and chance are decided here; its
     * effects that act on the world wait for the launch of the arrow, in {@link #onLaunchOutcome}.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow)) {
            if (event.getProjectile() instanceof Firework) {
                stats.firework();
            }
            return;
        }
        if (!capturing()) {
            return;
        }
        LivingEntity shooter = event.getEntity();
        EquipmentSlot hand = event.getHand();
        Volleys.Grouped grouped = volleys.get().next(shooter.getUniqueId(), shooter.getTicksLived(), hand,
            arrow.getUniqueId());
        launched(event, event, shooter, event.getBow(), hand, arrow, grouped);
    }

    /**
     * Drops what projectile_launch held for a shot a plugin cancelled, or whose arrow a plugin replaced with another
     * projectile or removed, counting it as a shot that never flew, and keeps what it held for a standing shot until
     * the launch event of the arrow. A shot whose projectile is already in the world holds one a plugin spawned and
     * put in place of the arrow before {@link #onShoot} read it, whose launch event has passed, so it counts as
     * replaced. MONITOR runs after every plugin that may cancel the shot, and receives a cancelled shot too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onShootOutcome(EntityShootBowEvent event) {
        Launch kept = launches.take(event);
        if (kept == null) {
            return;
        }
        AbstractArrow projectile = kept.projectile();
        // isDead is false for a projectile the server has not added yet and true once a plugin removed it. isValid is
        // false for the arrow of the bow or crossbow, which the server adds after this event, and true for a
        // projectile already in the world.
        if (event.isCancelled() || event.getProjectile() != projectile || projectile.isDead() || projectile.isValid()) {
            stats.unlaunched(event.isCancelled());
            kept.pending().settle(true);
        } else {
            launches.keep(projectile, kept);
        }
    }

    /**
     * projectile_launch for a thrown trident, and the capture of its enchantments. The trident is a shot of its own,
     * from the hand the thrower was using. Its conditions and chance are decided here; its effects that act on the
     * world wait for {@link #onLaunchOutcome}.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Trident trident && trident.getShooter() instanceof LivingEntity shooter
            && capturing()) {
            launched(event, trident, shooter, trident.getItemStack(), shooter.getActiveItemHand(), trident,
                new Volleys.Grouped(trident.getUniqueId(), false));
        }
    }

    /**
     * Runs or drops what projectile_launch held for this projectile, and starts following an arrow or trident of a
     * standing launch for the friends it reaches. The launch counts as cancelled when a plugin cancelled it or removed
     * the projectile, which the server then does not add, and a cancelled launch that held something is counted as a
     * shot that never flew. MONITOR runs after every plugin that may cancel the launch, and receives a cancelled
     * launch too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onLaunchOutcome(ProjectileLaunchEvent event) {
        // isDead is false for a projectile the server has not added yet and true once a plugin removed it.
        boolean stood = !event.isCancelled() && !event.getEntity().isDead();
        Launch kept = launches.take(event.getEntity());
        if (kept != null) {
            if (!stood) {
                stats.unlaunched(event.isCancelled());
            }
            kept.pending().settle(!stood);
        }
        if (stood && event.getEntity() instanceof AbstractArrow projectile) {
            friends.start(projectile);
        }
    }

    /**
     * projectile_friend for an arrow or trident that strikes a friend of the player who shot it: the damage is
     * cancelled, so {@link #onDamage} starts nothing for it. LOW runs before that handler, and a hit a plugin
     * cancelled earlier still reaches the friend. Any other strike of an arrow a player shot, cancelled or not, lets
     * the tamed animals of the player turn on a friend again.
     */
    @EventHandler(priority = EventPriority.LOW)
    public void onFriendHit(EntityDamageByEntityEvent event) {
        friends.hit(event);
    }

    /**
     * Keeps the tamed animals of a player off a friend whose arrow hit {@link #onFriendHit} cancelled, while the
     * server may still count the friend as the last entity the player hurt, which tamed wolves attack: until another
     * arrow of the player strikes, a melee hit of the player on a living entity other than an armor stand stands,
     * either player leaves or the friend dies. Runs on the thread that owns the animal.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPetTarget(EntityTargetLivingEntityEvent event) {
        friends.target(event);
    }

    /**
     * Lets the tamed animals of a player who left turn on a friend again, and those of every player turn on the
     * player who left. Runs on the thread that owns the player.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onFriendQuit(PlayerQuitEvent event) {
        friends.left(event.getPlayer());
    }

    /**
     * Lets the tamed animals of every player turn again on a player who died. MONITOR runs after every plugin that may
     * cancel the death. Runs on the thread that owns the player.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFriendDeath(PlayerDeathEvent event) {
        friends.died(event.getEntity());
    }

    /**
     * Captures the shot on {@code projectile} and fires projectile_launch, keeping what it held under {@code key}
     * until the next outcome handler of the launch.
     */
    private void launched(Event event, Object key, LivingEntity shooter, @Nullable ItemStack launcher,
                          EquipmentSlot hand, AbstractArrow projectile, Volleys.Grouped grouped) {
        if (launcher == null) {
            return;
        }
        List<StoredEnchant> stored = equipment.shot(shooter, launcher);
        if (stored.isEmpty()) {
            if (!grouped.extra() && equipment.withheld(shooter, launcher)) {
                stats.mobShot();
            }
            return;
        }
        Shot shot = new Shot(grouped.shot(), projectile.getUniqueId(), grouped.extra(), false,
            launcher.getType().getKey().asString());
        ShotData.write(projectile, stored, shot, hand);
        stats.captured(projectile, shot);
        if (!pipeline.listens("projectile_launch")) {
            return;
        }
        Pending pending = pipeline.pending(LAUNCH);
        try {
            pipeline.fire("projectile_launch", shooter, List.of(new Held(EquipmentReader.slot(hand), stored)), pending,
                activation -> activation.set(Keys.EVENT, event).set(Keys.PROJECTILE, projectile).set(Keys.SHOT, shot)
                    .set(Keys.TURNS, ShotData.turns(projectile)));
        } finally {
            if (!pending.isEmpty()) {
                launches.keep(key, new Launch(pending, projectile));
            }
        }
    }

    /**
     * Cancels the hit of a MultiArrow extra arrow on a block, so that no block reacts and no projectile_hit starts,
     * and its hit on an entity it does not strike, so that it flies on. The weapon of an extra arrow that hits a block
     * loses its enchantments first, so that none of them, a data pack's included, acts where it lands. LOWEST runs
     * before every other plugin, and a plugin that ignores cancelled events never sees these hits.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onExtraHit(ProjectileHitEvent event) {
        if (event.getEntity() instanceof AbstractArrow extra && ShotData.made(extra)
            && (event.getHitBlock() != null || !extras.strikes(extra, event.getHitEntity()))) {
            event.setCancelled(true);
            stats.extraPassed(event.getHitBlock() == null);
            if (event.getHitBlock() != null) {
                disarm(extra);
            }
        }
    }

    /** Gives {@code extra} a copy of its weapon without enchantments; a missing or empty weapon stays as it is. */
    private static void disarm(AbstractArrow extra) {
        ItemStack weapon = extra.getWeapon();
        if (weapon != null && !weapon.isEmpty()) {
            weapon.removeEnchantments();
            extra.setWeapon(weapon);
        }
    }

    /**
     * Cancels a vibration whose source is a MultiArrow extra arrow stuck in a block, such as the one its landing
     * makes, so that no sculk sensor, sculk shrieker or warden answers it. LOWEST runs before every other plugin.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onExtraVibration(BlockReceiveGameEvent event) {
        if (event.getEntity() instanceof AbstractArrow extra && extra.isInBlock() && ShotData.made(extra)) {
            event.setCancelled(true);
        }
    }

    /**
     * projectile_hit for an arrow, spectral arrow or trident that lands on a block for the first time. A hit on an
     * entity arrives as damage. A landing after one that stood starts nothing, and neither does a landing whose
     * shooter another thread owns; both are counted. Its conditions and chance are decided here; its effects that act
     * on the world wait for {@link #onProjectileHitOutcome}.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Block block = event.getHitBlock();
        if (block == null || !(event.getEntity() instanceof AbstractArrow projectile) || !ShotData.has(projectile)) {
            return;
        }
        ShotData.Captured shot = ShotData.read(projectile, registry.get());
        if (shot.landed()) {
            stats.landedAgain();
            return;
        }
        if (!pipeline.listens("projectile_hit") || shot.enchants().isEmpty()) {
            return;
        }
        LivingEntity shooter = shooter(projectile);
        if (shooter == null) {
            countFar(projectile);
            return;
        }
        BlockFace face = event.getHitBlockFace();
        Pending pending = pipeline.pending(LANDING);
        try {
            pipeline.fire("projectile_hit", shooter, List.of(new Held(null, shot.enchants())), pending, activation -> {
                activation.set(Keys.EVENT, (Event) event).set(Keys.PROJECTILE, projectile).set(Keys.BLOCK, block)
                    .set(Keys.SHOT, shot.shot()).set(Keys.TURNS, ShotData.turns(projectile))
                    .set(Keys.PLACE, projectile.getLocation());
                if (face != null) {
                    activation.set(Keys.FACE, face);
                }
            });
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * Runs or drops what projectile_hit held for this landing, then marks an arrow, spectral arrow or trident that
     * carries a shot record as landed once a landing of it on a block stood, counting that first landing, so it
     * starts nothing when it lands again, such as after a piston or a player moved the block it stuck in. A cancelled
     * landing leaves the projectile stuck and not landed. A MultiArrow extra arrow that lands on a block, cancelled or
     * not, is removed one tick later by the scheduler of the arrow, and takes an age at which the server despawns it
     * on its next tick in the block, which removes it when its chunk unloaded or the server stopped before that tick.
     * MONITOR runs after every plugin that may cancel the landing, and receives a cancelled landing too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onProjectileHitOutcome(ProjectileHitEvent event) {
        Open kept = open.take(event);
        try {
            if (kept != null) {
                kept.pending().settle(event.isCancelled());
            }
        } finally {
            if (event.getHitBlock() != null && event.getEntity() instanceof AbstractArrow projectile
                && ShotData.has(projectile)) {
                if (ShotData.made(projectile)) {
                    projectile.setLifetimeTicks(EXTRA_AGE);
                    scheduler.delayedEntity(projectile, projectile::remove, () -> { }, EXTRA_STAYS);
                    stats.extraRemoved();
                } else if (!event.isCancelled() && ShotData.markLanded(projectile)) {
                    stats.landed();
                }
            }
        }
    }

    /** Whether the class of {@code event} is {@link BlockBreakEvent} itself and not a subclass. */
    private static boolean real(BlockBreakEvent event) {
        return event.getClass() == BlockBreakEvent.class;
    }

    /** Whether the class of {@code event} is {@link BlockDamageEvent} itself and not a subclass. */
    private static boolean real(BlockDamageEvent event) {
        return event.getClass() == BlockDamageEvent.class;
    }

    /**
     * block_damage, for the first hit of a player on a block, with the item the event names in the main hand. The
     * server reads whether the hit breaks the block at once after every handler ran: it does when an effect asked for
     * it, and the server then breaks the block through its own break event, as any block that breaks at the first
     * hit. A hit the server breaks at once already stays that way. Its effects that act on the world wait for
     * {@link #onBlockDamageOutcome}.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent event) {
        if (!real(event) || !pipeline.wants(BuiltInTriggers.BLOCK_DAMAGE)) {
            return;
        }
        Held held = equipment.held(event.getItemInHand(), Slot.MAIN_HAND);
        if (held == null) {
            return;
        }
        DigBox dig = new DigBox(event.getInstaBreak());
        Pending pending = pipeline.pending(DIG);
        try {
            pipeline.fire(BuiltInTriggers.BLOCK_DAMAGE, event.getPlayer(), List.of(held), pending,
                activation -> activation.set(Keys.EVENT, (Event) event).set(Keys.BLOCK, event.getBlock())
                    .set(Keys.DIG, dig));
            if (dig.asked()) {
                event.setInstaBreak(true);
            }
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * Runs or drops what block_damage held for this hit. MONITOR runs after every plugin that may cancel the hit, and
     * receives a cancelled hit too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockDamageOutcome(BlockDamageEvent event) {
        Open kept = open.take(event);
        if (kept != null) {
            kept.pending().settle(event.isCancelled());
        }
    }

    /** block_break. The effects that act on the world wait for {@link #onBlockBreakOutcome}. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!real(event) || !pipeline.wants(BuiltInTriggers.BLOCK_BREAK)) {
            return;
        }
        Player player = event.getPlayer();
        Pending pending = pipeline.pending(BREAK);
        try {
            pipeline.fire(BuiltInTriggers.BLOCK_BREAK, player, equipment.held(player), pending, activation -> activation
                .set(Keys.EVENT, (Event) event).set(Keys.BLOCK, event.getBlock()));
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * Runs or drops what block_break held for this break, then fires block_mined for a block the player dug. MONITOR
     * runs after every plugin that may cancel the break, and receives a cancelled break too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockBreakOutcome(BlockBreakEvent event) {
        Open kept = open.take(event);
        if (kept != null) {
            kept.pending().settle(event.isCancelled());
        }
        mined(event);
    }

    /** block_mined, for a block the player dug. A cancelled break uses up the dig record and fires nothing. */
    private void mined(BlockBreakEvent event) {
        if (!real(event)) {
            return;
        }
        Player player = event.getPlayer();
        Block block = event.getBlock();
        // A break without a dig record was not dug by the player, such as one an enchantment made.
        BlockFace face = digs.apply(player, block);
        if (face == null || event.isCancelled()) {
            return;
        }
        fire(BuiltInTriggers.BLOCK_MINED, player, activation -> activation.set(Keys.EVENT, (Event) event)
            .set(Keys.BLOCK, block).set(Keys.FACE, face));
    }

    /**
     * block_drop, after the other handlers at normal priorities, then the smelting and bonus items its effects asked
     * for. The counters, the pickup and the effects that act on the world wait for {@link #onBlockDropOutcome}.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        if (!pipeline.wants(BuiltInTriggers.BLOCK_DROP)) {
            return;
        }
        List<Held> held = equipment.held(player);
        if (held.isEmpty()) {
            return;
        }
        DropBox box = drops.box(event);
        Pending pending = pipeline.pending(DROP);
        BukkitDrops.Shaped shaped = BukkitDrops.Shaped.untouched(box);
        try {
            pipeline.fire(BuiltInTriggers.BLOCK_DROP, player, held, pending, activation -> activation
                .set(Keys.EVENT, (Event) event).set(Keys.BLOCK, event.getBlock()).set(Keys.DROPS, event.getItems())
                .set(Keys.BROKEN, box.broken()).set(Keys.DROP_BOX, box));
            shaped = drops.transform(event, box);
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, shaped));
            }
        }
    }

    /**
     * Counts what block_drop did and moves the drops it asked for into the inventory when the drop stands, then runs
     * or drops what it held. MONITOR runs after every plugin that may cancel the drop, and receives a cancelled drop
     * too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockDropOutcome(BlockDropItemEvent event) {
        Open kept = open.take(event);
        if (kept == null) {
            return;
        }
        try {
            if (!event.isCancelled()) {
                drops.settle(event, Objects.requireNonNull(kept.drops(), "drops"));
            }
        } finally {
            kept.pending().settle(event.isCancelled());
        }
    }

    /**
     * interact, for the item in the hand that was used. Its effects that act on the world wait for
     * {@link #onInteractOutcome}. A click whose use of the item is already denied fires nothing; a click in the air
     * arrives with the use of a block denied, as there is no block, and still fires.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Slot slot = event.getHand() == null ? null : EquipmentReader.slot(event.getHand());
        if (event.getAction() == Action.PHYSICAL || slot == null || event.useItemInHand() == Event.Result.DENY
            || !pipeline.listens("interact")) {
            return;
        }
        Held held = equipment.held(event.getItem(), slot);
        if (held == null) {
            return;
        }
        Pending pending = pipeline.pending(CLICK);
        try {
            pipeline.fire("interact", event.getPlayer(), List.of(held), pending, activation -> {
                activation.set(Keys.EVENT, (Event) event);
                if (event.getClickedBlock() != null) {
                    activation.set(Keys.BLOCK, event.getClickedBlock());
                }
            });
        } finally {
            if (!pending.isEmpty()) {
                clicks.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * Runs or drops what interact held for this click. The click counts as cancelled when a plugin denied the use of
     * the item. MONITOR runs after every plugin that may deny it, and receives a denied click too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractOutcome(PlayerInteractEvent event) {
        Open kept = clicks.take(event);
        if (kept != null) {
            kept.pending().settle(event.useItemInHand() == Event.Result.DENY);
        }
    }

    /**
     * block_use, for a right click on a block with the item in the hand that was used, a click the clicked block
     * answers itself, such as a chest or a door, included. Its conditions and chance are decided here; its effects
     * that act on the world wait for {@link #onBlockUseOutcome}, which runs before the server uses the clicked block
     * or the item. A click whose use of the block or of the item is already denied fires nothing, which includes the
     * second click event Paper fires with the use of the block denied when the held stack changed after the first.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockUse(PlayerInteractEvent event) {
        Slot slot = event.getHand() == null ? null : EquipmentReader.slot(event.getHand());
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || slot == null || block == null
            || event.useInteractedBlock() == Event.Result.DENY || event.useItemInHand() == Event.Result.DENY
            || !pipeline.wants(BuiltInTriggers.BLOCK_USE)) {
            return;
        }
        Held held = equipment.held(event.getItem(), slot);
        if (held == null) {
            return;
        }
        Pending pending = pipeline.pending(USE);
        try {
            pipeline.fire(BuiltInTriggers.BLOCK_USE, event.getPlayer(), List.of(held), pending, activation -> activation
                .set(Keys.EVENT, (Event) event).set(Keys.BLOCK, block).set(Keys.FACE, event.getBlockFace()));
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * Runs or drops what block_use held for this click. The use counts as cancelled when a plugin denied the use of
     * the block or of the item. MONITOR runs after every plugin that may deny the use, and receives a denied use too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockUseOutcome(PlayerInteractEvent event) {
        Open kept = open.take(event);
        if (kept != null) {
            kept.pending().settle(event.useInteractedBlock() == Event.Result.DENY
                || event.useItemInHand() == Event.Result.DENY);
        }
    }

    /**
     * kill for the killer and death for the entity that died, player deaths included. Their conditions and chance are
     * decided here, and the head and XP the effects of the kill ask for are added to the death here, so a plugin that
     * cancels the death later voids them with it; their effects that act on the world wait for
     * {@link #onDeathOutcome}, as a plugin that cancels the death brings the entity back. An armor stand, a
     * mannequin or an ally a summon called starts neither, also for a killer another thread owns. An entity that
     * killed itself starts no kill and is not the attacker of its death, and a killer that is dead starts no kill. A
     * killer the thread of the event does not own is not the attacker of the death, which carries only the entity
     * type of the killer, and gets its kill on its own thread once the death stands, without the event. Every kill
     * carries the entity type of the victim.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof ArmorStand || dead instanceof Mannequin || summoned.test(dead.getUniqueId())) {
            return;
        }
        Player found = dead.getKiller();
        Player killer = found == null || found.equals(dead) ? null : found;
        boolean owned = killer != null && Bukkit.isOwnedByCurrentRegion(killer);
        Pending pending = pipeline.pending(DEATH);
        DeathBox box = null;
        Runnable far = null;
        try {
            if (owned && !killer.isDead() && pipeline.wants(BuiltInTriggers.KILL)) {
                List<Held> held = equipment.held(killer);
                if (!held.isEmpty()) {
                    DeathBox asked = deathDrops.box(event);
                    box = asked;
                    pipeline.fire(BuiltInTriggers.KILL, killer, held, pending, activation -> activation
                        .set(Keys.EVENT, (Event) event).set(Keys.VICTIM, dead)
                        .set(Keys.VICTIM_TYPE, asked.victimType()).set(Keys.DEATH, asked));
                }
            }
            fire(BuiltInTriggers.DEATH, dead, pending, activation -> {
                activation.set(Keys.EVENT, (Event) event);
                if (owned) {
                    activation.set(Keys.ATTACKER, killer);
                }
                if (killer != null) {
                    activation.set(Keys.ATTACKER_TYPE, PLAYER);
                }
            });
            if (box != null && box.changed()) {
                deathDrops.apply(event, box);
            }
            if (killer != null && !owned && !pipeline.standingBy() && pipeline.listens(BuiltInTriggers.KILL)) {
                far = far(killer, dead, BukkitHost.typeOf(dead));
            }
        } finally {
            if (!pending.isEmpty() || far != null) {
                dying.keep(event, new Death(pending, box, far));
            }
        }
    }

    /**
     * What starts the kill trigger of {@code killer}, whom the thread of the death of {@code dead} does not own, on the
     * thread of the killer, carrying {@code type}, the entity type of the dead entity, which that thread may not read.
     * A killer that died or left by then starts nothing and is counted as lost. The kill runs inside a copy of the
     * activation open at the death, so a death an enchantment caused reaches the killer as a caused kill.
     */
    private Runnable far(Player killer, LivingEntity dead, String type) {
        Runnable kill = Execution.away(() -> {
            if (killer.isDead() || !killer.isValid()) {
                deaths.lost();
                return;
            }
            deaths.far();
            fire(BuiltInTriggers.KILL, killer, activation -> activation.set(Keys.VICTIM, dead)
                .set(Keys.VICTIM_TYPE, type));
        });
        return () -> scheduler.entity(killer, kill, deaths::lost);
    }

    /**
     * Counts what the effects of the kill changed on this death, runs or drops what kill and death held for it, and
     * starts the kill trigger of a far killer once the death stands. MONITOR runs after every plugin that may cancel
     * the death, and receives a cancelled death too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeathOutcome(EntityDeathEvent event) {
        Death kept = dying.take(event);
        if (kept == null) {
            return;
        }
        DeathBox box = kept.box();
        Runnable far = kept.far();
        try {
            if (!event.isCancelled()) {
                if (box != null && box.changed()) {
                    deaths.stood(box);
                }
                if (far != null) {
                    far.run();
                }
            } else if (box != null && box.changed()) {
                deaths.revived();
            }
        } finally {
            kept.pending().settle(event.isCancelled());
        }
    }

    /** sneak. The effects that act on the world wait for {@link #onSneakOutcome}. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!pipeline.wants("sneak")) {
            return;
        }
        Pending pending = pipeline.pending(SNEAK);
        try {
            fire("sneak", event.getPlayer(), pending, activation -> activation.set(Keys.EVENT, (Event) event)
                .set(Keys.ENTERED, event.isSneaking()));
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * Runs or drops what sneak held for this toggle. MONITOR runs after every plugin that may cancel it, and receives
     * a cancelled toggle too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSneakOutcome(PlayerToggleSneakEvent event) {
        Open kept = open.take(event);
        if (kept != null) {
            kept.pending().settle(event.isCancelled());
        }
    }

    /** move_block. The effects that act on the world wait for {@link #onMoveOutcome}. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if ((from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
            && from.getBlockZ() == to.getBlockZ()) || !pipeline.wants("move_block")) {
            return;
        }
        Pending pending = pipeline.pending(MOVE);
        try {
            fire("move_block", event.getPlayer(), pending, activation -> activation.set(Keys.EVENT, (Event) event)
                .set(Keys.BLOCK, to.getBlock()));
        } finally {
            if (!pending.isEmpty()) {
                moves.keep(event, new Move(pending, to.clone(), event.getPlayer().getLocation()));
            }
        }
    }

    /**
     * Runs or drops what move_block held for this move. The move counts as cancelled when a plugin cancelled it, sent
     * it to another block or world, or teleported the player after the trigger fired, as a plugin that sets a player
     * back does. MONITOR runs after every plugin that may cancel the move, and receives a cancelled move too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onMoveOutcome(PlayerMoveEvent event) {
        Move kept = moves.take(event);
        if (kept != null) {
            kept.pending().settle(event.isCancelled()
                || !kept.stands(event.getTo(), event.getPlayer().getLocation()));
        }
    }

    /**
     * fish, when the line is reeled in. A catch from the water carries its item, which effects may ask to come up as
     * two; the item is grown here, before the server adds it to the world, so a later cancel drops it with the catch.
     * The effects that act on the world wait for {@link #onFishOutcome}.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (!REELS.contains(event.getState()) || !pipeline.wants(BuiltInTriggers.FISH)) {
            return;
        }
        Item caught = fromWater(event);
        CatchBox box = caught == null ? null : box(caught.getItemStack());
        Pending pending = pipeline.pending(REEL);
        try {
            fire(BuiltInTriggers.FISH, event.getPlayer(), pending, activation -> {
                activation.set(Keys.EVENT, (Event) event);
                if (event.getCaught() instanceof LivingEntity living) {
                    activation.set(Keys.VICTIM, living);
                }
                if (box != null) {
                    activation.set(Keys.CATCH, box);
                }
            });
            if (caught != null && box != null && box.asked()) {
                caught.setItemStack(caught.getItemStack().asQuantity(box.doubled()));
            }
        } finally {
            if (!pending.isEmpty()) {
                open.keep(event, new Open(pending, null, null));
            }
        }
    }

    /**
     * The item {@code event} caught from the water, which the server adds to the world only after the event, or
     * {@code null} for any other reel. A hooked item is in the world already, so it is never one.
     */
    private static @Nullable Item fromWater(PlayerFishEvent event) {
        return event.getState() == PlayerFishEvent.State.CAUGHT_FISH && event.getCaught() instanceof Item item
            && !item.isValid() ? item : null;
    }

    /** The catch {@code stack} is, or {@code null} for an empty stack. */
    private static @Nullable CatchBox box(ItemStack stack) {
        return stack.isEmpty() ? null : new CatchBox(ServerMaterials.id(stack.getType()), stack.getAmount(),
            stack.getMaxStackSize(), !stack.hasItemMeta());
    }

    /**
     * Runs or drops what fish held for this reel. MONITOR runs after every plugin that may cancel it, and receives a
     * cancelled reel too.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onFishOutcome(PlayerFishEvent event) {
        Open kept = open.take(event);
        if (kept != null) {
            kept.pending().settle(event.isCancelled());
        }
    }

    /** Drops the cooldowns and the trace of a player who left. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        pipeline.forget(event.getPlayer().getUniqueId());
    }

    /** Drops the cooldowns and the trace of an entity that left the world. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveFromWorldEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            pipeline.forget(event.getEntity().getUniqueId());
        }
    }
}
