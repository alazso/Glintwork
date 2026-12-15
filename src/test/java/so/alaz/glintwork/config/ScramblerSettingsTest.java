package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class ScramblerSettingsTest {

    private static Settings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(text, "config.yml"), "config.yml");
    }

    @Test
    void theShippedFileHoldsTheDefaults() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            assertThat(read(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).scrambler())
                .isEqualTo(ScramblerSettings.DEFAULTS)
                .isEqualTo(new ScramblerSettings(true, 30));
        }
    }

    @Test
    void aMissingSectionHasTheDefaultsAndEachKeyIsRead() throws Exception {
        assertThat(read("config-version: 1\n").scrambler()).isEqualTo(ScramblerSettings.DEFAULTS);
        assertThat(read("scrambler: {animation: false}\n").scrambler()).isEqualTo(new ScramblerSettings(false, 30));
        assertThat(read("scrambler: {animation-ticks: 200}\n").scrambler())
            .isEqualTo(new ScramblerSettings(true, 200));
    }

    @Test
    void aValueOutsideItsRangeIsAnErrorNamingTheKey() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("scrambler: {animation: maybe, animation-ticks: 1}\n")).problems())
            .extracting(ConfigProblem::path)
            .containsExactlyInAnyOrder("scrambler.animation", "scrambler.animation-ticks");
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("scrambler: {animation-ticks: 201}\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("scrambler.animation-ticks");
        assertThatIllegalArgumentException().isThrownBy(() -> new ScramblerSettings(true, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new ScramblerSettings(true, 201));
    }
}
