package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.Set;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;

/**
 * The effect {@value #ID}: a cobweb where a projectile struck, in front of the face of the block it hit or at the
 * feet of the entity it hit, for {@code duration}. The spot must pass {@link WebRules}, the ledger must have room
 * and the web takes one block of the budget. The web is placed through {@link Protection#placeBlock} as the place of
 * a cobweb from the main hand against the block hit, or the block below the feet, and recorded in the ledger only
 * when a cobweb stands there after the place.
 */
public final class StickyWeb implements Effect {

    /** The id definition files use. */
    public static final String ID = "cobweb";
    /** The shortest a web stays. */
    static final Duration SHORTEST = Duration.ofSeconds(1);

    static final Option<Duration> DURATION = Option.optional("duration", OptionTypes.duration(WebLedger.LONGEST),
        Duration.ofSeconds(5), "How long the web stays before it is removed. A value below 1s counts as 1s.");

    private static final OptionSchema SCHEMA = OptionSchema.of(DURATION);
    private static final String REFUSED = "No web was placed: ";

    private final Protection protection;
    private final WebStore store;
    private final WebLedger webs;
    private final ProjectileStats stats;

    /**
     * @param protection places each web
     * @param store reads the blocks around a spot and gives the cobweb placed
     * @param webs records each web placed and removes it
     * @param stats counts the spots where no web was placed
     */
    public StickyWeb(Protection protection, WebStore store, WebLedger webs, ProjectileStats stats) {
        this.protection = protection;
        this.store = store;
        this.webs = webs;
        this.stats = stats;
    }

    /**
     * Where a web goes.
     *
     * @param spot the block the web goes into
     * @param against the block the place event names as placed against
     * @param around the spot in words, for the notes
     */
    private record Landing(Block spot, Block against, String around) {
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Places a cobweb where the projectile struck, in air or short grass, for a while, through the server's"
            + " place event. The web is always removed, also after a restart, and never drops string.";
    }

    @Override
    public OptionSchema options() {
        return SCHEMA;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.PROJECTILE_HIT);
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    @Override
    public void apply(Activation activation, Options options) {
        if (!place(activation, options)) {
            stats.webRefused();
        }
    }

    /** Places and records one web; whether it did. */
    private boolean place(Activation activation, Options options) {
        Landing landing = landing(activation);
        if (landing == null) {
            return false;
        }
        WebRules.Verdict verdict = WebRules.judge(store.view(landing.spot()));
        if (!verdict.allowed()) {
            activation.note(REFUSED + verdict.reason() + ".");
            return false;
        }
        if (webs.full()) {
            activation.note(REFUSED + WebLedger.MOST + " webs are already waiting to be removed.");
            return false;
        }
        if (!activation.budget().takeBlock()) {
            return false;
        }
        LivingEntity actor = activation.actor();
        Protection.Decision decision = protection.placeBlock(actor, landing.spot(), store.cobweb(),
            new Protection.Use(store.item(), EquipmentSlot.HAND, landing.against()));
        if (!decision.allowed()) {
            activation.budget().returnBlock();
            activation.note("Protection stopped " + ID + " at " + landing.around() + ": " + decision.reason() + ".");
            return false;
        }
        WebLedger.Spot spot = WebLedger.Spot.of(landing.spot());
        String left = store.type(spot);
        if (!WebLedger.COBWEB.equals(left)) {
            activation.note("A plugin left " + left + " in place of the web, so nothing will remove it.");
            return false;
        }
        Duration duration = options.get(DURATION);
        webs.placed(spot, duration.compareTo(SHORTEST) < 0 ? SHORTEST : duration, verdict.replaced());
        return true;
    }

    /** The spot of the block landing or the hit of {@code activation}, or {@code null} with a note. */
    private static @Nullable Landing landing(Activation activation) {
        Block hit = activation.get(Keys.BLOCK).orElse(null);
        if (hit != null) {
            BlockFace face = activation.get(Keys.FACE).orElse(null);
            if (face == null) {
                activation.note(REFUSED + "the landing names no face of the block hit.");
                return null;
            }
            return new Landing(hit.getRelative(face), hit, "the landing spot");
        }
        LivingEntity victim = activation.get(Keys.VICTIM).orElse(null);
        if (victim == null) {
            activation.note("The trigger " + activation.trigger() + " has no block hit or victim, so " + ID
                + " did nothing.");
            return null;
        }
        Block feet = victim.getLocation().getBlock();
        return new Landing(feet, feet.getRelative(BlockFace.DOWN), "the feet of the entity struck");
    }
}
