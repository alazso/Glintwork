package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeHeadImportTest {

    private static final String LINE = "HeadMap.yml of CrazyEnchantments is not imported. CrazyEnchantments 2.9.0 reads"
        + " every number under HeadOdds as 0, so Headless and Decapitation dropped no mob head. Set odds of the"
        + " entities in heads.yml by hand: 100 drops the head each time the enchantment hits.";

    private static ImportReport run(Consumer<YamlConfiguration> edit) {
        YamlConfiguration yaml = CeConfigFixture.source(CeKeys.HEADS);
        edit.accept(yaml);
        ImportReport.Builder report = ImportReport.builder();
        new CeHeadImport(CeConfigFixture.DEFAULTS).run(yaml, report);
        return report.build();
    }

    @Test
    void theDefaultFileSaysNothing() {
        ImportReport report = run(yaml -> { });

        assertThat(report.read()).isEqualTo(6);
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void aNumberWrittenAsAWholeNumberIsNotEdited() {
        ImportReport report = run(yaml -> {
            yaml.set("HeadOdds.ZOMBIE_HEAD", 1);
            yaml.set("HeadOdds.PIGLIN_HEAD", 0);
        });

        assertThat(report.skipped()).isEmpty();
    }

    @Test
    void aChangedNumberAnAddedAndARemovedHeadGiveTheOneLine() {
        assertThat(run(yaml -> yaml.set("HeadOdds.ZOMBIE_HEAD", 0.5)).skipped()).containsExactly(LINE);
        assertThat(run(yaml -> yaml.set("HeadOdds.PLAYER_HEAD", 1.0)).skipped()).containsExactly(LINE);
        assertThat(run(yaml -> yaml.set("HeadOdds.PIGLIN_HEAD", null)).skipped()).containsExactly(LINE);
        assertThat(run(yaml -> yaml.set("HeadOdds.CREEPER_HEAD", "often")).skipped()).containsExactly(LINE);
        ImportReport none = run(yaml -> yaml.set("HeadOdds", null));
        assertThat(none.skipped()).containsExactly(LINE);
        assertThat(none.imported()).isEmpty();
        assertThat(none.read()).isZero();
    }
}
