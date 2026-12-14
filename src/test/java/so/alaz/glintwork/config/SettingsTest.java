package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class SettingsTest {

    private static Settings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(text, "config.yml"), "config.yml");
    }

    @Test
    void theShippedFileHoldsTheDefaults() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            assertThat(read(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).lore())
                .isEqualTo(LoreSettings.DEFAULTS);
        }
    }

    @Test
    void aMissingKeyHasItsDefault() throws Exception {
        assertThat(read("config-version: 1\n").lore()).isEqualTo(LoreSettings.DEFAULTS);
    }

    @Test
    void everyLoreKeyIsRead() throws Exception {
        assertThat(read("""
            lore:
              position: bottom
              hide-level-at-max-one: false
              color-by-category: false
              sort: name
              glint: false
            """).lore()).isEqualTo(new LoreSettings(false, false, false, LoreSettings.Sort.NAME, false));
    }

    @Test
    void aWrongValueIsAnErrorThatNamesItsPath() {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> read("lore:\n  position: middle\n  sort: categroy\n  glint: shiny\n"));

        assertThat(failure.problems()).extracting(ConfigProblem::path)
            .containsExactly("lore.position", "lore.sort", "lore.glint");
        assertThat(failure.problems().get(1).message())
            .isEqualTo("lore.sort is \"categroy\", which is not an order; use category.");
    }
}
