package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effects {@value AuraPotion#ID} and {@value AuraFire#ID} did, whatever enchantment carries them. The
 * counts are read only through {@link #lines}. Safe to use from any thread.
 */
public final class AuraStats {

    private final LongAdder runs = new LongAdder();
    private final LongAdder nobody = new LongAdder();
    private final LongAdder reached = new LongAdder();
    private final LongAdder affected = new LongAdder();
    private final LongAdder stopped = new LongAdder();
    private final LongAdder refused = new LongAdder();
    private final LongAdder spared = new LongAdder();

    /**
     * Counts one run of an aura.
     *
     * @param reached the entities it changed
     * @param affected the entities it left alone because they already had as much of it or could not take it
     * @param stopped the entities protection stopped it on
     * @param refused the entities the server or a plugin refused it for after protection allowed it
     * @param spared the non-player characters and the players with the bypass permission it left alone
     */
    void run(int reached, int affected, int stopped, int refused, int spared) {
        runs.increment();
        if (reached == 0) {
            nobody.increment();
        }
        this.reached.add(reached);
        this.affected.add(affected);
        this.stopped.add(stopped);
        this.refused.add(refused);
        this.spared.add(spared);
    }

    /** The lines of the diagnostics on auras. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Aura runs", runs.sum() + " runs, " + nobody.sum() + " reached nobody"),
            new DiagnosticReport.Line("Aura targets", reached.sum() + " reached, " + affected.sum()
                + " already affected, " + stopped.sum() + " stopped by protection, " + refused.sum() + " refused, "
                + spared.sum() + " spared by permission or NPC"));
    }
}
