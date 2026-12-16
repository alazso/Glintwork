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

class BlacksmithSettingsTest {

    private static Settings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(text, "config.yml"), "config.yml");
    }

    @Test
    void theShippedFileHoldsTheDefaults() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            assertThat(read(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).blacksmith())
                .isEqualTo(BlacksmithSettings.DEFAULTS)
                .isEqualTo(new BlacksmithSettings("xp_levels", 2, 5));
        }
    }

    @Test
    void aMissingSectionHasTheDefaultsAndEachKeyIsRead() throws Exception {
        assertThat(read("config-version: 1\n").blacksmith()).isEqualTo(BlacksmithSettings.DEFAULTS);
        assertThat(read("blacksmith: {currency: money}\n").blacksmith())
            .isEqualTo(new BlacksmithSettings("money", 2, 5));
        assertThat(read("blacksmith: {cost: {level: 0, enchantment: 1000000}}\n").blacksmith())
            .isEqualTo(new BlacksmithSettings("xp_levels", 0, 1_000_000));
    }

    @Test
    void aWrongValueIsAnErrorNamingTheKey() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("blacksmith: {currency: gold, cost: {level: -1, enchantment: 1000001}}\n")).problems())
            .extracting(ConfigProblem::path).containsExactlyInAnyOrder("blacksmith.currency",
                "blacksmith.cost.level", "blacksmith.cost.enchantment");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("blacksmith: 5\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("blacksmith");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("blacksmith: {cost: 5}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("blacksmith.cost");
    }

    @Test
    void aPriceOutsideItsRangeCannotBeMade() {
        assertThatIllegalArgumentException().isThrownBy(() -> new BlacksmithSettings("money", -1, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new BlacksmithSettings("money", 0, -1));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new BlacksmithSettings("money", BlacksmithSettings.MOST + 1, 0));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new BlacksmithSettings("money", 0, BlacksmithSettings.MOST + 1));
    }
}
