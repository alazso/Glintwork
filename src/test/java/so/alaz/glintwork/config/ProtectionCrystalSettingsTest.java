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

class ProtectionCrystalSettingsTest {

    private static Settings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(text, "config.yml"), "config.yml");
    }

    @Test
    void theShippedFileHoldsTheDefaults() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            assertThat(read(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).protectionCrystals())
                .isEqualTo(ProtectionCrystalSettings.DEFAULTS)
                .isEqualTo(new ProtectionCrystalSettings(100, true));
        }
    }

    @Test
    void aMissingSectionHasTheDefaultsAndEachKeyIsRead() throws Exception {
        assertThat(read("config-version: 1\n").protectionCrystals()).isEqualTo(ProtectionCrystalSettings.DEFAULTS);
        assertThat(read("protection-crystals: {success: 40}\n").protectionCrystals())
            .isEqualTo(new ProtectionCrystalSettings(40, true));
        assertThat(read("protection-crystals: {lose-protection-on-death: false}\n").protectionCrystals())
            .isEqualTo(new ProtectionCrystalSettings(100, false));
        assertThat(read("protection-crystals: {success: 0}\n").protectionCrystals().success()).isZero();
    }

    @Test
    void aValueOutsideItsRangeOrNoSectionIsAnErrorNamingTheKey() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("protection-crystals: {success: 101, lose-protection-on-death: maybe}\n")).problems())
            .extracting(ConfigProblem::path)
            .containsExactlyInAnyOrder("protection-crystals.success", "protection-crystals.lose-protection-on-death");
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("protection-crystals: 50\n")).problems())
            .extracting(ConfigProblem::path).contains("protection-crystals");
        assertThatIllegalArgumentException().isThrownBy(() -> new ProtectionCrystalSettings(-1, true));
        assertThatIllegalArgumentException().isThrownBy(() -> new ProtectionCrystalSettings(101, true));
    }
}
