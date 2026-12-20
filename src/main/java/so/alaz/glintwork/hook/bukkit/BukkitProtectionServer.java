package so.alaz.glintwork.hook.bukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.scoreboard.Team;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.bukkit.BukkitHost;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.hook.ProtectionServer;
import so.alaz.glintwork.hook.SpawnProtection;
import so.alaz.glintwork.hook.VanillaRules;

/** Reads from the running server and fires its events for the protection check. */
public final class BukkitProtectionServer implements ProtectionServer {

    private final DamageWatch watch;

    /** @param watch the registered listener that captures the events of the damage this server deals */
    public BukkitProtectionServer(DamageWatch watch) {
        this.watch = watch;
    }

    @Override
    public boolean owned(Entity entity) {
        return Bukkit.isOwnedByCurrentRegion(entity);
    }

    @Override
    public boolean owned(Block block) {
        return Bukkit.isOwnedByCurrentRegion(block);
    }

    @Override
    public boolean owned(Location place) {
        return Bukkit.isOwnedByCurrentRegion(place);
    }

    @Override
    public boolean loaded(Block block) {
        World world = block.getWorld();
        int cx = block.getX() >> 4;
        int cz = block.getZ() >> 4;
        int dx = edge(block.getX());
        int dz = edge(block.getZ());
        return world.isChunkLoaded(cx, cz) && (dx == 0 || readable(world, cx + dx, cz))
            && (dz == 0 || readable(world, cx, cz + dz));
    }

    /** -1 on the low edge of a chunk, 1 on the high edge, 0 inside. */
    private static int edge(int coordinate) {
        int inner = coordinate & 15;
        return inner == 0 ? -1 : inner == 15 ? 1 : 0;
    }

    /** Whether the calling thread owns the chunk and it is loaded, asked in that order. Loads nothing. */
    private static boolean readable(World world, int cx, int cz) {
        return Bukkit.isOwnedByCurrentRegion(world, cx, cz) && world.isChunkLoaded(cx, cz);
    }

    @Override
    public boolean gone(LivingEntity entity) {
        return entity.isDead() || !entity.isValid();
    }

    /**
     * {@code isInvulnerable} is deprecated from 26.3 on, where it answers whether the target is invulnerable to
     * generic damage, which a player in creative mode is; the game mode is read apart.
     */
    @Override
    @SuppressWarnings("deprecation")
    public VanillaRules.Facts facts(LivingEntity actor, LivingEntity target) {
        String gameMode = target instanceof Player player ? player.getGameMode().name() : null;
        boolean twoPlayers = actor instanceof Player && target instanceof Player;
        Boolean pvp = null;
        VanillaRules.Team team = null;
        if (actor instanceof Player attacker && target instanceof Player) {
            pvp = target.getWorld().getGameRuleValue(GameRules.PVP);
            team = team(attacker, target);
        }
        return new VanillaRules.Facts(gone(target), target.isInvulnerable(), gameMode, twoPlayers, pvp,
            target.getWorld().getName(), team);
    }

    /**
     * The team of {@code attacker} on its own scoreboard, which is the team the server reads for friendly fire, or
     * {@code null} when it has none or the scoreboard refuses the read.
     */
    private static VanillaRules.@Nullable Team team(Player attacker, LivingEntity target) {
        try {
            Team team = attacker.getScoreboard().getEntityTeam(attacker);
            return team == null ? null
                : new VanillaRules.Team(team.getName(), team.allowFriendlyFire(), team.hasEntity(target));
        } catch (IllegalStateException | IllegalArgumentException | UnsupportedOperationException unreadable) {
            return null;
        }
    }

    @Override
    public boolean probe(LivingEntity actor, LivingEntity target) {
        DamageSource source = DamageSource.builder(DamageType.MAGIC).withCausingEntity(actor).withDirectEntity(actor)
            .build();
        return new ProtectionProbe(actor, target, source).callEvent();
    }

    /**
     * Without {@code from} the damage is the plain attack of {@code actor}; with it, an attack of {@code actor} whose
     * damage location is {@code from}, so the knockback points away from it.
     */
    @Override
    public Dealt damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from) {
        watch.arm(target, actor);
        Dealt dealt;
        try {
            if (from == null) {
                target.damage(amount, actor);
            } else {
                target.damage(amount, BukkitHost.attack(actor, from));
            }
        } finally {
            dealt = watch.disarm();
        }
        return dealt;
    }

    @Override
    public boolean ignite(LivingEntity actor, LivingEntity target, int ticks) {
        EntityCombustByEntityEvent event = new EntityCombustByEntityEvent(actor, target, ticks / 20f);
        if (!event.callEvent()) {
            return false;
        }
        target.setFireTicks(Math.max(target.getFireTicks(), Math.round(event.getDuration() * 20)));
        return true;
    }

    @Override
    public BlockFacts block(Block block, @Nullable Player player) {
        World world = block.getWorld();
        boolean sameWorld = player == null || player.getWorld().equals(world);
        boolean inside = world.getWorldBorder().isInside(block.getLocation());
        boolean spawnProtected = player != null && spawnProtected(player, block);
        boolean mayBuild = player == null
            || player.getGameMode() != GameMode.ADVENTURE && player.getGameMode() != GameMode.SPECTATOR;
        boolean mobGriefing = player != null || !Boolean.FALSE.equals(world.getGameRuleValue(GameRules.MOB_GRIEFING));
        Material type = block.getType();
        return new BlockFacts(sameWorld, inside, spawnProtected, block.isReplaceable(),
            block.getState(false) instanceof TileState, mayBuild, mobGriefing, type.isAir(), type.getHardness() < 0);
    }

    /**
     * Reads the operator list last, only for a player who is not an operator inside the square, because reading it
     * copies the list.
     */
    private static boolean spawnProtected(Player player, Block block) {
        int radius = Bukkit.getSpawnRadius();
        if (radius <= 0 || player.isOp()) {
            return false;
        }
        World respawn = Bukkit.getServer().getRespawnWorld();
        if (respawn == null || !respawn.equals(block.getWorld())) {
            return false;
        }
        Location spawn = respawn.getSpawnLocation();
        int dx = block.getX() - spawn.getBlockX();
        int dz = block.getZ() - spawn.getBlockZ();
        if (Math.max(Math.abs(dx), Math.abs(dz)) > radius) {
            return false;
        }
        return SpawnProtection.covers(radius, Bukkit.getOperators().isEmpty(), false, true, dx, dz);
    }

    @Override
    public boolean breakBlock(Player player, Block block) {
        return player.breakBlock(block);
    }

    @Override
    public Outcome placeBlock(LivingEntity actor, Block block, BlockData data, Protection.@Nullable Use use,
                              boolean canBuild) {
        if (actor instanceof Player player) {
            return placed(player, block, data, use, canBuild);
        }
        return changed(actor, block, data);
    }

    @Override
    public Outcome modifyBlock(LivingEntity actor, Block block, BlockData data, Protection.Change change,
                               Protection.@Nullable Use use, boolean canBuild) {
        if (!(actor instanceof Player player)) {
            return changed(actor, block, data);
        }
        if (change == Protection.Change.ITEM_USE) {
            return placed(player, block, data, use, canBuild);
        }
        BlockState grown = block.getState();
        grown.setBlockData(data);
        if (!new BlockGrowEvent(block, grown).callEvent()) {
            return Outcome.CANCELLED;
        }
        BlockFertilizeEvent event = new BlockFertilizeEvent(block, player, new ArrayList<>(List.of(grown)));
        if (!event.callEvent()) {
            return Outcome.CANCELLED;
        }
        for (BlockState state : event.getBlocks()) {
            state.update(true);
        }
        return Outcome.CHANGED;
    }

    /**
     * Sets the block and fires the place event as the server does for an item used on a block: the block is set
     * first, and put back when the event is cancelled or comes out unbuildable. An allowed block is set again, from
     * the replaced state, to the block the listeners left, so that its neighbours update.
     */
    private static Outcome placed(Player player, Block block, BlockData data, Protection.@Nullable Use use,
                                  boolean canBuild) {
        BlockState replaced = block.getState();
        block.setBlockData(data, false);
        BlockPlaceEvent event = use == null
            ? new BlockPlaceEvent(block, replaced, block.getRelative(BlockFace.DOWN),
                ItemStack.of(data.getPlacementMaterial()), player, canBuild, EquipmentSlot.HAND)
            : new BlockPlaceEvent(block, replaced, use.against(), use.item(), player, canBuild, use.hand());
        boolean cancelled = !event.callEvent();
        boolean buildable = event.canBuild();
        BlockData left = block.getBlockData();
        replaced.update(true, false);
        if (!cancelled && buildable) {
            block.setBlockData(left, true);
            return Outcome.CHANGED;
        }
        return !cancelled && !canBuild ? Outcome.NOT_BUILDABLE : Outcome.CANCELLED;
    }

    /** Fires the change event of {@code actor} before the change, as the server does for an entity. */
    private static Outcome changed(LivingEntity actor, Block block, BlockData data) {
        if (!new EntityChangeBlockEvent(actor, block, data).callEvent()) {
            return Outcome.CANCELLED;
        }
        block.setBlockData(data, true);
        return Outcome.CHANGED;
    }

    @Override
    public <T extends LivingEntity> @Nullable T spawn(Location place, Class<T> type, Consumer<? super T> setup) {
        World world = place.getWorld();
        if (world == null) {
            return null;
        }
        T entity = world.spawn(place, type, CreatureSpawnEvent.SpawnReason.CUSTOM, setup);
        return entity.isValid() ? entity : null;
    }

    @Override
    public String worldName(Location place) {
        World world = place.getWorld();
        return world == null ? "" : world.getName();
    }

    @Override
    public List<String> damageListenersAtHigh() {
        List<String> plugins = new ArrayList<>();
        for (RegisteredListener listener : EntityDamageEvent.getHandlerList().getRegisteredListeners()) {
            if (listener.getPriority() == EventPriority.HIGH) {
                plugins.add(listener.getPlugin().getName());
            }
        }
        return plugins;
    }
}
