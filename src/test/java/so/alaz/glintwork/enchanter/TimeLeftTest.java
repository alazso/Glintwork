package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TimeLeftTest {

    @ParameterizedTest
    @CsvSource({
        "PT0.001S, seconds, 0, 0, 0, 1",
        "PT59S, seconds, 0, 0, 0, 59",
        "PT59.001S, minutes, 0, 0, 1, 0",
        "PT60S, minutes, 0, 0, 1, 0",
        "PT61S, minutes, 0, 0, 2, 0",
        "PT59M, minutes, 0, 0, 59, 0",
        "PT59M1S, hours, 0, 1, 0, 0",
        "PT1H, hours, 0, 1, 0, 0",
        "PT1H0M1S, hours, 0, 1, 1, 0",
        "PT23H59M, hours, 0, 23, 59, 0",
        "PT23H59M1S, days, 1, 0, 0, 0",
        "P1D, days, 1, 0, 0, 0",
        "P1DT1M, days, 1, 1, 0, 0",
        "P36500D, days, 36500, 0, 0, 0",
    })
    void theLargestUnitNamesTheKeyAndWhatIsLeftIsRoundedUp(Duration left, String unit, long days, long hours,
                                                           long minutes, long seconds) {
        TimeLeft time = TimeLeft.of(left.toMillis());

        assertThat(time.unit().key()).isEqualTo(unit);
        assertThat(time).isEqualTo(new TimeLeft(time.unit(), days, hours, minutes, seconds));
    }

    @Test
    void everyPartIsATag() {
        assertThat(TimeLeft.of(Duration.parse("P2DT3H").toMillis()).tags()).isEqualTo(Map.of("days", "2",
            "hours", "3", "minutes", "0", "seconds", "0"));
    }

    @Test
    void aWaitThatIsOverIsNeverShownAsNoTimeAtAll() {
        assertThat(TimeLeft.of(0)).isEqualTo(new TimeLeft(TimeLeft.Unit.SECONDS, 0, 0, 0, 1));
        assertThat(TimeLeft.of(-5_000)).isEqualTo(TimeLeft.of(0));
    }
}
