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

    private static final String KEPT = "They are not imported, so no wait of CrazyEnchantments carries over to an"
        + " imported kit.";

    private static YamlConfiguration yaml(String text) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static ImportReport cooldowns(String text) throws InvalidConfigurationException {
        ImportReport.Builder report = ImportReport.builder();
        CeKits.cooldowns(yaml(text), report);
        return report.build();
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
            + " " + KEPT);
        assertThat(report.read()).isEqualTo(3);
        assertThat(report.warnings()).isEmpty();
        assertThat(cooldowns("a:\n  GKitz:\n    Hero: 5\n").skipped()).containsExactly("Data.yml of"
            + " CrazyEnchantments holds 1 kit cooldown of 1 player. " + KEPT);
    }

    @Test
    void theLineOfTheCooldownsSaysWhatHappensToThemAndStandsUnderNotImported() throws InvalidConfigurationException {
        String line = cooldowns("a:\n  GKitz:\n    Hero: 5\n").skipped().getFirst();

        assertThat(CeLineKind.of(true, line)).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(line).doesNotContain("since kits are not").doesNotContain("are imported");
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
    void theShippedDataFileHoldsNoCooldowns() throws Exception {
        String source = System.getenv(CeSettingsDefaultsTest.SOURCE);
        assumeTrue(source != null && !source.isBlank(), CeSettingsDefaultsTest.SOURCE + " names no folder");
        assumeTrue(Files.isRegularFile(Path.of(source, CeKits.DATA)), "the folder holds no Data.yml");

        assertThat(cooldowns(Files.readString(Path.of(source, CeKits.DATA))).skipped()).isEmpty();
    }
}
