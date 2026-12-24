package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.KitCooldowns.Key;
import so.alaz.glintwork.enchanter.MemoryKitCooldowns;
import so.alaz.taffy.platform.ImportReport;

class CeKitCooldownsTest {

    private static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
    private static final long HOUR = Duration.ofHours(1).toMillis();
    private static final long T = NOW.toEpochMilli();
    private static final UUID REN = UUID.fromString("5b1f3c2a-8d4e-4f60-9a7b-1c2d3e4f5a6b");
    private static final UUID MIA = UUID.fromString("a7c9e1f3-2b4d-4e6f-8a0b-9c8d7e6f5a4b");
    private static final CeKitImport.Kits KITS = new CeKitImport.Kits(ids("Scout", "scout", "Miner", "miner",
        "Rogue", "rogue", "ROGUE", "rogue_2"), Set.of("Scout", "Miner", "Rogue"));

    private final HandClock clock = new HandClock(NOW);
    private final Store store = new Store(new MemoryKitCooldowns(clock));

    private static Map<String, String> ids(String... pairs) {
        Map<String, String> ids = new LinkedHashMap<>();
        for (int index = 0; index < pairs.length; index += 2) {
            ids.put(pairs[index], pairs[index + 1]);
        }
        return ids;
    }

    /** The outcome of one run: its lines and the sentence of a section without a line. */
    private record Run(ImportReport report, String nothing) {
    }

    private Run run(String data, boolean dryRun) {
        return run(data, KITS, dryRun, Duration.ofSeconds(10));
    }

    private Run run(String data, CeKitImport.Kits kits, boolean dryRun, Duration wait) {
        ImportReport.Builder report = ImportReport.builder();
        String nothing = new CeKitCooldowns(store, clock, wait).run(CeConfigFixture.parse(data), kits, dryRun,
            report);
        return new Run(report.build(), nothing);
    }

    /** A {@code Data.yml} of the layout of 2.9.0, each player with the kits and ends of {@code kits}. */
    private static String root(UUID player, String kits) {
        return player + ":\n  GKitz:\n" + kits.indent(4);
    }

    /** A {@code Data.yml} of the layout of 2.8.1. */
    private static String players(UUID player, String kits) {
        return "Players:\n  " + player + ":\n    GKitz:\n" + kits.indent(6);
    }

    private static String fixture(String name) throws IOException {
        try (InputStream in = CeKitCooldownsTest.class.getResourceAsStream("/ce/2.9.0/built/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"data-2.8.1.yml", "data-2.9.0.yml", "data-2.9.0-upgraded.yml"})
    void aPlayerWithARunningCeCooldownKeepsTheSameEndTime(String file) throws IOException {
        UUID first = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        UUID second = UUID.fromString("61699b2e-d327-4a01-9f1e-0ea8c3f06bc6");
        clock.set(Instant.parse("2026-12-01T00:00:00Z"));
        CeKitImport.Kits kits = new CeKitImport.Kits(ids("Hero", "hero", "PeaceKeeper", "peacekeeper", "Villain",
            "villain"), Set.of("Hero", "PeaceKeeper", "Villain"));
        boolean upgraded = file.contains("upgraded");

        Run run = run(fixture(file), kits, false, Duration.ofSeconds(10));

        assertThat(store.memory.endsAt(first, "hero")).hasValue(1_797_379_200_000L);
        assertThat(store.memory.endsAt(first, "peacekeeper")).hasValue(1_797_292_800_000L);
        assertThat(store.memory.endsAt(second, "peacekeeper"))
            .isEqualTo(upgraded ? OptionalLong.of(1_797_465_600_000L) : OptionalLong.empty());
        assertThat(run.report().imported()).containsExactly(upgraded
            ? "3 running kit cooldowns of 2 players are imported with their end times."
            : "2 running kit cooldowns of 1 player are imported with their end times.");
        assertThat(run.report().importedCount()).isEqualTo(upgraded ? 3 : 2);
        assertThat(run.report().read()).isEqualTo(upgraded ? 3 : 2);
        assertThat(run.report().skipped()).isEmpty();
        assertThat(run.report().warnings()).isEmpty();
        assertThat(store.memory.imported().join()).hasSize(upgraded ? 3 : 2);
    }

    @Test
    void runningAndEndedWaitsOfBothLayoutsAreReadAndOnlyTheRunningOnesImported() {
        String data = root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T - HOUR) + "\n")
            + players(MIA, "Scout: " + (T + 2 * HOUR) + "\nMiner: " + T + "\n");

        Run run = run(data, false);

        assertThat(run.report().imported()).containsExactly("2 running kit cooldowns of 2 players are imported with"
            + " their end times.");
        assertThat(run.report().warnings()).containsExactly("Data.yml holds 2 kit cooldowns that have ended. They are"
            + " not imported.");
        assertThat(run.report().read()).isEqualTo(4);
        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + HOUR);
        assertThat(store.memory.endsAt(MIA, "scout")).hasValue(T + 2 * HOUR);
        assertThat(store.memory.size()).isEqualTo(2);
        assertThat(store.memory.imported().join()).containsOnlyKeys(new Key(REN, "scout"), new Key(MIA, "scout"));
    }

    @Test
    void onePlayerWithBothLayoutsForOneKitKeepsTheLaterEnd() {
        String data = root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T + 3 * HOUR) + "\n")
            + players(REN, "Scout: " + (T + 2 * HOUR) + "\nMiner: " + (T - HOUR) + "\n");

        Run run = run(data, false);

        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + 2 * HOUR);
        assertThat(store.memory.endsAt(REN, "miner")).hasValue(T + 3 * HOUR);
        assertThat(run.report().imported()).containsExactly("2 running kit cooldowns of 1 player are imported with"
            + " their end times.");
        assertThat(run.report().warnings()).isEmpty();
        assertThat(run.report().read()).isEqualTo(4);
    }

    @Test
    void anEndedWaitInBothLayoutsIsOneEndedCooldown() {
        Run run = run(root(REN, "Scout: " + (T - HOUR) + "\n") + players(REN, "Scout: " + (T - 2 * HOUR) + "\n"),
            false);

        assertThat(run.report().warnings()).containsExactly("Data.yml holds 1 kit cooldown that has ended. It is not"
            + " imported.");
        assertThat(run.report().imported()).isEmpty();
        assertThat(store.imports).isZero();
        assertThat(store.merges).isZero();
    }

    @Test
    void theOneLineOfOneCooldownSpeaksOfOne() {
        Run run = run(root(REN, "Scout: " + (T + HOUR) + "\n"), false);

        assertThat(run.report().imported()).containsExactly("1 running kit cooldown of 1 player is imported with its"
            + " end time.");
        assertThat(run.report().importedCount()).isEqualTo(1);
    }

    @Test
    void aSectionNamedGkitzBeneathTheKitsOfAPlayerIsIgnored() {
        Run run = run(REN + ":\n  GKitz:\n    GKitz:\n      Scout: " + (T + HOUR) + "\n    Miner: " + (T + HOUR)
            + "\n", false);

        assertThat(store.memory.endsAt(REN, "scout")).isEmpty();
        assertThat(store.memory.endsAt(REN, "miner")).hasValue(T + HOUR);
        assertThat(run.report().read()).isEqualTo(1);
        assertThat(run.report().skipped()).isEmpty();
    }

    @Test
    void aKitIsMatchedByItsExactNameThenWithoutRegardToCase() {
        Run run = run(root(REN, "scout: " + (T + HOUR) + "\nrogue: " + (T + HOUR) + "\nROGUE: " + (T + 2 * HOUR)
            + "\nMINER: " + (T + 3 * HOUR) + "\n"), false);

        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + HOUR);
        assertThat(store.memory.endsAt(REN, "rogue")).hasValue(T + HOUR);
        assertThat(store.memory.endsAt(REN, "rogue_2")).isEmpty();
        assertThat(store.memory.endsAt(REN, "miner")).hasValue(T + 3 * HOUR);
        assertThat(run.report().skipped()).containsExactly("1 kit cooldown belongs to a kit that is not a kit of"
            + " Glintwork and is not imported: ROGUE.");
    }

    @Test
    void aWaitOfAKitThatIsNoKeptKitLandsNowhereAndIsCounted() {
        CeKitImport.Kits kits = new CeKitImport.Kits(ids("Scout", "scout", "Villain", "villain"), Set.of("Scout"));
        String data = root(REN, "Villain: " + (T + HOUR) + "\nWarrior: " + (T + HOUR) + "\nScout: " + (T + HOUR)
            + "\n") + players(MIA, "Villain: " + (T + HOUR) + "\nWarrior: " + (T - HOUR) + "\n");

        Run run = run(data, kits, false, Duration.ofSeconds(10));

        assertThat(run.report().skipped()).containsExactly("3 kit cooldowns belong to kits that are not kits of"
            + " Glintwork and are not imported: Villain and Warrior.");
        assertThat(run.report().skippedCount()).isEqualTo(3);
        assertThat(run.report().warnings()).containsExactly("Data.yml holds 1 kit cooldown that has ended. It is not"
            + " imported.");
        assertThat(run.report().imported()).containsExactly("1 running kit cooldown of 1 player is imported with its"
            + " end time.");
        assertThat(store.memory.size()).isEqualTo(1);
        assertThat(store.memory.imported().join()).containsOnlyKeys(new Key(REN, "scout"));
    }

    @Test
    void theKitsOfAnotherKitNameAreNamedAtMostTenTimes() {
        StringBuilder kits = new StringBuilder();
        for (int kit = 1; kit <= 12; kit++) {
            kits.append("Kit").append(kit).append(": ").append(T + HOUR).append('\n');
        }

        Run run = run(root(REN, kits.toString()), false);

        assertThat(run.report().skipped()).containsExactly("12 kit cooldowns belong to kits that are not kits of"
            + " Glintwork and are not imported: Kit1, Kit2, Kit3, Kit4, Kit5, Kit6, Kit7, Kit8, Kit9, Kit10 and 2"
            + " more.");
    }

    @Test
    void aKitNameThatWouldMoveTheLineIsCut() {
        Run run = run(root(REN, "'Set it': " + (T + HOUR) + "\n'To use it': " + (T + HOUR) + "\n'Import again': "
            + (T + HOUR) + "\n'x by hand': " + (T + HOUR) + "\n'q has errors': " + (T + HOUR)
            + "\n'z could not be read': " + (T + HOUR) + "\n"), false);

        String line = run.report().skipped().getFirst();
        assertThat(line).isEqualTo("6 kit cooldowns belong to kits that are not kits of Glintwork and are not"
            + " imported: ..., To..., Import..., x..., q... and z....");
        assertThat(CeLineKind.of(true, line)).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(CeLineKind.open(line)).isFalse();
    }

    @Test
    void anEntryWithoutAPlayerIdOrAnEndTimeIsCounted() {
        String data = "Steve:\n  GKitz:\n    Scout: " + (T + HOUR) + "\n" + root(REN, "Scout: soon\nMiner: 1.5\n"
            + "Rogue:\n  At: 5\n") + players(MIA, "Scout: [1, 2]\n") + "Players2:\n  Name: x\nVersion: 3\n";

        Run run = run(data, false);

        assertThat(run.report().skipped()).containsExactly("5 entries are no player id or no end time and are not"
            + " imported.");
        assertThat(run.report().skippedCount()).isEqualTo(5);
        assertThat(run.report().read()).isEqualTo(5);
        assertThat(run.report().imported()).isEmpty();
        assertThat(run("x:\n  GKitz:\n    Scout: 5\n", false).report().skipped()).containsExactly("1 entry is no"
            + " player id or no end time and is not imported.");
    }

    @Test
    void aDataFileWithoutCooldownsGivesNoLineAndAsksNoStore() {
        Run run = run("Players: {}\n", false);

        assertThat(run.report()).isEqualTo(ImportReport.builder().build());
        assertThat(run.nothing()).isEqualTo("It holds no kit cooldowns.");
        assertThat(store.imports).isZero();
        assertThat(store.merges).isZero();
    }

    @Test
    void aWaitIsNeverShortened() {
        store.memory.begin(REN, "scout", T + 5 * HOUR);

        Run run = run(root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T + HOUR) + "\n"), false);

        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + 5 * HOUR);
        assertThat(store.memory.endsAt(REN, "miner")).hasValue(T + HOUR);
        assertThat(run.report().imported()).containsExactly("1 running kit cooldown of 1 player is imported with its"
            + " end time.");
        assertThat(run.report().warnings()).containsExactly("Data.yml holds 1 running kit cooldown that ends no later"
            + " than the wait Glintwork holds for that player and kit. It is not imported, so that wait stays.");
        assertThat(store.writes).containsOnlyKeys(new Key(REN, "miner"));
        assertThat(store.memory.imported().join()).containsOnlyKeys(new Key(REN, "scout"), new Key(REN, "miner"));
    }

    @Test
    void waitsThatGlintworkHoldsWithALaterEndGiveANoteAndAreTakenOnce() {
        store.memory.begin(REN, "scout", T + 5 * HOUR);
        store.memory.begin(MIA, "miner", T + 2 * HOUR);
        String data = root(REN, "Scout: " + (T + HOUR) + "\n") + players(MIA, "Miner: " + (T + 2 * HOUR) + "\n");

        Run preview = run(data, true);
        Run apply = run(data, false);

        assertThat(apply).isEqualTo(preview);
        assertThat(apply.report().warnings()).containsExactly("Data.yml holds 2 running kit cooldowns that end no"
            + " later than the waits Glintwork holds for those players and kits. They are not imported, so those"
            + " waits stay.");
        assertThat(apply.report().imported()).isEmpty();
        assertThat(apply.report().skipped()).isEmpty();
        assertThat(CeLineKind.of(false, apply.report().warnings().getFirst())).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.open(apply.report().warnings().getFirst())).isFalse();
        assertThat(store.writes).isEmpty();
        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + 5 * HOUR);
        assertThat(store.memory.imported().join()).containsOnly(Map.entry(new Key(REN, "scout"), T + HOUR),
            Map.entry(new Key(MIA, "miner"), T + 2 * HOUR));
        assertThat(store.memory.reset(REN, "scout")).isTrue();
        Run again = run(data, false);
        assertThat(again.report()).isEqualTo(ImportReport.builder().read(2).build());
        assertThat(again.nothing()).isEqualTo("Nothing to import: its running kit cooldowns were imported before.");
        assertThat(store.memory.endsAt(REN, "scout")).isEmpty();
    }

    @Test
    void anAdminResetSurvivesALaterApply() {
        String data = root(REN, "Scout: " + (T + HOUR) + "\n");
        run(data, false);
        assertThat(store.memory.reset(REN, "scout")).isTrue();

        Run again = run(data, false);

        assertThat(store.memory.endsAt(REN, "scout")).isEmpty();
        assertThat(again.report()).isEqualTo(ImportReport.builder().read(1).build());
        assertThat(again.nothing()).isEqualTo("Nothing to import: its running kit cooldowns were imported before.");
        assertThat(store.merges).isEqualTo(1);
    }

    @Test
    void aWaitThatCrazyEnchantmentsExtendedAfterAnApplyIsTaken() {
        run(root(REN, "Scout: " + (T + HOUR) + "\n"), false);

        Run again = run(root(REN, "Scout: " + (T + 4 * HOUR) + "\n"), false);

        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + 4 * HOUR);
        assertThat(again.report().imported()).containsExactly("1 running kit cooldown of 1 player is imported with"
            + " its end time.");
        assertThat(store.memory.imported().join()).containsExactly(Map.entry(new Key(REN, "scout"), T + 4 * HOUR));
    }

    @Test
    void aClaimBetweenTheComputationAndTheBatchKeepsTheLaterEnd() {
        store.beforeMerge = () -> {
            store.memory.begin(REN, "scout", T + 6 * HOUR);
            store.memory.begin(MIA, "scout", T + HOUR);
        };

        run(root(REN, "Scout: " + (T + 2 * HOUR) + "\n") + root(MIA, "Scout: " + (T + 2 * HOUR) + "\n"), false);

        assertThat(store.memory.endsAt(REN, "scout")).hasValue(T + 6 * HOUR);
        assertThat(store.memory.endsAt(MIA, "scout")).hasValue(T + 2 * HOUR);
    }

    @Test
    void thePreviewGivesTheLinesOfTheApplyAndWritesNothing() {
        String data = root(REN, "Scout: " + (T + HOUR) + "\nWarrior: " + (T + HOUR) + "\nMiner: " + (T - 1) + "\n");

        Run preview = run(data, true);

        assertThat(store.merges).isZero();
        assertThat(store.imports).isEqualTo(1);
        assertThat(store.memory.size()).isZero();
        assertThat(store.memory.imported().join()).isEmpty();
        Run apply = run(data, false);
        assertThat(apply).isEqualTo(preview);
        assertThat(store.merges).isEqualTo(1);
    }

    @Test
    void aSecondApplyWritesNothingAndSaysSo() {
        String data = root(REN, "Scout: " + (T + HOUR) + "\n") + players(MIA, "Miner: " + (T + HOUR) + "\n");
        run(data, false);

        Run preview = run(data, true);
        Run again = run(data, false);

        assertThat(again).isEqualTo(preview);
        assertThat(again.report().imported()).isEmpty();
        assertThat(again.report().importedCount()).isZero();
        assertThat(again.nothing()).isEqualTo("Nothing to import: its running kit cooldowns were imported before.");
        assertThat(store.merges).isEqualTo(1);
    }

    @Test
    void aStoreThatIsNotOpenGivesTheSameLineInThePreviewAndTheApply() {
        store.importFailure = new IllegalStateException("the store is not open");
        String data = root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T + HOUR) + "\nWarrior: " + (T + HOUR)
            + "\n");

        Run preview = run(data, true);
        Run apply = run(data, false);

        assertThat(apply).isEqualTo(preview);
        assertThat(apply.report().skipped()).containsExactly("1 kit cooldown belongs to a kit that is not a kit of"
            + " Glintwork and is not imported: Warrior.", "Data.yml holds 2 running kit cooldowns. The kit cooldown"
            + " store is not open, so none is imported. Fix it and import again.");
        assertThat(apply.report().skippedCount()).isEqualTo(3);
        assertThat(apply.report().imported()).isEmpty();
        assertThat(store.merges).isZero();
        assertThat(store.memory.size()).isZero();
        assertThat(CeLineKind.of(true, apply.report().skipped().get(1))).isEqualTo(CeLineKind.AGAIN);
    }

    @Test
    void aStoreThatDoesNotAnswerGivesTheSameLineToImportAgainInThePreviewAndTheApply() {
        store.hold = true;
        String data = root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T + HOUR) + "\n");

        Run preview = run(data, KITS, true, Duration.ofMillis(50));
        Run apply = run(data, KITS, false, Duration.ofMillis(50));

        assertThat(apply).isEqualTo(preview);
        assertThat(apply.report().skipped()).containsExactly("Data.yml holds 2 running kit cooldowns. The kit"
            + " cooldown store did not answer in time, so none is imported. Import again.");
        assertThat(apply.report().skippedCount()).isEqualTo(2);
        assertThat(CeLineKind.of(true, apply.report().skipped().getFirst())).isEqualTo(CeLineKind.AGAIN);
        assertThat(store.merges).isZero();
        assertThat(run(root(REN, "Scout: " + (T + HOUR) + "\n"), KITS, false, Duration.ofMillis(50)).report()
            .skipped()).containsExactly("Data.yml holds 1 running kit cooldown. The kit cooldown store did not answer"
                + " in time, so none is imported. Import again.");
    }

    @Test
    void aBatchThatFailsGivesALineToImportAgainAndNoImportedLine() {
        store.mergeFailure = new IllegalStateException("disk I/O error");

        Run run = run(root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T + HOUR) + "\n"), false);

        assertThat(run.report().imported()).isEmpty();
        assertThat(run.report().skipped()).containsExactly("Data.yml holds 2 running kit cooldowns to import. They"
            + " could not be saved: disk I/O error. Fix it and import again.");
        assertThat(run.report().skippedCount()).isEqualTo(2);
        assertThat(store.memory.size()).isZero();
        store.mergeFailure = null;
        assertThat(run(root(REN, "Scout: " + (T + HOUR) + "\n"), false).report().imported()).hasSize(1);
    }

    @Test
    void aBatchThatDoesNotEndInTimeGivesALineToImportAgain() {
        store.holdMerge = true;

        Run run = run(root(REN, "Scout: " + (T + HOUR) + "\n"), KITS, false, Duration.ofMillis(50));
        Run two = run(root(REN, "Scout: " + (T + HOUR) + "\nMiner: " + (T + HOUR) + "\n"), KITS, false,
            Duration.ofMillis(50));

        assertThat(run.report().skipped()).containsExactly("Data.yml holds 1 running kit cooldown to import. The kit"
            + " cooldown store did not answer in time, so it may not be saved. Import again: a later import takes"
            + " only what is not saved.");
        assertThat(run.report().imported()).isEmpty();
        assertThat(two.report().skipped()).containsExactly("Data.yml holds 2 running kit cooldowns to import. The"
            + " kit cooldown store did not answer in time, so they may not be saved. Import again: a later import"
            + " takes only what is not saved.");
        assertThat(two.report().skippedCount()).isEqualTo(2);
        assertThat(CeLineKind.of(true, two.report().skipped().getFirst())).isEqualTo(CeLineKind.AGAIN);
    }

    @Test
    void theClockIsReadOncePerRun() {
        Store own = new Store(new MemoryKitCooldowns(Clock.fixed(NOW, ZoneOffset.UTC)));
        ImportReport.Builder report = ImportReport.builder();

        new CeKitCooldowns(own, clock, Duration.ofSeconds(10)).run(CeConfigFixture.parse(root(REN, "Scout: "
            + (T + HOUR) + "\nMiner: " + (T + 2 * HOUR) + "\nRogue: " + (T - HOUR) + "\n")), KITS, false, report);

        assertThat(report.build().imported()).hasSize(1);
        assertThat(clock.reads).hasValue(1);
    }

    @Test
    void theImportedLineCountsItsCooldownsAndNoOtherLineCountsAny() {
        assertThat(CeKitCooldowns.imported("3 running kit cooldowns of 2 players are imported with their end times."))
            .isEqualTo(3);
        assertThat(CeKitCooldowns.imported("1 running kit cooldown of 1 player is imported with its end time."))
            .isEqualTo(1);
        assertThat(CeKitCooldowns.imported("viper: max-level 3 to 7")).isZero();
        assertThat(CeKitCooldowns.imported("Kit Scout is imported as kits/scout.yml: 1 item, 0 preview items, 0"
            + " commands, cooldown 1h.")).isZero();
    }

    /** A clock whose time the test sets, and that counts how often it is read. */
    private static final class HandClock extends Clock {

        private final AtomicInteger reads = new AtomicInteger();
        private volatile Instant now;

        HandClock(Instant now) {
            this.now = now;
        }

        void set(Instant time) {
            now = time;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            reads.incrementAndGet();
            return now;
        }
    }

    /** A store in memory that counts its reads and batches and can fail them or leave them unanswered. */
    private static final class Store implements KitCooldowns {

        final MemoryKitCooldowns memory;
        final Map<Key, Long> writes = new LinkedHashMap<>();
        final List<Map<Key, Long>> records = new ArrayList<>();
        int imports;
        int merges;
        boolean hold;
        boolean holdMerge;
        @Nullable RuntimeException importFailure;
        @Nullable RuntimeException mergeFailure;
        Runnable beforeMerge = () -> { };

        Store(MemoryKitCooldowns memory) {
            this.memory = memory;
        }

        @Override
        public boolean ready() {
            return memory.ready();
        }

        @Override
        public OptionalLong endsAt(UUID player, String kit) {
            return memory.endsAt(player, kit);
        }

        @Override
        public OptionalLong begin(UUID player, String kit, long endsAt) {
            return memory.begin(player, kit, endsAt);
        }

        @Override
        public void revert(UUID player, String kit, OptionalLong earlier) {
            memory.revert(player, kit, earlier);
        }

        @Override
        public void save(UUID player, String kit) {
            memory.save(player, kit);
        }

        @Override
        public void failed(UUID player, String kit) {
            memory.failed(player, kit);
        }

        @Override
        public boolean reset(UUID player, String kit) {
            return memory.reset(player, kit);
        }

        @Override
        public CompletableFuture<Map<Key, Long>> imported() {
            imports++;
            if (hold) {
                return new CompletableFuture<>();
            }
            return importFailure == null ? memory.imported() : CompletableFuture.failedFuture(importFailure);
        }

        @Override
        public CompletableFuture<Void> merge(Map<Key, Long> write, Map<Key, Long> record) {
            merges++;
            if (holdMerge) {
                return new CompletableFuture<>();
            }
            if (mergeFailure != null) {
                return CompletableFuture.failedFuture(mergeFailure);
            }
            beforeMerge.run();
            writes.putAll(write);
            records.add(record);
            return memory.merge(write, record);
        }
    }
}
