package so.alaz.glintwork.ce;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.KitCooldowns.Key;
import so.alaz.taffy.platform.ImportReport;

/**
 * Imports the running kit cooldowns of the {@code Data.yml} of CrazyEnchantments into the kit cooldowns of
 * Glintwork. It reads both layouts, {@code Players.<uuid>.GKitz.<kit>} and {@code <uuid>.GKitz.<kit>} at the root,
 * whose values are the end of each wait in milliseconds since the epoch, and keeps the later end where both hold
 * one pair. The key of a cooldown names a kit of {@code GKitz.yml} by its exact name, else by the first name that
 * equals it without regard to case, and the cooldown goes to that kit only when the kit import of the same run kept
 * it.
 *
 * <p>Each running end is taken once: the kit cooldowns record every end an apply took, and an end is only written
 * when it is later than the recorded one and than the end Glintwork holds. An end that is later than the recorded
 * one but not than the end Glintwork holds is recorded and gets a note. So a wait reset since stays reset, no wait
 * is shortened, and a wait that CrazyEnchantments made longer since is taken. A preview runs the same computation
 * with the same read of the record and writes nothing.
 *
 * <p>A run reads the clock once and waits for the kit cooldowns at most {@link #WAIT} in all, so it must not run on a
 * server thread.
 */
final class CeKitCooldowns {

    /** The file of CrazyEnchantments the import reads. */
    static final String FILE = "Data.yml";
    /** The sentence of a {@code Data.yml} that holds no kit cooldown. */
    static final String NONE = "It holds no kit cooldowns.";
    /** The sentence of a {@code Data.yml} whose running kit cooldowns were all taken before. */
    static final String TAKEN = "Nothing to import: its running kit cooldowns were imported before.";
    /** The note of a run while CrazyEnchantments still runs and {@code GKitz.yml} holds a kit. */
    static final String STANDBY = "CrazyEnchantments is still running, so " + FILE + " may miss the waits of players"
        + " who are online. After CrazyEnchantments is removed and the server restarted, run the import once more.";
    /** The longest a run waits for the kit cooldowns. */
    static final Duration WAIT = Duration.ofSeconds(10);

    private static final String PLAYERS = "Players";
    private static final String SECTION = "GKitz";
    private static final int NAMES = 10;
    private static final Pattern PLAYER = Pattern.compile(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern IMPORTED = Pattern.compile("([0-9]+) running kit cooldowns? of [0-9]+ players?"
        + " (?:is|are) imported with (?:its|their) end times?\\.");
    private static final Pattern BREAKS = Pattern.compile("\\R");

    private final KitCooldowns store;
    private final Clock clock;
    private final Duration wait;

    /**
     * @param store the kit cooldowns of Glintwork
     * @param clock the clock a cooldown is measured against
     */
    CeKitCooldowns(KitCooldowns store, Clock clock) {
        this(store, clock, WAIT);
    }

    /**
     * @param store the kit cooldowns of Glintwork
     * @param clock the clock a cooldown is measured against
     * @param wait the longest a run waits for {@code store}
     */
    CeKitCooldowns(KitCooldowns store, Clock clock, Duration wait) {
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.wait = Objects.requireNonNull(wait, "wait");
    }

    /** The end each pair of one run holds, and the counts of the entries that hold none. */
    private static final class Ends {

        final Map<Key, Long> known = new LinkedHashMap<>();
        final Map<Key, Long> unknown = new LinkedHashMap<>();
        int malformed;
    }

    /**
     * Imports the running kit cooldowns of {@code data} for the kits of {@code kits}.
     *
     * @param data the parsed {@code Data.yml}
     * @param kits the kits of the kit import of the same run
     * @param dryRun whether nothing is written
     * @param report receives one read per entry and the lines of the run
     * @return the sentence of the section of {@code Data.yml} when it has no line
     */
    String run(YamlConfiguration data, CeKitImport.Kits kits, boolean dryRun, ImportReport.Builder report) {
        long deadline = System.nanoTime() + wait.toNanos();
        long now = clock.millis();
        Ends ends = new Ends();
        for (String key : data.getKeys(false)) {
            if (key.equals(PLAYERS) && data.isConfigurationSection(PLAYERS)) {
                ConfigurationSection players = Objects.requireNonNull(data.getConfigurationSection(PLAYERS));
                for (String player : players.getKeys(false)) {
                    player(player, players.getConfigurationSection(player), kits, ends, report);
                }
            } else {
                player(key, data.getConfigurationSection(key), kits, ends, report);
            }
        }
        Map<Key, Long> running = new LinkedHashMap<>();
        ends.known.forEach((pair, end) -> {
            if (end > now) {
                running.put(pair, end);
            }
        });
        int ended = ends.known.size() - running.size();
        int unknown = 0;
        Set<String> names = new LinkedHashSet<>();
        for (Map.Entry<Key, Long> entry : ends.unknown.entrySet()) {
            if (entry.getValue() > now) {
                unknown++;
                names.add(entry.getKey().kit());
            } else {
                ended++;
            }
        }
        if (ended > 0) {
            report.warning(FILE + " holds " + (ended == 1 ? "1 kit cooldown that has ended. It is"
                : ended + " kit cooldowns that have ended. They are") + " not imported.");
        }
        if (unknown > 0) {
            skipped(report, unknown, unknown + (unknown == 1 ? " kit cooldown belongs" : " kit cooldowns belong")
                + (names.size() == 1 ? " to a kit that is not a kit" : " to kits that are not kits") + " of Glintwork"
                + (unknown == 1 ? " and is" : " and are") + " not imported" + names(names) + ".");
        }
        if (ends.malformed > 0) {
            skipped(report, ends.malformed, ends.malformed == 1
                ? "1 entry is no player id or no end time and is not imported."
                : ends.malformed + " entries are no player id or no end time and are not imported.");
        }
        if (running.isEmpty()) {
            return NONE;
        }
        Map<Key, Long> recorded;
        try {
            recorded = await(store.imported(), deadline);
        } catch (ExecutionException | TimeoutException failure) {
            skipped(report, running.size(), FILE + " holds " + cooldowns(running.size()) + ". The kit cooldown store"
                + (failure instanceof TimeoutException ? " did not answer in time, so none is imported. Import again."
                    : " is not open, so none is imported. Fix it and import again."));
            return TAKEN;
        }
        Map<Key, Long> write = new LinkedHashMap<>();
        Map<Key, Long> record = new LinkedHashMap<>();
        running.forEach((pair, end) -> {
            Long taken = recorded.get(pair);
            if (taken != null && end <= taken) {
                return;
            }
            record.put(pair, end);
            if (end > store.endsAt(pair.player(), pair.kit()).orElse(Long.MIN_VALUE)) {
                write.put(pair, end);
            }
        });
        if (!dryRun && !record.isEmpty()) {
            try {
                await(store.merge(write, record), deadline);
            } catch (ExecutionException | TimeoutException failure) {
                int count = write.isEmpty() ? record.size() : write.size();
                String held = FILE + " holds " + cooldowns(count) + " to import. ";
                skipped(report, count, failure instanceof TimeoutException ? held + "The kit cooldown store did not"
                    + " answer in time, so " + (count == 1 ? "it" : "they") + " may not be saved. Import again: a"
                    + " later import takes only what is not saved."
                    : held + (count == 1 ? "It" : "They") + " could not be saved: " + reason(failure)
                        + ". Fix it and import again.");
                return TAKEN;
            }
        }
        int shorter = record.size() - write.size();
        if (shorter > 0) {
            report.warning(FILE + " holds " + (shorter == 1 ? "1 running kit cooldown that ends no later than the wait"
                + " Glintwork holds for that player and kit. It is not imported, so that wait stays."
                : shorter + " running kit cooldowns that end no later than the waits Glintwork holds for those"
                    + " players and kits. They are not imported, so those waits stay."));
        }
        if (!write.isEmpty()) {
            Set<UUID> players = new HashSet<>();
            write.keySet().forEach(pair -> players.add(pair.player()));
            int count = write.size();
            report.imported(count == 1 ? "1 running kit cooldown of 1 player is imported with its end time."
                : count + " running kit cooldowns of " + players.size() + (players.size() == 1 ? " player" : " players")
                    + " are imported with their end times.");
            if (count > 1) {
                report.imported(count - 1);
            }
        }
        return TAKEN;
    }

    /**
     * The number of kit cooldowns the imported line of {@code line} counts, or 0 when it is no such line.
     *
     * @param line a line of a report
     * @return the number of kit cooldowns it counts
     */
    static int imported(String line) {
        Matcher match = IMPORTED.matcher(line);
        return match.matches() ? Integer.parseInt(match.group(1)) : 0;
    }

    /** Adds the ends of the kits of one player, {@code key} of {@code Data.yml} or of its {@code Players}. */
    private static void player(String key, @Nullable ConfigurationSection player, CeKitImport.Kits kits, Ends ends,
                               ImportReport.Builder report) {
        ConfigurationSection section = player == null ? null : player.getConfigurationSection(SECTION);
        if (section == null) {
            return;
        }
        UUID id = PLAYER.matcher(key).matches() ? UUID.fromString(key) : null;
        for (String kit : section.getKeys(false)) {
            if (kit.equals(SECTION) && section.isConfigurationSection(kit)) {
                continue;
            }
            report.read(1);
            Object value = section.get(kit);
            if (id == null || !(value instanceof Integer || value instanceof Long)) {
                ends.malformed++;
                continue;
            }
            long end = ((Number) value).longValue();
            String target = kits.id(kit).orElse(null);
            if (target == null) {
                ends.unknown.merge(new Key(id, kit), end, Math::max);
            } else {
                ends.known.merge(new Key(id, target), end, Math::max);
            }
        }
    }

    /** The names of the kits that are not kits of Glintwork, each with what the line puts in front of it. */
    private static String names(Set<String> names) {
        List<String> shown = new ArrayList<>(names).subList(0, Math.min(names.size(), NAMES));
        int more = names.size() - shown.size();
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < shown.size(); index++) {
            String before = index == 0 ? ": " : index == shown.size() - 1 && more == 0 ? " and " : ", ";
            text.append(before).append(CeKitLines.quote(before, shown.get(index)));
        }
        if (more > 0) {
            text.append(" and ").append(more).append(" more");
        }
        return text.toString();
    }

    private static String cooldowns(int count) {
        return count == 1 ? "1 running kit cooldown" : count + " running kit cooldowns";
    }

    private static void skipped(ImportReport.Builder report, int count, String line) {
        report.skipped(line);
        if (count > 1) {
            report.skipped(count - 1);
        }
    }

    /**
     * The value of {@code future}, waited for until {@code deadline} of {@link System#nanoTime}.
     *
     * @throws ExecutionException when the future fails or the wait is interrupted, which keeps the interrupt
     * @throws TimeoutException when the deadline passes first
     */
    private static <T> T await(CompletableFuture<T> future, long deadline) throws ExecutionException,
        TimeoutException {
        try {
            return future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ExecutionException(interrupted);
        }
    }

    private static String reason(Exception failure) {
        Throwable cause = failure;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
            && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        String shown = message == null || message.isBlank() ? cause.getClass().getSimpleName()
            : BREAKS.matcher(message.strip()).replaceAll(" ");
        return shown.endsWith(".") ? shown.substring(0, shown.length() - 1) : shown;
    }
}
