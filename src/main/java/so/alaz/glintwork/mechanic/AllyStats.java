package so.alaz.glintwork.mechanic;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;
import java.util.stream.Collectors;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effect {@code summon} and the allies it called did, whatever enchantment carries it. The counts are
 * read only through {@link #lines}. Safe to use from any thread.
 */
public final class AllyStats {

    /** Why a summon made no ally where it wanted one. */
    public enum Miss {
        /** The wearer has as many allies as one player may have. */
        PLAYER_CAP("player cap"),
        /** The chunks around the wearer hold as many called allies as they may. */
        CHUNK_CAP("chunk cap"),
        /** The world is on Peaceful difficulty, which removes the kind at once. */
        PEACEFUL("peaceful"),
        /** No spot near the wearer was free. */
        NO_ROOM("no room"),
        /** Protection refused the spot or the target. */
        PROTECTION("protection"),
        /** A plugin cancelled the spawn. */
        CANCELLED("cancelled");

        private final String label;

        Miss(String label) {
            this.label = label;
        }

        /** The name diagnostics use. */
        public String label() {
            return label;
        }
    }

    private final Map<AllyProfile, LongAdder> summoned = new EnumMap<>(AllyProfile.class);
    private final Map<Miss, LongAdder> missed = new EnumMap<>(Miss.class);
    private final Map<Allies.Removal, LongAdder> removed = new EnumMap<>(Allies.Removal.class);
    private final LongAdder refused = new LongAdder();
    private final LongAdder stopped = new LongAdder();
    private final LongAdder spared = new LongAdder();
    private final LongAdder strays = new LongAdder();

    /** Counters that start at 0. */
    public AllyStats() {
        for (AllyProfile profile : AllyProfile.values()) {
            summoned.put(profile, new LongAdder());
        }
        for (Miss miss : Miss.values()) {
            missed.put(miss, new LongAdder());
        }
        for (Allies.Removal removal : Allies.Removal.values()) {
            removed.put(removal, new LongAdder());
        }
    }

    /** Counts {@code made} allies of {@code profile} that one summon called. */
    void summoned(AllyProfile profile, int made) {
        summoned.get(profile).add(made);
    }

    /** Counts {@code allies} allies that a summon wanted and did not call, for {@code reason}. */
    void missed(Miss reason, int allies) {
        missed.get(reason).add(allies);
    }

    /** Counts an ally that left the registry for {@code reason}. */
    void removed(Allies.Removal reason) {
        removed.get(reason).increment();
    }

    /** Counts a target an ally was refused. */
    public void refused() {
        refused.increment();
    }

    /** Counts a hit by an ally that was stopped. */
    public void stopped() {
        stopped.increment();
    }

    /** Counts a hit on an ally, by its owner, a friend of its owner or a tamed animal of either, that was stopped. */
    public void spared() {
        spared.increment();
    }

    /** Counts a mob that carried the mark of an ally without being one, and was removed. */
    public void stray() {
        strays.increment();
    }

    /** The lines of the diagnostics on summons and allies. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Allies summoned", each(summoned, AllyProfile::label)),
            new DiagnosticReport.Line("Allies not summoned", each(missed, Miss::label)),
            new DiagnosticReport.Line("Allies removed", each(removed, Allies.Removal::label)),
            new DiagnosticReport.Line("Ally targets refused", Long.toString(refused.sum())),
            new DiagnosticReport.Line("Ally hits stopped", Long.toString(stopped.sum())),
            new DiagnosticReport.Line("Hits on allies stopped", Long.toString(spared.sum())),
            new DiagnosticReport.Line("Stray allies removed", Long.toString(strays.sum())));
    }

    /** Every count of {@code counts} after its label, in the order of the constants. */
    private static <K extends Enum<K>> String each(Map<K, LongAdder> counts, Function<K, String> label) {
        return counts.entrySet().stream().map(count -> label.apply(count.getKey()) + " " + count.getValue().sum())
            .collect(Collectors.joining(", "));
    }
}
