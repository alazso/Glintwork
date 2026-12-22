package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.taffy.platform.DiagnosticReport;

class MovementLinesTest {

    @Test
    void theLabelsAreTheIntervalThenRepairThenAuraThenFlightLinesInOrder() {
        assertThat(MovementLines.of(new IntervalStats(), () -> 0, new RepairStats(), new AuraStats(), new FlightStats(),
            () -> 0)).extracting(DiagnosticReport.Line::label).containsExactly("Interval tasks", "Interval tasks ended",
                "Interval checks", "Repairs", "Aura runs", "Aura targets", "Flight", "Flight ended");
    }

    @Test
    void eachCountShowsInTheLineOfItsSource() {
        IntervalStats intervals = new IntervalStats();
        intervals.checked();
        intervals.checked();
        intervals.skipped();
        RepairStats repairs = new RepairStats();
        repairs.repaired(3);
        repairs.skipped();
        AuraStats auras = new AuraStats();
        auras.run(2, 1, 0, 0, 0);
        auras.run(0, 0, 1, 0, 0);

        FlightStats flight = new FlightStats();
        flight.granted();
        flight.ended(FlightKeeper.Ended.WORN);

        Map<String, String> values = MovementLines.of(intervals, () -> 4, repairs, auras, flight, () -> 2).stream()
            .collect(Collectors.toMap(DiagnosticReport.Line::label, DiagnosticReport.Line::value));

        assertThat(values).hasSize(8).containsEntry("Interval tasks", "4 running, 0 started")
            .containsEntry("Interval checks", "2 run, 1 skipped dead or spectating")
            .containsEntry("Repairs", "1 items, 3 points, 1 skipped")
            .containsEntry("Aura runs", "2 runs, 1 reached nobody");
        assertThat(values.get("Interval tasks ended")).startsWith("0 nothing to run, 0 left or died");
        assertThat(values.get("Aura targets")).startsWith("2 reached, 1 already affected, 1 stopped by protection");
        assertThat(values.get("Flight")).isEqualTo("2 players now, 1 granted, 0 enemy warnings, 0 moves stopped at the"
            + " border, 0 landings cushioned");
        assertThat(values.get("Flight ended")).isEqualTo("0 enemy near, 0 outside the area, 1 item off, 0 quit, 0 taken"
            + " by a plugin, 0 reset by the server");
    }
}
