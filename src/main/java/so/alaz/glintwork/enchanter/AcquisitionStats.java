package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the vanilla sources did since the server started, for {@code /glintwork diagnostics}. Safe on any
 * thread.
 */
public final class AcquisitionStats {

    /** Why a source that is on did not roll for an event it takes. */
    public enum Skip {
        /** The player lacks the permission of the source. */
        PERMISSION,
        /** The world is not one of {@code worlds}. */
        WORLD,
        /** The angler has not turned the view within {@code turned-within}. */
        IDLE,
        /** The container has no free slot for the book. */
        NO_ROOM,
        /** The container rolled at an earlier fill and {@code refills} is off. */
        REFILLED
    }

    private final Map<AcquisitionSource, LongAdder> rolled = new EnumMap<>(AcquisitionSource.class);
    private final Map<AcquisitionSource, Map<Gift.Kind, LongAdder>> given = new EnumMap<>(AcquisitionSource.class);
    private final Map<AcquisitionSource, Map<Skip, LongAdder>> skipped = new EnumMap<>(AcquisitionSource.class);
    private final Map<AcquisitionSource, LongAdder> empty = new EnumMap<>(AcquisitionSource.class);
    private final Map<AcquisitionSource, LongAdder> stopped = new EnumMap<>(AcquisitionSource.class);

    /** Counters that start at 0. */
    public AcquisitionStats() {
        for (AcquisitionSource source : AcquisitionSource.values()) {
            rolled.put(source, new LongAdder());
            empty.put(source, new LongAdder());
            stopped.put(source, new LongAdder());
            Map<Gift.Kind, LongAdder> kinds = new EnumMap<>(Gift.Kind.class);
            for (Gift.Kind kind : Gift.Kind.values()) {
                kinds.put(kind, new LongAdder());
            }
            given.put(source, kinds);
            Map<Skip, LongAdder> reasons = new EnumMap<>(Skip.class);
            for (Skip why : Skip.values()) {
                reasons.put(why, new LongAdder());
            }
            skipped.put(source, reasons);
        }
    }

    /** Counts one roll of {@code source}. */
    public void rolled(AcquisitionSource source) {
        rolled.get(source).increment();
    }

    /** Counts one gift of {@code kind} that {@code source} gave. */
    public void given(AcquisitionSource source, Gift.Kind kind) {
        given.get(source).get(kind).increment();
    }

    /** Counts one event {@code source} took and did not roll for, for {@code why}. */
    public void skipped(AcquisitionSource source, Skip why) {
        skipped.get(source).get(why).increment();
    }

    /** Counts one roll of {@code source} that passed when no category had anything to give. */
    public void empty(AcquisitionSource source) {
        empty.get(source).increment();
    }

    /** Counts one enchantment of {@code source} that a plugin on the server stopped from going on an item. */
    public void stopped(AcquisitionSource source) {
        stopped.get(source).increment();
    }

    /** One line for each source, then the skips, the empty draws and the enchantments plugins stopped. */
    public List<DiagnosticReport.Line> lines() {
        List<DiagnosticReport.Line> lines = new ArrayList<>();
        for (AcquisitionSource source : AcquisitionSource.values()) {
            Map<Gift.Kind, LongAdder> kinds = given.get(source);
            long total = kinds.values().stream().mapToLong(LongAdder::sum).sum();
            String enchantments = source == AcquisitionSource.ENCHANTING_TABLE
                ? kinds.get(Gift.Kind.ENCHANTMENT).sum() + " enchantments, " : "";
            lines.add(new DiagnosticReport.Line(source.title(), rolled.get(source).sum() + " rolls, " + total
                + " given: " + enchantments + kinds.get(Gift.Kind.BOOK).sum() + " books, "
                + kinds.get(Gift.Kind.LOST_BOOK).sum() + " lost books"));
        }
        lines.add(new DiagnosticReport.Line("Not rolled", count(Skip.PERMISSION) + " without the permission, "
            + count(Skip.WORLD) + " in a world left out, " + count(Skip.IDLE) + " idle anglers, "
            + count(Skip.NO_ROOM) + " containers without a free slot, " + count(Skip.REFILLED)
            + " containers that rolled before"));
        lines.add(new DiagnosticReport.Line("Nothing to give",
            empty.values().stream().mapToLong(LongAdder::sum).sum() + " passed rolls"));
        lines.add(new DiagnosticReport.Line("Stopped by a plugin",
            stopped.values().stream().mapToLong(LongAdder::sum).sum() + " enchantments"));
        return List.copyOf(lines);
    }

    private long count(Skip why) {
        return skipped.values().stream().mapToLong(reasons -> reasons.get(why).sum()).sum();
    }
}
