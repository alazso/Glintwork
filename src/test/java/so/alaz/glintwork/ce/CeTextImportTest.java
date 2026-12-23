package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.taffy.platform.ImportReport;

class CeTextImportTest {

    private static final String BODY = "Bites the one you hit.";
    private static final List<String> TRAILER = List.of("", "&6Found in:", "&7 - &a&l&nCommon");
    private static final String KEEP = "Glintwork recognises the lore of items CrazyEnchantments enchanted by the"
        + " names of plugins/CrazyEnchantments/Enchantments.yml, which it remembers at each start. Keep the file until"
        + " Glintwork has started with it once.";

    private final CeAliases aliases = CeAliases.load();
    private final CeDefaults defaults = defaults(CeDefaults.load());
    private final CeTextImport importer = new CeTextImport(aliases, defaults);
    private final MemoryFile lang = new MemoryFile("lang/en.yml", shipped());

    /** {@code loaded} with the description of Viper and of Wither set to {@link #BODY}. */
    static CeDefaults defaults(CeDefaults loaded) {
        CeDefaults changed = loaded;
        for (String key : List.of("Viper", "Wither")) {
            CeDefaults.Entry entry = loaded.of(key).orElseThrow();
            changed = changed.with(key, new CeDefaults.Entry(entry.maxPower(), entry.type(), entry.categories(),
                entry.base(), entry.increase(), entry.conflicts(), CeText.hash(BODY)));
        }
        return changed;
    }

    /** The text of the {@code lang/en.yml} of the plugin jar. */
    static String shipped() {
        try (InputStream stream = CeTextImportTest.class.getResourceAsStream("/lang/en.yml")) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** Every key of the alias table with the name and the info name the default file gives it. */
    static YamlConfiguration standard(CeAliases aliases) {
        YamlConfiguration yaml = new YamlConfiguration();
        aliases.all().keySet().forEach(lower -> {
            String key = aliases.key(aliases.id(lower).orElseThrow()).orElseThrow();
            yaml.set("Enchantments." + key + ".Name", "&7" + key.replace("-", ""));
            yaml.set("Enchantments." + key + ".Info.Name", "&e&l" + key.replace("-", " ") + " &7(&bI-&bV&7)");
        });
        yaml.set("Enchantments.Viper.Info.Description", description("&7Bites the one", "&7you hit."));
        return yaml;
    }

    private static List<String> description(String... body) {
        return java.util.stream.Stream.concat(List.of(body).stream(), TRAILER.stream()).toList();
    }

    private YamlConfiguration standard() {
        return standard(aliases);
    }

    private ImportReport run(YamlConfiguration yaml, boolean dryRun) throws IOException {
        return run(importer, yaml, false, false, dryRun);
    }

    private ImportReport run(CeTextImport with, YamlConfiguration yaml, boolean latin1, boolean others,
                             boolean dryRun) throws IOException {
        ImportReport.Builder report = ImportReport.builder();
        with.run(yaml.getConfigurationSection("Enchantments"), latin1, lang, others, dryRun, report);
        return report.build();
    }

    private String held(String key) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(String.valueOf(lang.text));
        return yaml.getString(key);
    }

    @Test
    void theDefaultTextsImportNothingAndTheLanguageFileIsNotRead() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Unknown.Name", "&cNew");
        yaml.set("Enchantments.Glowing", "broken");

        ImportReport report = run(yaml, false);

        assertThat(report).isEqualTo(ImportReport.builder().build());
        assertThat(lang.reads).isZero();
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        assertThat(run(yaml, true).imported()).containsExactly("viper: name Viper to Venom");
    }

    @Test
    void anEditedNameIsWrittenOnceAsPlainText() throws Exception {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7Venom");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("viper: name Viper to Venom");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsExactly(KEEP);
        assertThat(lang.text).isEqualTo(shipped().replace("  viper:\n    name: \"Viper\"",
            "  viper:\n    name: \"Venom\""));
        assertThat(lang.writes).isOne();

        assertThat(run(yaml, false)).isEqualTo(ImportReport.builder().build());
        assertThat(lang.writes).isOne();
    }

    @Test
    void aNameThatOnlyChangedItsColourWritesNothing() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&cViper");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsExactly(
            "The colours of these names are not imported. Glintwork colours a name by its category: viper.");
        assertThat(lang.text).isEqualTo(shipped());
    }

    @Test
    void aNameThatOnlyChangedItsColourLeavesAnotherNameOfTheLanguageFileAlone() throws Exception {
        lang.text = shipped().replace("  viper:\n    name: \"Viper\"", "  viper:\n    name: \"Snake\"");
        String before = lang.text;
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&cViper");
        yaml.set("Enchantments.Sticky-Shot.Name", "&c&lStickyShot");
        yaml.set("Enchantments.Wither.Name", "Wither");

        ImportReport report = run(yaml, false);

        assertThat(held("enchant.sticky_shot.name")).isNotEqualTo("StickyShot");
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).singleElement().asString()
            .startsWith("The colours of these names are not imported.").contains("viper", "sticky_shot")
            .doesNotContain("wither");
        assertThat(lang.text).isEqualTo(before);
        assertThat(lang.reads).isZero();
    }

    @Test
    void anInfoNameIsReportedOnlyWhenItIsAnotherNameThanTheOneInUse() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.BurnShield.Info.Name", "&e&lFire Ward &7(&bI&7)");
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        yaml.set("Enchantments.Viper.Info.Name", "&e&lVenom &7(&bI-&bIII&7)");
        yaml.set("Enchantments.Wither.Info.Name", "&7");

        ImportReport report = run(yaml, true);

        assertThat(report.skipped()).containsExactly("BurnShield: Info.Name Fire Ward is not imported. Glintwork shows"
            + " one name, the one of Name. To use this one, set enchant.burnshield.name in lang/en.yml by hand.");
        assertThat(report.imported()).containsExactly("viper: name Viper to Venom");
    }

    @Test
    void anEditOfTheTrailerOrTheColoursOfADescriptionIsNoEdit() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Info.Description", List.of("&cBites the  one you", "&ahit.", "",
            "&6Found in:", "&7 - Mythical", "&7Ask an admin."));
        yaml.set("Enchantments.Wither.Info.Description", "&7Bites the one\n&7you hit.\n\n&6Found in:");
        yaml.set("Enchantments.Blindness.Info.Description", 5);

        assertThat(run(yaml, false)).isEqualTo(ImportReport.builder().build());
        assertThat(lang.reads).isZero();
        yaml.set("Enchantments.Viper.Info.Description", List.of("&cStings the one you", "&ahit.", "",
            "&6Found in:", "&7 - Mythical"));
        assertThat(run(yaml, true).imported()).containsExactly("viper: description to Stings the one you hit.");
    }

    @Test
    void anEditedDescriptionIsWrittenOnOneLineWithoutItsTrailer() throws Exception {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Info.Description", description("&7Poisons <bold>the one", "&cyou hit: 5s."));

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("viper: description to Poisons \\<bold>the one you hit: 5s.");
        assertThat(report.warnings()).containsExactly("The colours of these descriptions are not imported: Viper.");
        assertThat(held("enchant.viper.description")).isEqualTo("Poisons \\<bold>the one you hit: 5s.");
        assertThat(lang.text).contains(
            "    description: \"Poisons \\\\<bold>the one you hit: 5s.\"\n");
        assertThat(run(yaml, false).imported()).isEmpty();
    }

    @Test
    void aLongDescriptionAndLinesBelowTheTrailerAreWarnings() throws IOException {
        YamlConfiguration yaml = standard();
        String text = "word ".repeat(30).strip();
        yaml.set("Enchantments.Viper.Info.Description", List.of("&7" + text, "", "&6Found in:", "&7Ask an admin."));

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("viper: description to " + text);
        assertThat(report.warnings()).containsExactly(
            "Viper: lines below \"Found in\" of Info.Description are not imported.",
            "Viper: the description has 149 characters. A book shows it on one line, so more than 105 can run off the"
                + " tooltip.");
        assertThat(run(yaml, false).warnings()).isEmpty();
    }

    @Test
    void aDescriptionWithoutABodyOrWithoutADefaultOnRecordIsSkipped() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Info.Description", TRAILER);
        yaml.set("Enchantments.Extra.Info.Description", List.of("&7New text."));
        CeTextImport custom = new CeTextImport(CeAliases.of(Map.of("Viper", "viper", "Extra", "wither")), defaults);

        ImportReport report = run(custom, yaml, false, false, false);

        assertThat(report.skipped()).containsExactly(
            "Viper: Info.Description has no text above its \"Found in\" lines.",
            "Extra: no default text of CrazyEnchantments is on record for this key, so its description is not"
                + " imported.");
        assertThat(lang.reads).isZero();
    }

    @Test
    void aFileReadAsLatin1KeepsItsEnglishTextsOnly() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7V\u00edbora");
        yaml.set("Enchantments.Wither.Name", "&7Wither2");
        yaml.set("Enchantments.Viper.Info.Description", description("&7Mord\u00e9."));

        ImportReport report = run(importer, yaml, true, false, false);

        assertThat(report.imported()).containsExactly("wither: name Wither to Wither2");
        assertThat(report.skipped()).containsExactly(
            "Viper: the name holds letters outside English and Enchantments.yml is not UTF-8. Save it as UTF-8, then"
                + " import again.",
            "Viper: the description holds letters outside English and Enchantments.yml is not UTF-8. Save it as"
                + " UTF-8, then import again.");
        assertThat(run(importer, yaml, false, false, true).imported()).containsExactly(
            "viper: name Viper to V\u00edbora", "viper: description to Mord\u00e9.");
    }

    @Test
    void aTextTheLanguageFileCannotHoldAsItIsIsRefused() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7{Prefix}x");
        yaml.set("Enchantments.Wither.Name", "&7Wi\u0007ther");
        yaml.set("Enchantments.Blindness.Name", "&7&l");
        yaml.set("Enchantments.Nutrition.Name", List.of("&7Food"));
        yaml.set("Enchantments.Viper.Info.Description", description("&7Says {PREFIX} first."));

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactlyInAnyOrder(
            "Viper: the name holds {prefix}, which Glintwork would replace with its prefix. Set enchant.viper.name in"
                + " lang/en.yml by hand.",
            "Viper: the description holds {prefix}, which Glintwork would replace with its prefix. Set"
                + " enchant.viper.description in lang/en.yml by hand.",
            "Wither: the name could not be written as plain text. Set enchant.wither.name in lang/en.yml by hand.",
            "Blindness: the name &7&l has no text once its colour codes are removed.",
            "Nutrition: Name is not one line of text.");
        assertThat(lang.reads).isZero();
    }

    @Test
    void aTagInANameIsWrittenSoThatItShowsAsText() throws Exception {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7<red>Boss");

        assertThat(run(yaml, false).imported()).containsExactly("viper: name Viper to \\<red>Boss");
        assertThat(held("enchant.viper.name")).isEqualTo("\\<red>Boss");
    }

    @Test
    void aLanguageFileThatIsAbsentBrokenOrDoubledIsOneLine() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        yaml.set("Enchantments.Wither.Name", "&cRot");
        yaml.set("Enchantments.Wither.Info.Description", description("&cRots."));
        String none = ", so no name or description is imported.";

        lang.text = null;
        ImportReport absent = run(yaml, false);
        assertThat(absent.skipped()).containsExactly("lang/en.yml does not exist" + none
            + " Create it, or set locale.default to a language that has a file in lang, then import again.");
        assertThat(absent.imported()).isEmpty();
        assertThat(absent.warnings()).isEmpty();
        lang.text = "enchant: [";
        assertThat(run(yaml, false).skipped()).containsExactly(
            "lang/en.yml has errors or is not UTF-8" + none + " Fix it, then import again.");
        lang.failure = new MalformedInputException(1);
        assertThat(run(yaml, false).skipped()).containsExactly(
            "lang/en.yml has errors or is not UTF-8" + none + " Fix it, then import again.");
        lang.failure = new CeTextImport.TwoFiles("pt_br");
        ImportReport report = run(yaml, false);
        assertThat(report.skipped()).containsExactly(
            "lang has two files for the language pt_br" + none + " Remove one, then import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(lang.writes).isZero();
    }

    @Test
    void aLanguageFileThatChangedWhileTheImportRanIsOneLine() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        yaml.set("Enchantments.Wither.Name", "&cRot");
        lang.stale = true;

        ImportReport report = run(importer, yaml, false, true, false);

        assertThat(report.skipped()).containsExactly(
            "lang/en.yml changed while the import ran, so no name or description was written. Import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(lang.text).isEqualTo(shipped());
    }

    @Test
    void aPreviewListsTheLinesOfARealRunAndWritesNothing() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        yaml.set("Enchantments.Viper.Info.Description", description("&7Poisons."));
        yaml.set("Enchantments.Wither.Name", "&cRot");

        ImportReport preview = run(importer, yaml, false, true, true);

        assertThat(lang.text).isEqualTo(shipped());
        assertThat(lang.writes).isZero();
        assertThat(preview.imported()).containsExactly("viper: name Viper to Venom",
            "viper: description to Poisons.", "wither: name Wither to Rot");
        assertThat(preview.warnings()).containsExactly(
            "The colours of these names are not imported. Glintwork colours a name by its category: wither.",
            "Names and descriptions are written to lang/en.yml. The other files in lang keep their own texts for"
                + " these enchantments.", KEEP);
        assertThat(run(importer, yaml, false, true, false)).isEqualTo(preview);
        assertThat(lang.writes).isOne();
    }

    @Test
    void theFirstOfTwoKeysForOneEnchantmentGivesItsTexts() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        yaml.set("Enchantments.Viper.Info.Description", description("&7Poisons."));
        yaml.set("Enchantments.Wither.Name", "&7Rot");
        yaml.set("Enchantments.Wither.Info.Description", description("&7Rots."));
        CeTextImport custom = new CeTextImport(CeAliases.of(Map.of("Viper", "viper", "Wither", "viper")), defaults);

        ImportReport report = run(custom, yaml, false, false, false);

        assertThat(report.imported()).containsExactly("viper: name Viper to Venom", "viper: description to Poisons.");
        assertThat(report.skipped()).containsExactly(
            "Wither: the name is not imported. Viper already gives the text of viper.",
            "Wither: the description is not imported. Viper already gives the text of viper.");
        assertThat(held("enchant.viper.name")).isEqualTo("Venom");
    }

    @Test
    void aColouredTextTheFileHoldsAlreadyStillGetsTheColourWarning() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&cVenom");

        run(yaml, false);

        ImportReport again = run(yaml, false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.warnings()).containsExactly(
            "The colours of these names are not imported. Glintwork colours a name by its category: viper.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"enchant:\n  \"viper\":\n    name: \"Viper\"\n", "\"enchant.viper.name\": \"Viper\"\n",
        "enchant:\n  viper:\n    'name': Viper\n", "enchant:\n  viper:\n    name : Viper\n",
        "enchant: {viper: {name: Viper}}\n", "\"enchant\":\n  viper:\n    name: Viper\n"})
    void aKeyTheFileWritesInAnotherFormIsNotWrittenASecondTime(String text) throws IOException {
        lang.text = text;
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&cVenomous");

        ImportReport report = run(yaml, false);

        assertThat(report.skipped()).containsExactly("Viper: enchant.viper.name could not be set in lang/en.yml,"
            + " which writes it in a form the import does not change. Set it by hand.");
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(lang.text).isEqualTo(text);
        assertThat(lang.writes).isZero();
    }

    @Test
    void aTextTheFileWritesInAnotherFormIsLeftForTheOwner() throws Exception {
        lang.text = "enchant:\n  viper:\n    name: >-\n      Viper\n  wither:\n    description: [a, b]\n";
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Name", "&7Venom");
        yaml.set("Enchantments.Wither.Name", "&7Rot");
        yaml.set("Enchantments.Wither.Info.Description", description("&7Rots."));
        String form = " could not be set in lang/en.yml, which writes it in a form the import does not change. Set it"
            + " by hand.";

        ImportReport report = run(yaml, false);

        assertThat(report.skipped()).containsExactly("Viper: enchant.viper.name" + form,
            "Wither: enchant.wither.description" + form);
        assertThat(report.imported()).containsExactly("wither: name none to Rot");
        assertThat(lang.text).isEqualTo("enchant:\n  viper:\n    name: >-\n      Viper\n  wither:\n"
            + "    description: [a, b]\nenchant.wither.name: \"Rot\"\n");
        assertThat(held("enchant.wither.name")).isEqualTo("Rot");
        assertThat(held("enchant.viper.name")).isEqualTo("Viper");
    }
}
