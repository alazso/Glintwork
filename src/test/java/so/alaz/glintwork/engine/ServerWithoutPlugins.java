package so.alaz.glintwork.engine;

import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.ProtectionServer;
import so.alaz.glintwork.hook.VanillaRules;

/**
 * A server with no protection plugin: no probe or fire event is cancelled, and damage is dealt unless the target is
 * creative or invulnerable, as the server refuses it then. What it deals is written to the calls of the host.
 */
final class ServerWithoutPlugins implements ProtectionServer {

    VanillaRules.Facts facts = VanillaRules.Facts.clear("world");
    int probes;
    private final Host host;

    /** @param host receives the damage and fire the server deals */
    ServerWithoutPlugins(Host host) {
        this.host = host;
    }

    @Override
    public boolean owned(Entity entity) {
        return true;
    }

    @Override
    public boolean owned(Block block) {
        return true;
    }

    @Override
    public boolean owned(Location place) {
        return true;
    }

    @Override
    public boolean gone(LivingEntity entity) {
        return false;
    }

    @Override
    public VanillaRules.Facts facts(LivingEntity actor, LivingEntity target) {
        return facts;
    }

    @Override
    public boolean probe(LivingEntity actor, LivingEntity target) {
        probes++;
        return true;
    }

    @Override
    public Dealt damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from) {
        if (facts.invulnerable() || facts.gameMode() != null) {
            return Dealt.REFUSED;
        }
        host.damage(target, amount, actor, from);
        return Dealt.DEALT;
    }

    @Override
    public boolean ignite(LivingEntity actor, LivingEntity target, int ticks) {
        host.ignite(target, ticks);
        return true;
    }

    @Override
    public boolean loaded(Block block) {
        throw new UnsupportedOperationException("loaded");
    }

    @Override
    public BlockFacts block(Block block, Player player) {
        throw new UnsupportedOperationException("block");
    }

    @Override
    public boolean breakBlock(Player player, Block block) {
        throw new UnsupportedOperationException("breakBlock");
    }

    @Override
    public Outcome placeBlock(LivingEntity actor, Block block, BlockData data, Protection.@Nullable Use use,
                              boolean canBuild) {
        throw new UnsupportedOperationException("placeBlock");
    }

    @Override
    public Outcome modifyBlock(LivingEntity actor, Block block, BlockData data, Protection.Change change,
                               Protection.@Nullable Use use, boolean canBuild) {
        throw new UnsupportedOperationException("modifyBlock");
    }

    @Override
    public <T extends LivingEntity> T spawn(Location place, Class<T> type, Consumer<? super T> setup) {
        throw new UnsupportedOperationException("spawn");
    }

    @Override
    public String worldName(Location place) {
        return "world";
    }

    @Override
    public List<String> damageListenersAtHigh() {
        return List.of();
    }
}
