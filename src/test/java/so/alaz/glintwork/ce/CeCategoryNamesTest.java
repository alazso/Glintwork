package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeCategoryNamesTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/lang/en.yml");
    private static final String SOURCE = "config.yml of CrazyEnchantments: ";

    private final YamlConfiguration source = new YamlConfiguration();
    private final MemoryFile lang = CeConfigFixture.lang();

    /** Adds the category {@code name} with the {@code Name} {@code shown}, or without one for {@code null}. */
    private void category(String name, Object shown) {
        source.set("Categories." + name + ".Cost", 5);
        source.set("Categories." + name + ".Name", shown);
    }

    private ImportReport run(boolean latin1, boolean dryRun) {
        Map<String, ConfigurationSection> categories = new LinkedHashMap<>();
        ConfigurationSection listed = source.getConfigurationSection("Categories");
        if (listed != null) {
            listed.getKeys(false).forEach(name -> categories.put(name, listed.getConfigurationSection(name)));
        }
        ImportReport.Builder report = ImportReport.builder();
        try {
            CeCategoryNames.run(categories, latin1, lang, dryRun, report);
        } catch (IOException failure) {
            throw new AssertionError(failure);
        }
        return report.build();
    }

    private ImportReport run() {
        return run(false, false);
    }

    private static String failed(String id, String text, String reason) {
        return "lang/en.yml: category." + id + ".name could not be set to " + text + ": " + reason + ". Set it by"
            + " hand.";
    }

    @Test
    void theNameIsWrittenWithoutItsColourCodes() {
        category("Ultimate", "&5&lUltimate  Tier");
        category("Heroic", "<b>Heroic</b>");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("lang/en.yml: category.ultimate.name none to Ultimate Tier",
            "lang/en.yml: category.heroic.name none to \\<b>Heroic\\</b>");
        assertThat(report.skipped()).isEmpty();
        assertThat(lang.text).isEqualTo(SHIPPED + "category.ultimate.name: \"Ultimate Tier\"\n"
            + "category.heroic.name: \"\\\\<b>Heroic\\\\</b>\"\n");
        assertThat(CeConfigFixture.parse(lang.text).getString("category.ultimate.name")).isEqualTo("Ultimate Tier");
        assertThat(CeConfigFixture.parse(lang.text).getString("category.common.name")).isEqualTo("Common");
        assertThat(lang.writes).isEqualTo(1);
    }

    @Test
    void aCategoryWithoutANameIsNamedByItsKey() {
        category("Ultimate", null);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("lang/en.yml: category.ultimate.name none to Ultimate");
        assertThat(report.skipped()).isEmpty();
    }

    @Test
    void aNameThatCannotBeWrittenAsItIsGivesTheKeyAndALine() {
        category("Prefixed", "{PREFIX} Top");
        category("Bell", "Top\u0007");
        category("Empty", "&5&l");
        category("Listed", List.of("Top"));

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("lang/en.yml: category.prefixed.name none to Prefixed",
            "lang/en.yml: category.bell.name none to Bell", "lang/en.yml: category.empty.name none to Empty",
            "lang/en.yml: category.listed.name none to Listed");
        assertThat(report.skipped()).hasSize(4).first().isEqualTo(SOURCE + "Categories.Prefixed.Name is not imported"
            + " as written. The category is named Prefixed, its key. Set category.prefixed.name in lang/en.yml by"
            + " hand.");
    }

    @Test
    void aLetterOutsideEnglishIsOnlyWrittenFromAUtf8File() {
        category("Epic", "\u00c9pique");

        ImportReport latin1 = run(true, true);

        assertThat(latin1.imported()).containsExactly("lang/en.yml: category.epic.name none to Epic");
        assertThat(latin1.skipped()).containsExactly(SOURCE + "Categories.Epic.Name is not imported as written. The"
            + " category is named Epic, its key. Set category.epic.name in lang/en.yml by hand.");
        assertThat(run(false, true).imported()).containsExactly("lang/en.yml: category.epic.name none to \u00c9pique");
    }

    @Test
    void aNameTheFileHoldsIsKeptWhileItShowsTheNameOfTheCategory() {
        lang.text = SHIPPED + "category.ultimate.name: \"<bold>Ultimate\"\ncategory.heroic.name: Hero\n";
        String before = lang.text;
        category("Ultimate", "&5Ultimate");
        category("Heroic", null);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(lang.text).isEqualTo(before);
        assertThat(lang.writes).isZero();
    }

    @Test
    void aChangedNameReplacesTheNameTheFileHoldsBehindItsStyle() {
        lang.text = SHIPPED + "category.ultimate.name: \"<bold>Ultimate\"\ncategory.heroic.name: \"Heroic\"\n";
        category("Ultimate", "&5Godly");
        category("Heroic", "&6Hero");

        ImportReport preview = run(false, true);
        ImportReport report = run();

        assertThat(preview).isEqualTo(report);
        assertThat(report.imported()).containsExactly("lang/en.yml: category.ultimate.name <bold>Ultimate to"
            + " <bold>Godly", "lang/en.yml: category.heroic.name Heroic to Hero");
        assertThat(report.skipped()).isEmpty();
        assertThat(lang.text).isEqualTo(SHIPPED + "category.ultimate.name: \"<bold>Godly\"\n"
            + "category.heroic.name: \"Hero\"\n");
        assertThat(lang.writes).isEqualTo(1);
        assertThat(run().imported()).isEmpty();
        assertThat(lang.writes).isEqualTo(1);
    }

    @Test
    void aNameThatCannotBeWrittenGetsALineAndLeavesTheNameTheFileHolds() {
        lang.text = SHIPPED + "category.heroic.name: Hero\n";
        String before = lang.text;
        category("Heroic", "{prefix}");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "Categories.Heroic.Name is not imported as written. Set"
            + " category.heroic.name in lang/en.yml by hand.");
        assertThat(lang.text).isEqualTo(before);
        assertThat(lang.writes).isZero();
    }

    @Test
    void aKeyTheFileHoldsInAnotherFormIsSetOnItsLineOrSkipped() {
        category("Ultimate", "Ultimate");
        lang.text = "category.ultimate.name: 5 # shown\nother: 1\n";

        ImportReport dotted = run();

        assertThat(dotted.imported()).containsExactly("lang/en.yml: category.ultimate.name none to Ultimate");
        assertThat(dotted.skipped()).isEmpty();
        assertThat(lang.text).isEqualTo("category.ultimate.name: \"Ultimate\" # shown\nother: 1\n");

        lang.text = "category:\n  ultimate:\n    name: [a]\n";
        ImportReport listed = run();

        assertThat(listed.imported()).isEmpty();
        assertThat(listed.skipped()).containsExactly(failed("ultimate", "Ultimate", "the file writes it in a form the"
            + " import does not change"));
        assertThat(lang.text).isEqualTo("category:\n  ultimate:\n    name: [a]\n");
    }

    @Test
    void aLanguageFileThatCannotBeReadGetsALineForEachName() {
        category("Ultimate", "&5Ultimate");
        category("Heroic", null);

        lang.text = null;
        assertThat(run().skipped()).containsExactly(failed("ultimate", "Ultimate", "the file does not exist"),
            failed("heroic", "Heroic", "the file does not exist"));
        lang.text = "category: [";
        assertThat(run().skipped()).hasSize(2).first().isEqualTo(failed("ultimate", "Ultimate", "the file has errors"
            + " or is not UTF-8"));
        lang.failure = new MalformedInputException(1);
        assertThat(run().skipped()).hasSize(2).first().isEqualTo(failed("ultimate", "Ultimate", "the file has errors"
            + " or is not UTF-8"));
        lang.failure = new CeTextImport.TwoFiles("en");
        ImportReport two = run();

        assertThat(two.skipped()).hasSize(2).first().isEqualTo(failed("ultimate", "Ultimate", "lang has two files for"
            + " the language en"));
        assertThat(two.imported()).isEmpty();
        assertThat(lang.writes).isZero();
    }

    @Test
    void aLanguageFileThatChangedWhileTheImportRanGetsALine() {
        category("Ultimate", "&5Ultimate");
        lang.stale = true;

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(failed("ultimate", "Ultimate", "the file changed while the import"
            + " ran"));
        assertThat(lang.text).isEqualTo(SHIPPED);
    }

    @Test
    void aDryRunReportsTheSameAndWritesNothing() {
        category("Ultimate", "&5Ultimate");

        ImportReport preview = run(false, true);

        assertThat(lang.writes).isZero();
        assertThat(lang.text).isEqualTo(SHIPPED);
        assertThat(run(false, false)).isEqualTo(preview);
        assertThat(lang.writes).isEqualTo(1);
        assertThat(run(false, false).imported()).isEmpty();
    }

    @Test
    void withoutACategoryTheFileIsNotRead() {
        assertThat(run().imported()).isEmpty();
        assertThat(lang.reads).isZero();
    }
}
