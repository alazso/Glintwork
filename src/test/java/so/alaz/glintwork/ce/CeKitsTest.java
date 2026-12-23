package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeKitsTest {

    private static YamlConfiguration yaml(String text) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static ImportReport kits(String text) throws InvalidConfigurationException {
        ImportReport.Builder report = ImportReport.builder();
        CeKits.kits(yaml(text), report);
        return report.build();
    }

    private static ImportReport cooldowns(String text) throws InvalidConfigurationException {
        ImportReport.Builder report = ImportReport.builder();
        CeKits.cooldowns(yaml(text), report);
        return report.build();
    }

    @Test
    void theKitsAreNamedInTheOrderOfTheFile() throws InvalidConfigurationException {
        String text = "GKitz:\n  Villain:\n    Cooldown: 1d\n  Hero:\n    Cooldown: 1d\n  PeaceKeeper:\n"
            + "    Cooldown: 1d\n";

        ImportReport report = kits(text);

        assertThat(CeKits.names(yaml(text))).containsExactly("Villain", "Hero", "PeaceKeeper");
        assertThat(report.skipped()).containsExactly("GKitz.yml of CrazyEnchantments holds 3 kits: Villain, Hero,"
            + " PeaceKeeper. Kits are not imported in this version: Glintwork has no kits.");
        assertThat(report.read()).isEqualTo(3);
        assertThat(report.warnings()).isEmpty();
        assertThat(report.imported()).isEmpty();
    }

    @Test
    void aFileWithoutAKitSectionOrWithAnEmptyOneHoldsNoKits() throws InvalidConfigurationException {
        for (String text : new String[] {"Other: 1\n", "GKitz: {}\n", ""}) {
            ImportReport report = kits(text);

            assertThat(report.warnings()).containsExactly("GKitz.yml of CrazyEnchantments holds no kits.");
            assertThat(report.skipped()).isEmpty();
            assertThat(report.read()).isZero();
        }
    }

    @Test
    void oneKitIsWordedAsOne() throws InvalidConfigurationException {
        assertThat(kits("GKitz:\n  Hero:\n    Cooldown: 1d\n").skipped()).containsExactly("GKitz.yml of"
            + " CrazyEnchantments holds 1 kit: Hero. Kits are not imported in this version: Glintwork has no kits.");
    }

    @Test
    void aKitThatIsNoSectionStillCounts() throws InvalidConfigurationException {
        ImportReport report = kits("GKitz:\n  Hero: 5\n  Villain:\n    Cooldown: 1d\n");

        assertThat(report.read()).isEqualTo(2);
        assertThat(report.skipped()).singleElement().asString().contains("holds 2 kits: Hero, Villain.");
    }

    @Test
    void cooldownsUnderAPlayerIdAndUnderPlayersAreBothCounted() throws InvalidConfigurationException {
        ImportReport report = cooldowns("""
            3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f:
              GKitz:
                Hero: 1798000000000
                Villain: 1798000000001
            Players:
              7d1e3b6f-2e3c-4d4e-9f5a-6b7c8d9e0f1a:
                GKitz:
                  Hero: 1798000000002
            """);

        assertThat(report.skipped()).containsExactly("Data.yml of CrazyEnchantments holds 3 kit cooldowns of 2 players."
            + " They are not imported, since kits are not.");
        assertThat(report.read()).isEqualTo(3);
        assertThat(report.warnings()).isEmpty();
        assertThat(cooldowns("a:\n  GKitz:\n    Hero: 5\n").skipped()).containsExactly("Data.yml of"
            + " CrazyEnchantments holds 1 kit cooldown of 1 player. They are not imported, since kits are not.");
    }

    @Test
    void aDataFileOfOnlyAnEmptyPlayersSectionHoldsNoCooldowns() throws InvalidConfigurationException {
        ImportReport report = cooldowns("Players: {}\n");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(report.read()).isZero();
        assertThat(report.skippedCount()).isZero();
    }

    @Test
    void aPlayerWithoutAKitSectionIsNotCounted() throws InvalidConfigurationException {
        ImportReport report = cooldowns("""
            first:
              Name: Ren
            second:
              GKitz: {}
            third: 5
            Players:
              fourth:
                GKitz: 5
              fifth:
                GKitz:
                  Hero: 5
            """);

        assertThat(report.skipped()).singleElement().asString().contains("holds 1 kit cooldown of 1 player.");
        assertThat(report.read()).isEqualTo(1);
    }

    @Test
    void theShippedKitFilesHoldThreeKitsAndNoCooldowns() throws Exception {
        String source = System.getenv(CeSettingsDefaultsTest.SOURCE);
        assumeTrue(source != null && !source.isBlank(), CeSettingsDefaultsTest.SOURCE + " names no folder");
        assumeTrue(Files.isRegularFile(Path.of(source, CeKits.KITS)) && Files.isRegularFile(Path.of(source,
            CeKits.DATA)), "the folder holds no kit files");

        YamlConfiguration shipped = yaml(Files.readString(Path.of(source, CeKits.KITS)));
        assertThat(CeKits.names(shipped)).containsExactly("Hero", "PeaceKeeper", "Villain");
        assertThat(CeKits.digest(shipped)).isEqualTo(CeKits.SHIPPED);
        ImportReport report = kits(Files.readString(Path.of(source, CeKits.KITS)));
        assertThat(report.skipped()).isEmpty();
        assertThat(report.skippedCount()).isZero();
        assertThat(report.warnings()).containsExactly("GKitz.yml of CrazyEnchantments holds the 3 kits it ships with:"
            + " Hero, PeaceKeeper, Villain. Kits are not imported in this version: Glintwork has no kits.");
        assertThat(cooldowns(Files.readString(Path.of(source, CeKits.DATA))).skipped()).isEmpty();
    }

    @Test
    void theKitsOfTheDefaultFileGiveANoteAndNoSkippedLine() throws InvalidConfigurationException {
        String text = "Settings:\n  GUI-Size: 27\nGKitz:\n  Hero:\n    Cooldown: 1d\n    Items:\n      - 'Item:BOW'\n";
        String shipped = CeKits.digest(yaml(text));
        ImportReport.Builder report = ImportReport.builder();

        CeKits.kits(yaml("# a comment\nGKitz:\n  Hero:\n    Items: ['Item:BOW']\n    Cooldown: 1d\n"), shipped, report);

        assertThat(report.build().skipped()).isEmpty();
        assertThat(report.build().skippedCount()).isZero();
        assertThat(report.build().read()).isEqualTo(1);
        assertThat(report.build().warnings()).containsExactly("GKitz.yml of CrazyEnchantments holds the 1 kit it ships"
            + " with: Hero. Kits are not imported in this version: Glintwork has no kits.");
    }

    @Test
    void anEditedKitOfTheDefaultFileGivesTheSkippedLine() throws InvalidConfigurationException {
        String shipped = CeKits.digest(yaml("GKitz:\n  Hero:\n    Cooldown: 1d\n    Items:\n      - 'Item:BOW'\n"));

        for (String edited : new String[] {"GKitz:\n  Hero:\n    Cooldown: 2d\n    Items:\n      - 'Item:BOW'\n",
            "GKitz:\n  Hero:\n    Cooldown: 1d\n    Items:\n      - 'Item:BOW'\n      - 'Item:ARROW'\n",
            "GKitz:\n  Hero:\n    Cooldown: 1d\n    Items:\n      - 'Item:BOW'\n  Mine:\n    Cooldown: 1d\n"}) {
            ImportReport.Builder report = ImportReport.builder();

            CeKits.kits(yaml(edited), shipped, report);

            assertThat(report.build().warnings()).isEmpty();
            assertThat(report.build().skipped()).singleElement().asString().startsWith("GKitz.yml of CrazyEnchantments"
                + " holds ").endsWith("Kits are not imported in this version: Glintwork has no kits.");
        }
    }
}
