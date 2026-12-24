package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.command.CeCommands;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Importer;
import so.alaz.taffy.platform.Scheduler;

class CeAliasSwitchTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/config.yml");
    private static final String IMPORTED = "config.yml: import.ce-aliases false to true";
    private static final String ON = "import.ce-aliases is on: once the server has restarted without"
        + " CrazyEnchantments, /ce, /enchanter, /tinkerer, /blacksmith, /bs and /gkitz run Glintwork commands, unless"
        + " another plugin has the name. They ask for Glintwork permissions, which /glintwork import crazyenchantments"
        + " permissions lists.";
    private static final String NOT_EDITED = "config.yml could not be edited, so import.ce-aliases is not set. For"
        + " /ce, /tinkerer and /blacksmith to run Glintwork commands, set import.ce-aliases to true in config.yml.";

    @TempDir
    Path plugins;
    private Path source;
    private Path data;
    private Path config;
    private final Stub importer = new Stub();
    private final List<Runnable> queued = new ArrayList<>();
    private CeAliasSwitch aliasSwitch;

    /** An import that gives the report it holds. */
    private static final class Stub implements Importer {

        private CompletableFuture<ImportReport> result =
            CompletableFuture.completedFuture(ImportReport.builder().build());
        private final List<Boolean> runs = new ArrayList<>();

        @Override
        public String id() {
            return CeImporter.ID;
        }

        @Override
        public String displayName() {
            return "CrazyEnchantments";
        }

        @Override
        public boolean present() {
            return true;
        }

        @Override
        public CompletableFuture<ImportReport> run(boolean dryRun) {
            runs.add(dryRun);
            return result;
        }
    }

    @BeforeEach
    void folders() throws IOException {
        source = Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        data = Files.createDirectories(plugins.resolve("Glintwork"));
        config = data.resolve("config.yml");
        Files.writeString(config, SHIPPED);
        aliasSwitch = new CeAliasSwitch(importer, (dryRun, config) -> importer.run(dryRun), source, data,
            queued::add);
    }

    private ImportReport run(boolean dryRun) {
        CompletableFuture<ImportReport> result = aliasSwitch.run(dryRun);
        assertThat(result).isNotDone();
        queued.forEach(Runnable::run);
        queued.clear();
        return result.join();
    }

    private List<Path> backups() throws IOException {
        Path folder = data.resolve(CeImporter.BACKUPS);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.toList();
        }
    }

    private static Settings settings(String text) throws Exception {
        return Settings.read(CeConfigFixture.parse(text), "config.yml");
    }

    @Test
    void itIsTheImportItWraps() {
        assertThat(aliasSwitch.id()).isEqualTo("crazyenchantments");
        assertThat(aliasSwitch.displayName()).isEqualTo("CrazyEnchantments");
        assertThat(aliasSwitch.present()).isTrue();
    }

    @Test
    void anApplyRunTurnsTheSwitchOnAndKeepsTheCommentsOfTheFile() throws Exception {
        ImportReport report = run(false);

        assertThat(importer.runs).containsExactly(false);
        assertThat(report.imported()).containsExactly(IMPORTED);
        assertThat(report.warnings()).containsExactly(ON);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.importedCount()).isEqualTo(1);
        String written = Files.readString(config);
        assertThat(written).isEqualTo(SHIPPED.replace("  ce-aliases: false", "  ce-aliases: true"));
        assertThat(written).isNotEqualTo(SHIPPED);
        assertThat(settings(written).imports().ceAliases()).isTrue();
        assertThat(backups()).hasSize(1);
        assertThat(Files.readString(backups().getFirst())).isEqualTo(SHIPPED);
    }

    @Test
    void aFileWithoutTheKeyGainsItAtTheEnd() throws Exception {
        String older = "# The settings of a server.\nmetrics:\n  enabled: false # no statistics\n";
        Files.writeString(config, older);

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly("config.yml: import.ce-aliases none to true");
        assertThat(report.warnings()).containsExactly(ON);
        assertThat(Files.readString(config)).isEqualTo(older + "import:\n  ce-aliases: true\n");
        assertThat(settings(Files.readString(config)).imports().ceAliases()).isTrue();
    }

    @Test
    void thePreviewShowsTheSameLinesAndWritesNothing() throws Exception {
        ImportReport preview = run(true);
        assertThat(Files.readString(config)).isEqualTo(SHIPPED);
        assertThat(backups()).isEmpty();

        ImportReport applied = run(false);

        assertThat(importer.runs).containsExactly(true, false);
        assertThat(preview).isEqualTo(applied);
        assertThat(preview.imported()).containsExactly(IMPORTED);
    }

    @Test
    void aSecondImportChangesNothing() throws Exception {
        run(false);
        String once = Files.readString(config);

        ImportReport second = run(false);

        assertThat(second.imported()).isEmpty();
        assertThat(second.warnings()).isEmpty();
        assertThat(second.skipped()).isEmpty();
        assertThat(Files.readString(config)).isEqualTo(once);
        assertThat(backups()).hasSize(1);
        assertThat(run(true)).isEqualTo(second);
    }

    @Test
    void aBrokenConfigGetsTheLineThatNamesTheKey() throws Exception {
        for (String broken : List.of("lore: {position: sideways}\n", "import: [\n", "import: true\n")) {
            Files.writeString(config, broken);

            ImportReport report = run(false);

            assertThat(report.skipped()).as(broken).containsExactly(NOT_EDITED);
            assertThat(report.imported()).isEmpty();
            assertThat(report.warnings()).isEmpty();
            assertThat(Files.readString(config)).isEqualTo(broken);
        }
        Files.delete(config);
        assertThat(run(false).skipped()).containsExactly(NOT_EDITED);
        assertThat(Files.exists(config)).isFalse();
        assertThat(backups()).isEmpty();
    }

    @Test
    void aKeyInAFormTheEditDoesNotChangeGetsTheSameLine() throws Exception {
        for (String form : List.of("import: {ce-aliases: false}\n", "import:\n  \"ce-aliases\": false\n",
            "import:\n  ce-aliases: false\n  ce-aliases : false\n")) {
            Files.writeString(config, form);

            ImportReport report = run(false);

            assertThat(report.skipped()).as(form).containsExactly(NOT_EDITED);
            assertThat(report.imported()).isEmpty();
            assertThat(Files.readString(config)).isEqualTo(form);
        }
        assertThat(backups()).isEmpty();
    }

    @Test
    void aFileThatIsNotUtf8GetsTheSameLine() throws Exception {
        Files.write(config, new byte[] {'a', ':', ' ', (byte) 0xE9, '\n'});

        assertThat(run(false).skipped()).containsExactly(NOT_EDITED);
    }

    @Test
    void theLinesAndCountsOfTheImportAreKept() {
        importer.result = CompletableFuture.completedFuture(ImportReport.builder().read(7)
            .imported("config.yml: enchanting.limit 10 to 6").imported(3).skipped("a value is not imported")
            .skipped(2).warning("a note").build());

        ImportReport report = run(false);

        assertThat(report.read()).isEqualTo(7);
        assertThat(report.imported()).containsExactly("config.yml: enchanting.limit 10 to 6", IMPORTED);
        assertThat(report.importedCount()).isEqualTo(5);
        assertThat(report.skipped()).containsExactly("a value is not imported");
        assertThat(report.skippedCount()).isEqualTo(3);
        assertThat(report.warnings()).containsExactly("a note", ON);
    }

    @Test
    void withoutTheFolderOfCrazyEnchantmentsNothingIsSet() throws Exception {
        Files.delete(source);
        ImportReport before = ImportReport.builder().read(1).warning("a note").build();
        importer.result = CompletableFuture.completedFuture(before);

        assertThat(run(false)).isEqualTo(before);
        assertThat(Files.readString(config)).isEqualTo(SHIPPED);
    }

    @Test
    void aFailedImportStaysFailed() throws Exception {
        importer.result = CompletableFuture.failedFuture(new IllegalStateException("the plugin is not enabled"));

        CompletableFuture<ImportReport> result = aliasSwitch.run(false);

        assertThat(result).isCompletedExceptionally();
        assertThat(queued).isEmpty();
        assertThat(Files.readString(config)).isEqualTo(SHIPPED);
    }

    @Test
    void aFailedImportShowsItsOwnReasonToTheOwner() {
        IllegalStateException reason = new IllegalStateException("the plugin is not enabled");
        for (Throwable thrown : List.of(reason, new CompletionException(reason))) {
            importer.result = CompletableFuture.failedFuture(thrown);
            AtomicReference<Throwable> shown = new AtomicReference<>();

            aliasSwitch.run(false).whenComplete((report, failure) -> shown.set(failure));

            assertThat(shown.get()).isSameAs(reason);
            assertThat(shown.get().getMessage()).isEqualTo("the plugin is not enabled");
        }
    }

    /** The import of a server whose CrazyEnchantments {@code config.yml} is the default with {@code edits} made. */
    private CeAliasSwitch real(Consumer<YamlConfiguration> edits) throws IOException {
        CeImporter real = importer(edits, mock(Scheduler.class));
        return new CeAliasSwitch(real, (dryRun, file) -> CompletableFuture.completedFuture(real.work(dryRun, file)),
            source, data, queued::add);
    }

    private CeImporter importer(Consumer<YamlConfiguration> edits, Scheduler scheduler) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        edits.accept(yaml);
        Files.writeString(source.resolve("config.yml"), yaml.saveToString());
        Files.writeString(data.resolve("categories.yml"), CeConfigFixture.shipped("/categories.yml"));
        CeAliases aliases = CeAliases.load();
        CeDefaults defaults = CeDefaults.load();
        return new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, Set::of, Set::of),
            new CeTextImport(aliases, defaults), new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS, CeConfigFixture.MATERIAL), CeFilesFixture.files(), () -> "en",
            () -> false, scheduler);
    }

    @Test
    void anOwnerWhoAppliesAnEditedLimitIsToldToReloadAndToRestart() throws Exception {
        Scheduler scheduler = mock(Scheduler.class);
        when(scheduler.async(any())).thenAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return true;
        });
        CeAliasSwitch joined = new CeAliasSwitch(
            importer(yaml -> yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5), scheduler), source, data,
            Runnable::run);
        Instant now = Instant.parse("2026-12-22T15:30:00Z");
        CeReportRun run = new CeReportRun(joined::detailed, new CeReportFiles(data, ZoneOffset.UTC),
            () -> CompletableFuture.completedFuture(new CeItemSample(12, 12, 5, 31, 7)), () -> now, ZoneOffset.UTC,
            "0.3.0");

        CeReportRun.Result result = run.run(false).join();

        assertThat(result.report().imported()).startsWith("config.yml: enchanting.limit 10 to 5").endsWith(IMPORTED);
        assertThat(Files.readString(data.resolve(result.file()))).endsWith("\n== Next ==\nRun /glintwork reload to"
            + " put the changed files in effect.\nRestart the server without CrazyEnchantments to put"
            + " import.ce-aliases in effect.\n");
        assertThat(settings(Files.readString(config)).imports().ceAliases()).isTrue();
    }

    @Test
    void theReportByFileHoldsTheLinesOfTheKeyUnderConfigYml() throws Exception {
        Scheduler scheduler = mock(Scheduler.class);
        when(scheduler.async(any())).thenAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return true;
        });
        CeAliasSwitch joined = new CeAliasSwitch(
            importer(yaml -> yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5), scheduler), source, data,
            Runnable::run);

        CeReport preview = joined.detailed(true).join();
        assertThat(Files.readString(config)).isEqualTo(SHIPPED);
        CeReport applied = joined.detailed(false).join();

        assertThat(applied).isEqualTo(preview);
        assertThat(applied.sections()).hasSize(9);
        CeSection section = applied.sections().getFirst();
        assertThat(section.file()).isEqualTo("config.yml");
        assertThat(section.lines().imported()).startsWith("config.yml: enchanting.limit 10 to 5").endsWith(IMPORTED);
        assertThat(section.lines().warnings()).contains(ON);
        assertThat(applied.flat().imported()).isEqualTo(section.lines().imported());
        assertThat(backups().stream().filter(copy -> copy.getFileName().toString().startsWith("config.yml.")))
            .hasSize(1);
        assertThat(joined.detailed(false).join().flat().imported()).isEmpty();
    }


    @Test
    void anImportThatAlsoChangesSettingsWritesTheFileOnceAndKeepsOneCopyOfTheFileAsItWas() throws Exception {
        aliasSwitch = real(yaml -> yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5));

        ImportReport preview = run(true);
        assertThat(Files.readString(config)).isEqualTo(SHIPPED);
        assertThat(backups()).isEmpty();
        ImportReport applied = run(false);

        assertThat(applied).isEqualTo(preview);
        assertThat(applied.imported()).contains("config.yml: enchanting.limit 10 to 5", IMPORTED);
        assertThat(applied.warnings()).contains(ON);
        Settings written = settings(Files.readString(config));
        assertThat(written.enchant().limit()).isEqualTo(5);
        assertThat(written.imports().ceAliases()).isTrue();
        List<Path> copies = backups().stream()
            .filter(copy -> copy.getFileName().toString().startsWith("config.yml.")).toList();
        assertThat(copies).hasSize(1);
        assertThat(Files.readString(copies.getFirst())).isEqualTo(SHIPPED);
        String once = Files.readString(config);

        ImportReport second = run(false);

        assertThat(second.imported()).isEmpty();
        assertThat(second.warnings()).doesNotContain(ON);
        assertThat(Files.readString(config)).isEqualTo(once);
        assertThat(backups()).hasSameSizeAs(copies);
    }

    @Test
    void anImportThatChangesNoSettingStillTurnsTheSwitchOnWithOneCopy() throws Exception {
        aliasSwitch = real(yaml -> { });

        ImportReport applied = run(false);

        assertThat(applied.imported()).containsExactly(IMPORTED);
        assertThat(Files.readString(config)).isEqualTo(SHIPPED.replace("  ce-aliases: false", "  ce-aliases: true"));
        assertThat(backups()).hasSize(1);
        assertThat(Files.readString(backups().getFirst())).isEqualTo(SHIPPED);
    }

    @Test
    void aSwitchTheImportCannotSetLeavesTheImportedSettingsInOneWrite() throws Exception {
        String form = SHIPPED.replace("import:\n  ce-aliases: false", "import: {ce-aliases: false}");
        assertThat(form).isNotEqualTo(SHIPPED);
        Files.writeString(config, form);
        aliasSwitch = real(yaml -> yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5));

        ImportReport applied = run(false);

        assertThat(applied.skipped()).contains(NOT_EDITED);
        assertThat(applied.imported()).contains("config.yml: enchanting.limit 10 to 5").doesNotContain(IMPORTED);
        assertThat(settings(Files.readString(config)).enchant().limit()).isEqualTo(5);
        assertThat(settings(Files.readString(config)).imports().ceAliases()).isFalse();
        assertThat(backups()).hasSize(1);
    }

    @Test
    void onlyAChangeAReloadPutsInEffectAsksForAReload() throws Exception {
        ImportReport none = ImportReport.builder().build();
        ImportReport onlyTheSwitch = run(false);
        importer.result = CompletableFuture.completedFuture(ImportReport.builder()
            .imported("config.yml: enchanting.limit 10 to 6").build());
        Files.writeString(config, SHIPPED);
        ImportReport both = run(false);
        ImportReport counted = ImportReport.builder().imported(2).build();

        assertThat(onlyTheSwitch.imported()).containsExactly(IMPORTED);
        assertThat(both.imported()).hasSize(2).contains(IMPORTED);
        assertThat(CeAliasSwitch.reloads(none)).isFalse();
        assertThat(CeAliasSwitch.reloads(onlyTheSwitch)).isFalse();
        assertThat(CeAliasSwitch.reloads(both)).isTrue();
        assertThat(CeAliasSwitch.reloads(importer.result.join())).isTrue();
        assertThat(CeAliasSwitch.reloads(counted)).isTrue();
    }

    @Test
    void importedKitCooldownsAskForNoReload() {
        String cooldowns = "3 running kit cooldowns of 2 players are imported with their end times.";
        ImportReport only = ImportReport.builder().imported(cooldowns).imported(2).build();
        ImportReport one = ImportReport.builder().imported("1 running kit cooldown of 1 player is imported with its"
            + " end time.").build();
        ImportReport withSwitch = ImportReport.builder().imported(cooldowns).imported(2).imported(IMPORTED).build();
        ImportReport withFile = ImportReport.builder().imported(cooldowns).imported(2)
            .imported("config.yml: enchanting.limit 10 to 6").build();

        assertThat(CeAliasSwitch.reloads(only)).isFalse();
        assertThat(CeAliasSwitch.reloads(one)).isFalse();
        assertThat(CeAliasSwitch.reloads(withSwitch)).isFalse();
        assertThat(CeAliasSwitch.restarts(withSwitch)).isTrue();
        assertThat(CeAliasSwitch.reloads(withFile)).isTrue();
        assertThat(CeAliasSwitch.restarts(only)).isFalse();
    }

    @Test
    void theSwitchNamesEveryCommandNameItTurnsOn() {
        assertThat(CeAliasSwitch.ON).contains("/ce, /enchanter, /tinkerer, /blacksmith, /bs and /gkitz run Glintwork"
            + " commands");
        assertThat(CeAliasSwitch.ON).isEqualTo(ON);
        for (String label : List.of(CeCommands.MAIN.getFirst(), CeCommands.MAIN.get(1),
            CeCommands.TINKERER.getFirst(), CeCommands.BLACKSMITH.getFirst(), CeCommands.BLACKSMITH.getLast(),
            CeCommands.KITS.getFirst())) {
            assertThat(CeAliasSwitch.ON).containsPattern("/" + label + "\\b");
        }
    }

    @Test
    void anOwnerWhoTurnedTheSwitchOffGetsItOnAgainWithTheNextApply() throws Exception {
        run(false);
        Files.writeString(config, Files.readString(config).replace("ce-aliases: true", "ce-aliases: false"));

        assertThat(run(false).imported()).containsExactly(IMPORTED);
        assertThat(settings(Files.readString(config)).imports().ceAliases()).isTrue();
    }
}
