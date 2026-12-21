package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.taffy.platform.DiagnosticReport;

class CombatLinesTest {

    @Test
    void theCombatLinesAreTheDeathThenPlayerThenRageLinesInOrder() {
        assertThat(CombatLines.of(new DeathStats(), new PvpStats(), new RageStore(() -> 0L), () -> 0))
            .extracting(DiagnosticReport.Line::label).containsExactly("Heads added", "Deaths given extra XP",
                "Extra XP points", "Kills handled after the death", "Far kills lost", "Deaths revived after a change",
                "Disarm", "Hotbar shuffle", "Armor wear", "XP steal", "Holders with rage", "Hits that built rage",
                "Hits rage made stronger", "Hits rage left alone", "Hits that dealt no damage", "Rage ended by damage",
                "Rage ended after idle time", "Rage ended by death, world change or leaving", "Rage bars shown");
    }

    @Test
    void eachCountShowsInTheLineOfItsSource() {
        DeathStats deaths = new DeathStats();
        deaths.revived();
        PvpStats pvp = new PvpStats();
        pvp.moved();
        RageStore rages = new RageStore(() -> 0L);
        rages.raise(UUID.randomUUID(), 5, Duration.ofSeconds(5), Rage.ACTION_BAR, Rage.ATTACKED);

        Map<String, String> values = CombatLines.of(deaths, pvp, rages, () -> 2).stream()
            .collect(Collectors.toMap(DiagnosticReport.Line::label, DiagnosticReport.Line::value));

        assertThat(values).hasSize(19).containsEntry("Heads added", "0")
            .containsEntry("Deaths revived after a change", "1").containsEntry("Holders with rage", "1")
            .containsEntry("Hits that built rage", "1").containsEntry("Rage bars shown", "2");
        assertThat(values.get("Disarm")).startsWith("1 pieces moved, 0 left on");
        assertThat(values.get("XP steal")).startsWith("0 points moved");
    }
}
