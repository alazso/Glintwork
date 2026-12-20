package so.alaz.glintwork.engine;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntSupplier;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effects of the projectile enchantments did, for the diagnostics. Every run of {@code area_damage}
 * and {@code multi_arrow} counts, under any trigger, and so do the hits and removals of the extra arrows and the
 * friends the projectiles of a shot reached for {@code projectile_friend}. Safe to use from any thread.
 */
public final class ProjectileStats {

    /** How a web of Sticky-Shot left the memory of the plugin. */
    public enum WebRemoval {
        /** It was removed at its time. */
        ON_TIME,
        /** It was removed when its chunk loaded after its time. */
        LOADED,
        /** It was removed at shutdown. */
        SHUTDOWN,
        /** Its spot held no cobweb any more, or its chunk no longer recorded it, so no block was changed. */
        GONE,
        /** Its chunk was not loaded or another thread owned it, so its record waits in the chunk for the next load. */
        LEFT
    }

    /** Who did not get the drops of a recorded web. */
    public enum WebDrop {
        /** A player broke it. */
        PLAYER,
        /** A piston, a fluid or the server, as for a wither or a command, destroyed it. */
        FORCED,
        /** A blast reached it and left it. */
        BLAST
    }

    private final LongAdder extrasAsked = new LongAdder();
    private final LongAdder extrasCancelled = new LongAdder();
    private final LongAdder extrasOnTridents = new LongAdder();
    private final LongAdder extrasPassed = new LongAdder();
    private final LongAdder extraBlocks = new LongAdder();
    private final LongAdder extrasRemoved = new LongAdder();
    private final LongAdder areaRuns = new LongAdder();
    private final LongAdder areaFound = new LongAdder();
    private final LongAdder areaDamaged = new LongAdder();
    private final LongAdder areaSpared = new LongAdder();
    private final LongAdder areaKept = new LongAdder();
    private final LongAdder areaBehind = new LongAdder();
    private final LongAdder areaRefused = new LongAdder();
    private final LongAdder areaNothing = new LongAdder();
    private final LongAdder websPlaced = new LongAdder();
    private final LongAdder websRefused = new LongAdder();
    private final LongAdder[] websRemoved = adders(WebRemoval.values().length);
    private final LongAdder[] webDrops = adders(WebDrop.values().length);
    private final LongAdder friendsTraced = new LongAdder();
    private final LongAdder friendsHit = new LongAdder();
    private final LongAdder friendsAgain = new LongAdder();
    private final LongAdder friendsUnchecked = new LongAdder();
    private final LongAdder tracing = new LongAdder();
    private final LongAdder untraced = new LongAdder();
    private final LongAdder friendless = new LongAdder();
    private final LongAdder restarts = new LongAdder();
    private volatile IntSupplier websWaiting = () -> 0;

    private static LongAdder[] adders(int count) {
        LongAdder[] adders = new LongAdder[count];
        for (int index = 0; index < count; index++) {
            adders[index] = new LongAdder();
        }
        return adders;
    }

    /**
     * Counts one run of {@code area_damage}. The entities it found are those of {@code reach} and, when
     * {@code struck} holds, the entity the trigger struck; each of them took the damage unless protection refused
     * it or the server dealt nothing.
     *
     * @param reach the entities reached around the centre and those left out, {@link Nearby.Reach#NONE} for a run
     *     that found no centre
     * @param struck whether the entity the trigger struck took the damage as part of its hit, which stood
     * @param refused the entities of {@code reach} protection refused
     * @param nothing the entities of {@code reach} the server dealt nothing to without a refusal
     */
    void area(Nearby.Reach reach, boolean struck, int refused, int nothing) {
        int found = reach.foes().size() + (struck ? 1 : 0);
        areaRuns.increment();
        areaFound.add(found);
        areaDamaged.add(found - refused - nothing);
        areaSpared.add(reach.spared());
        areaKept.add(reach.kept());
        areaBehind.add(reach.behind());
        areaRefused.add(refused);
        areaNothing.add(nothing);
    }

    /**
     * Counts one run of {@code multi_arrow} that asked for {@code asked} extra arrows, {@code cancelled} of which a
     * plugin cancelled.
     */
    public void extras(int asked, int cancelled) {
        extrasAsked.add(asked);
        extrasCancelled.add(cancelled);
    }

    /** Counts one run of {@code multi_arrow} that shot nothing because the projectile is a trident. */
    public void extraOnTrident() {
        extrasOnTridents.increment();
    }

    /**
     * Counts one hit of an extra arrow that was cancelled: on an entity it passed through when {@code entity} holds,
     * on a block otherwise.
     */
    public void extraPassed(boolean entity) {
        (entity ? extrasPassed : extraBlocks).increment();
    }

    /** Counts one extra arrow whose removal after it landed on a block was scheduled. */
    public void extraRemoved() {
        extrasRemoved.increment();
    }

    /** Counts a web of Sticky-Shot placed and recorded. */
    public void webPlaced() {
        websPlaced.increment();
    }

    /** Counts a spot where Sticky-Shot placed no web. */
    public void webRefused() {
        websRefused.increment();
    }

    /** Counts a web of Sticky-Shot that left the memory of the plugin, and how. */
    public void webRemoved(WebRemoval how) {
        websRemoved[how.ordinal()].increment();
    }

    /** Counts a recorded web of Sticky-Shot whose drops were stopped, and who did not get them. */
    public void webDropStopped(WebDrop who) {
        webDrops[who.ordinal()].increment();
    }

    /** Reads the webs of Sticky-Shot that wait to be removed from {@code waiting}, at each call of {@link #lines}. */
    public void websWaiting(IntSupplier waiting) {
        websWaiting = waiting;
    }

    /**
     * Counts a friend a projectile reached for the first time in its shot.
     *
     * @param traced whether the trace of the projectile's path found the friend, rather than a hit the server let
     *     the projectile make
     */
    public void friendReached(boolean traced) {
        (traced ? friendsTraced : friendsHit).increment();
    }

    /** Counts a friend a projectile reached that another projectile of its shot had already reached and it had not. */
    public void friendReachedAgain() {
        friendsAgain.increment();
    }

    /** Counts a friend reached while the record of the friends each shot reached was full, so it went unchecked. */
    public void friendUnchecked() {
        friendsUnchecked.increment();
    }

    /** How many friends were reached while the record of the friends each shot reached was full. */
    public long friendsUnchecked() {
        return friendsUnchecked.sum();
    }

    /** Counts a trace of a projectile's path that started; {@link #traceEnded} counts it off once it ends. */
    public void traceStarted() {
        tracing.increment();
    }

    /** Counts off a trace {@link #traceStarted} counted. */
    public void traceEnded() {
        tracing.decrement();
    }

    /** Counts a projectile left without a trace because the most traces were already running. */
    public void untraced() {
        untraced.increment();
    }

    /** Counts a shot of a player who had no friends, so nothing traced it. */
    public void friendless() {
        friendless.increment();
    }

    /** Counts a trace that started over because its projectile jumped to another world or far away. */
    public void traceRestarted() {
        restarts.increment();
    }

    /** The lines of the diagnostics section on projectiles. */
    public List<DiagnosticReport.Line> lines() {
        long asked = extrasAsked.sum();
        long cancelled = extrasCancelled.sum();
        DiagnosticReport.Line extras = new DiagnosticReport.Line("Extra arrows", (asked - cancelled) + " of " + asked
            + " launched, " + cancelled + " cancelled by a plugin, " + extrasOnTridents.sum()
            + " refused on a trident, " + extrasPassed.sum() + " passed through an entity, " + extraBlocks.sum()
            + " block hits cancelled, " + extrasRemoved.sum() + " removed after landing");
        DiagnosticReport.Line area = new DiagnosticReport.Line("Area damage", areaRuns.sum() + " runs, "
            + areaDamaged.sum() + " of " + areaFound.sum() + " entities damaged, " + areaSpared.sum() + " spared, "
            + areaKept.sum() + " kept, " + areaBehind.sum() + " behind blocks, " + areaRefused.sum()
            + " refused by protection, " + areaNothing.sum() + " dealt nothing");
        return List.of(extras, area,
            new DiagnosticReport.Line("Webs", websPlaced.sum() + " placed, " + websRefused.sum() + " refused, "
                + websWaiting.getAsInt() + " waiting now (at most 512 new)"),
            new DiagnosticReport.Line("Webs removed", removed(WebRemoval.ON_TIME) + " on time, "
                + removed(WebRemoval.LOADED) + " when their chunk loaded, " + removed(WebRemoval.SHUTDOWN)
                + " at shutdown, " + removed(WebRemoval.GONE) + " already gone, " + removed(WebRemoval.LEFT)
                + " left for a later load"),
            new DiagnosticReport.Line("Web drops stopped", drops(WebDrop.PLAYER) + " broken by a player, "
                + drops(WebDrop.FORCED) + " broken by a piston or a fluid, " + drops(WebDrop.BLAST)
                + " kept from a blast"),
            new DiagnosticReport.Line("Friends", friendsTraced.sum() + " reached by the trace, " + friendsHit.sum()
                + " by a hit, " + friendsAgain.sum() + " reached again in the same shot, " + tracing.sum()
                + " projectiles traced now, " + untraced.sum() + " not traced (at most " + FriendPath.MOST_TRACES
                + "), " + friendless.sum()
                + " shots of a player with no friends, " + restarts.sum() + " trace restarts after a jump"));
    }

    private long removed(WebRemoval how) {
        return websRemoved[how.ordinal()].sum();
    }

    private long drops(WebDrop who) {
        return webDrops[who.ordinal()].sum();
    }
}
