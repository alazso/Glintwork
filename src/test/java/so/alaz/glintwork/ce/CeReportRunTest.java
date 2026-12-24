package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.taffy.platform.Scheduler;

class CeReportRunTest {

    private static final String ENCHANTMENTS = """
        Enchantments:
          Viper:
            Enabled: true
            Name: '&7Viper'
            MaxPower: 7
            Enchantment-Type: 'Sword'
            Categories:
              - Common
              - Rare
              - Legendary
            Chance-System:
              Base: 10
              Increase: 5
        """;
    private static final String IMPORTS = "Glintwork/imports/";

    @TempDir
    Path plugins;
    private Path source;
    private Path data;
    private Instant now = Instant.parse("2026-12-22T15:30:00Z");
    private boolean enabled = true;
    private Supplier<CompletableFuture<CeItemSample>> sample =
        () -> CompletableFuture.completedFuture(new CeItemSample(12, 12, 5, 31, 7));
    private CeImporter importer;
    private CeReportRun run;

    @BeforeEach
    void folders() throws IOException {
        source = plugins.resolve("CrazyEnchantments");
        data = plugins.resolve("Glintwork");
        Files.createDirectories(data.resolve("enchantments"));
        Files.createDirectories(data.resolve("lang"));
        try (InputStream stream = getClass().getResourceAsStream("/enchantments/viper.yml")) {
            Files.write(data.resolve("enchantments/viper.yml"), stream.readAllBytes());
        }
        Files.writeString(data.resolve("lang/en.yml"), CeTextImportTest.shipped());
        Files.writeString(data.resolve("groups.yml"), GroupsEditTest.shipped());
        Files.writeString(data.resolve("categories.yml"), CeConfigFixture.shipped("/categories.yml"));
        Files.writeString(data.resolve("config.yml"), CeConfigFixture.shipped("/config.yml"));
        Files.writeString(data.resolve("tinkerer.yml"), CeConfigFixture.shipped("/tinkerer.yml"));
        Files.writeString(data.resolve("enchantments/blast.yml"), CeConfigFixture.shipped("/enchantments/blast.yml"));
        CeAliases aliases = CeAliases.load();
        CeDefaults defaults = CeDefaults.load();
        Scheduler scheduler = mock(Scheduler.class);
        when(scheduler.async(any())).thenAnswer(call -> {
            if (enabled) {
                call.<Runnable>getArgument(0).run();
            }
            return enabled;
        });
        importer = new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults,
            () -> Set.of("sword"), () -> Set.of("common", "rare", "legendary")), new CeTextImport(aliases, defaults),
            new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS, CeConfigFixture.MATERIAL), CeFilesFixture.files(), () -> "en",
            scheduler);
        run = run(ZoneOffset.UTC);
    }

    private CeReportRun run(ZoneId zone) {
        return run(() -> now, zone);
    }

    private CeReportRun run(InstantSource clock, ZoneId zone) {
        return new CeReportRun(importer, new CeReportFiles(data, zone), () -> sample.get(), clock, zone, "0.3.0");
    }

    /** Writes every file of CrazyEnchantments the import changes a file for, each with an edit. */
    private void everything() throws IOException {
        Files.createDirectories(source);
        YamlConfiguration config = CeConfigFixture.source();
        config.set("Categories.Common.Cost", 35);
        config.set("Settings.Prefix", "&8[&aServer&8] ");
        Files.writeString(source.resolve("config.yml"), config.saveToString());
        Files.writeString(source.resolve("Enchantments.yml"), ENCHANTMENTS);
        Files.writeString(source.resolve("Enchantment-Types.yml"), CeGroupImportTest.types(CeDefaults.load(),
            lists -> lists.get("Helmet").add("CARVED_PUMPKIN")).saveToString());
        YamlConfiguration blocks = new YamlConfiguration();
        blocks.set("Block-List", List.of("STONE", "GOLD_BLOCK", "DIAMOND_SWORD"));
        Files.writeString(source.resolve("BlockList.yml"), blocks.saveToString());
        YamlConfiguration tinker = CeConfigFixture.source(CeKeys.TINKER);
        tinker.set("Settings.Currency", "Vault");
        tinker.set("Tinker.Vanilla-Enchantments.DAMAGE_ALL", "50, 2");
        tinker.set("Tinker.Crazy-Enchantments.Viper.Book", "9, 9");
        Files.writeString(source.resolve("Tinker.yml"), tinker.saveToString());
        YamlConfiguration heads = CeConfigFixture.source(CeKeys.HEADS);
        heads.set("HeadOdds.ZOMBIE_HEAD", 0.5);
        Files.writeString(source.resolve("HeadMap.yml"), heads.saveToString());
        Files.writeString(source.resolve("Messages.yml"), "Messages:\n  Prefix: 'x'\n");
    }

    /** Every file under the plugins folder with its bytes as text. */
    private TreeMap<String, String> tree() throws IOException {
        TreeMap<String, String> tree = new TreeMap<>();
        try (Stream<Path> files = Files.walk(plugins)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                tree.put(plugins.relativize(file).toString().replace('\\', '/'),
                    new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1));
            }
        }
        return tree;
    }

    /** The files under the plugins folder outside the folder of the report files. */
    private TreeMap<String, String> others() throws IOException {
        TreeMap<String, String> tree = tree();
        tree.keySet().removeIf(name -> name.startsWith(IMPORTS));
        return tree;
    }

    private List<String> reports() throws IOException {
        return tree().keySet().stream().filter(name -> name.startsWith(IMPORTS))
            .map(name -> name.substring(IMPORTS.length())).toList();
    }

    private String report(CeReportRun.Result result) throws IOException {
        return Files.readString(data.resolve(result.file()));
    }

    private static String body(String text) {
        return text.substring(text.indexOf("== "), text.indexOf("== Next =="));
    }

    /** The lines of {@code text} under the heading {@code heading} of any section. */
    private static List<String> under(String text, String heading) {
        List<String> lines = new ArrayList<>();
        boolean inside = false;
        for (String line : text.split("\n")) {
            if (line.startsWith("  ")) {
                if (inside) {
                    lines.add(line);
                }
            } else {
                inside = line.equals(heading);
            }
        }
        return lines;
    }

    @Test
    void anOwnerWhoPreviewsGetsOneNewReportFileAndNoOtherChange() throws IOException {
        everything();
        TreeMap<String, String> before = others();

        CeReportRun.Result result = run.run(true).join();

        assertThat(others()).isEqualTo(before);
        assertThat(reports()).containsExactly("crazyenchantments-20261222-153000-preview.txt");
        assertThat(result.file()).isEqualTo("imports/crazyenchantments-20261222-153000-preview.txt");
        assertThat(result.problem()).isNull();
        assertThat(result.report().imported()).hasSize(7);
        String text = report(result);
        assertThat(text).startsWith("Glintwork import report\nSource: CrazyEnchantments\n"
            + "Run: preview, nothing was written\nTime: 2026-12-22 15:30:00 +00:00\nGlintwork: 0.3.0\nTotals: ")
            .contains(" read, 7 to change, ").doesNotContain("\r");
        assertThat(under(text, "Imported:")).containsExactlyElementsOf(
            result.report().imported().stream().map(line -> "  + " + line).toList());
        assertThat(text).contains("== config.yml ==\nImported:\n  + categories.yml: common cost 20 xp_levels to 35"
            + " xp_levels\nSet by hand:\n  - " + CeConfigFixture.UNSOLD + "\n")
            .contains("\nNot imported:\n  - config.yml of CrazyEnchantments: Settings.Prefix")
            .contains("== GKitz.yml ==\nNot found.\n").contains("== Data.yml ==\nNot found.\n")
            .contains("== Messages.yml ==\nNotes:\n  ! Messages.yml of CrazyEnchantments is not imported.");
    }

    @Test
    void anOwnerInLosAngelesReadsTheTimeOfTheServerInTheNameAndTheHeadOfTheReport() throws IOException {
        everything();

        CeReportRun.Result result = run(ZoneId.of("America/Los_Angeles")).run(true).join();

        assertThat(reports()).containsExactly("crazyenchantments-20261222-073000-preview.txt");
        assertThat(result.file()).isEqualTo("imports/crazyenchantments-20261222-073000-preview.txt");
        assertThat(report(result)).contains("\nTime: 2026-12-22 07:30:00 -08:00\n").doesNotContain("UTC");
    }

    @Test
    void theNameAndTheTimeLineOfAReportGiveTheSameSecondWhenTheClockTicksBetweenThem() throws IOException {
        everything();
        Deque<Instant> ticks = new ArrayDeque<>(List.of(Instant.parse("2026-12-23T05:26:32.999Z"),
            Instant.parse("2026-12-23T05:26:33.001Z")));
        InstantSource clock = () -> ticks.size() > 1 ? ticks.poll() : ticks.peek();

        CeReportRun.Result result = run(clock, ZoneId.of("America/Los_Angeles")).run(true).join();

        assertThat(reports()).containsExactly("crazyenchantments-20261222-212632-preview.txt");
        assertThat(report(result)).contains("\nTime: 2026-12-22 21:26:32 -08:00\n");
    }

    @Test
    void anOwnerWhoPreviewsTwiceKeepsBothReports() throws IOException {
        everything();

        CeReportRun.Result first = run.run(true).join();
        CeReportRun.Result sameSecond = run.run(true).join();
        now = now.plusSeconds(60);
        CeReportRun.Result later = run.run(true).join();

        assertThat(reports()).containsExactly("crazyenchantments-20261222-153000-2-preview.txt",
            "crazyenchantments-20261222-153000-preview.txt", "crazyenchantments-20261222-153100-preview.txt");
        assertThat(sameSecond.file()).isEqualTo("imports/crazyenchantments-20261222-153000-2-preview.txt");
        assertThat(report(sameSecond)).isEqualTo(report(first));
        assertThat(body(report(later))).isEqualTo(body(report(first)));
        assertThat(later.report()).isEqualTo(first.report());
    }

    @Test
    void anOwnerWhoAppliesGetsTheReportOfWhatChangedBesideTheCopies() throws IOException {
        everything();
        TreeMap<String, String> before = others();

        CeReportRun.Result result = run.run(false).join();

        assertThat(reports()).containsExactly("crazyenchantments-20261222-153000-apply.txt");
        assertThat(others().keySet()).filteredOn(name -> name.startsWith("Glintwork/backups/import/")).hasSize(4);
        assertThat(others().get("Glintwork/categories.yml")).isNotEqualTo(before.get("Glintwork/categories.yml"));
        String text = report(result);
        assertThat(text).contains("\nRun: apply\n").contains(" read, 7 changed, ")
            .endsWith("\n== Next ==\nRun /glintwork reload to put the changed files in effect.\n");
        assertThat(result.report().imported()).hasSize(7)
            .allSatisfy(line -> assertThat(text).contains("\n  + " + line + "\n"));
        assertThat(result.report().skipped()).isNotEmpty()
            .allSatisfy(line -> assertThat(text).contains("\n  - " + line + "\n"));
        assertThat(result.report().warnings()).isNotEmpty()
            .allSatisfy(line -> assertThat(text).containsAnyOf("\n  ! " + line + "\n", "\n  - " + line + "\n"));
        assertThat(text).contains("Set by hand:\n  - " + CeConfigFixture.UNSOLD + "\n");
        assertThat(others().keySet()).filteredOn(name -> name.startsWith("CrazyEnchantments/"))
            .allSatisfy(name -> assertThat(others().get(name)).isEqualTo(before.get(name)));
    }

    @Test
    void theReportOfThePreviewEqualsTheReportOfTheApplyBelowItsHead() throws IOException {
        everything();

        CeReportRun.Result preview = run.run(true).join();
        CeReportRun.Result apply = run.run(false).join();

        assertThat(apply.report()).isEqualTo(preview.report());
        assertThat(body(report(apply))).isEqualTo(body(report(preview)));
        assertThat(report(preview)).endsWith("\n== Next ==\nRun /glintwork import crazyenchantments apply to make these"
            + " changes. Each changed file is copied to backups/import first.\n");
    }

    @Test
    void anOwnerWhoAppliesASecondTimeReadsThatNothingChanged() throws IOException {
        everything();
        CeReportRun.Result first = run.run(false).join();
        TreeMap<String, String> after = others();
        now = now.plusSeconds(5);

        CeReportRun.Result second = run.run(false).join();

        assertThat(second.report().imported()).isEmpty();
        assertThat(second.report().importedCount()).isZero();
        assertThat(others()).isEqualTo(after);
        String text = report(second);
        assertThat(text).contains(" read, 0 changed, ").contains("\nNo file of Glintwork was changed.\n\n== config.yml")
            .endsWith("\n== Next ==\nNothing to do.\n");
        assertThat(text.lines()).noneMatch(line -> line.startsWith("  + "));
        assertThat(report(first)).doesNotContain("No file of Glintwork was changed.");
        for (String heading : List.of("Set by hand:", "Fix, then import again:", "Not imported:")) {
            assertThat(under(text, heading)).isEqualTo(under(report(first), heading));
        }
        assertThat(under(text, "Set by hand:")).isNotEmpty();
        assertThat(under(text, "Not imported:")).isNotEmpty();
        assertThat(reports()).hasSize(2);
    }

    @Test
    void anOwnerWithKitsReadsWhichKitFilesAreWrittenAndThatTheCooldownsStayBehind() throws IOException {
        everything();
        Files.writeString(source.resolve("GKitz.yml"), "GKitz:\n  Knight:\n    Cooldown: 1d\n    Items:\n"
            + "      - 'Item:DIAMOND_SWORD, Viper:2'\n  Bandit:\n    Cooldown: 2d\n    Items:\n"
            + "      - 'Item:BREAD, Amount:8'\n");
        Files.writeString(source.resolve("Data.yml"), "3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f:\n  GKitz:\n"
            + "    Knight: 1798000000000\n");
        String knight = "Kit Knight is imported as kits/knight.yml: 1 item, 0 preview items, 0 commands, cooldown 1d.";
        String bandit = "Kit Bandit is imported as kits/bandit.yml: 1 item, 0 preview items, 0 commands, cooldown"
            + " 2d.";
        String cooldowns = "Data.yml of CrazyEnchantments holds 1 kit cooldown of 1 player. They are not imported,"
            + " so no wait of CrazyEnchantments carries over to an imported kit.";

        CeReportRun.Result preview = run.run(true).join();

        assertThat(preview.report().imported()).contains(knight, bandit);
        assertThat(preview.report().skipped()).contains(cooldowns);
        assertThat(report(preview)).contains("== GKitz.yml ==\nImported:\n  + " + knight + "\n  + " + bandit
            + "\n\n== Data.yml ==\nNot imported:\n  - " + cooldowns + "\n\n== Messages.yml ==\n");
        assertThat(data.resolve("kits")).doesNotExist();

        CeReportRun.Result apply = run.run(false).join();

        assertThat(apply.report().imported()).contains(knight, bandit);
        assertThat(Files.readString(data.resolve("kits/knight.yml"))).contains("    bypass-policy: true\n");
        assertThat(report(apply)).contains("Run /glintwork reload to put the changed files in effect.");
        CeReportRun.Result again = run.run(false).join();
        assertThat(again.report().imported()).isEmpty();
        assertThat(report(again)).contains("== GKitz.yml ==\nNothing to import: it holds no kit that differs from the"
            + " kits folder.\n");
        Files.writeString(source.resolve("Data.yml"), "Players: {}\n");
        assertThat(report(run.run(true).join())).contains("== Data.yml ==\nIt holds no kit cooldowns.\n");
    }

    @Test
    void anOwnerWithNoPlayerOnlineReadsThatNoItemWasCounted() throws IOException {
        everything();
        sample = () -> CompletableFuture.completedFuture(new CeItemSample(0, 0, 0, 0, 0));

        CeReportRun.Result result = run.run(true).join();

        assertThat(result.items()).startsWith("No player is online, so no item was counted.");
        assertThat(report(result)).contains("== Items ==\nNo player was online, so no item was counted.\n");
        sample = () -> CompletableFuture.completedFuture(new CeItemSample(12, 12, 5, 31, 7));
        CeReportRun.Result counted = run.run(true).join();
        assertThat(counted.items()).contains("31 enchanted, 7 stacks of books, dust and other tokens, on 5 of 12");
        assertThat(report(counted)).contains("== Items ==\nPlayers online: 12\n").contains("Enchanted items: 31\n");
    }

    @Test
    void aReportFileThatCannotBeWrittenStillGivesTheReportAndTheImportIsDone() throws IOException {
        everything();
        Files.writeString(data.resolve("imports"), "");
        String before = Files.readString(data.resolve("enchantments/viper.yml"));

        CeReportRun.Result result = run.run(false).join();

        assertThat(result.file()).isNull();
        assertThat(result.problem()).isNotNull().isNotEqualTo("null");
        assertThat(result.report().imported()).hasSize(7);
        assertThat(result.items()).contains("a sample");
        assertThat(Files.readString(data.resolve("enchantments/viper.yml"))).isNotEqualTo(before)
            .contains("max-level: 7");
        assertThat(Files.readString(data.resolve("imports"))).isEmpty();
    }

    @Test
    void aCountThatFailsStillRunsTheImport() throws IOException {
        everything();
        sample = () -> {
            throw new IllegalStateException("no server");
        };

        CeReportRun.Result thrown = run.run(true).join();
        sample = () -> CompletableFuture.failedFuture(new IllegalStateException("late"));
        CeReportRun.Result failed = run.run(true).join();

        for (CeReportRun.Result result : List.of(thrown, failed)) {
            assertThat(result.items()).isEqualTo("The items of the players online could not be counted.");
            assertThat(result.report().imported()).hasSize(7);
            assertThat(report(result))
                .contains("== Items ==\nThe items of the players online could not be counted.\n\n== Next ==");
        }
    }

    @Test
    void aFailedImportFailsTheRun() throws IOException {
        everything();
        enabled = false;

        CompletableFuture<CeReportRun.Result> result = run.run(true);

        assertThat(result).isCompletedExceptionally();
        assertThat(result.handle((value, failure) -> failure).join())
            .hasRootCauseInstanceOf(RejectedExecutionException.class);
        assertThat(Files.exists(data.resolve("imports"))).isFalse();
    }

    @Test
    void anOwnerWhoseOnlyEditWaitsForAFixIsNotToldThatNothingIsLeftToDo() throws IOException {
        Files.createDirectories(source);
        Files.writeString(source.resolve("Enchantments.yml"), ENCHANTMENTS);
        Files.writeString(data.resolve("enchantments/viper.yml"), "id: viper\nmax-level: [\n");

        CeReportRun.Result waiting = run.run(false).join();

        assertThat(waiting.report().importedCount()).isZero();
        assertThat(waiting.open()).isTrue();
        assertThat(report(waiting)).contains("Fix, then import again:\n")
            .endsWith("\n== Next ==\nFix what the lines above name, then run the import again.\n");

        Files.writeString(source.resolve("Enchantments.yml"), "Enchantments: [\n");
        now = now.plusSeconds(5);
        CeReportRun.Result unread = run.run(true).join();

        assertThat(unread.report().importedCount()).isZero();
        assertThat(unread.open()).isTrue();
        String text = report(unread);
        assertThat(text).endsWith("\n== Next ==\nFix what the lines above name, then run the import again.\n");
        assertThat(text.lines()).noneMatch(line -> !line.isEmpty() && line.isBlank());
    }
}
