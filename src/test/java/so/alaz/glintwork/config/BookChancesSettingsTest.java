package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

/** The key {@code books.chances} of {@code config.yml}. */
class BookChancesSettingsTest {

    private static Settings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(text, "config.yml"), "config.yml");
    }

    @Test
    void theShippedFileHasChancesOn() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(read(text).books()).isEqualTo(BookSettings.DEFAULTS);
            assertThat(text).contains("\n  chances: true\n");
        }
    }

    @Test
    void aFileWithoutTheKeyHasChancesOn() throws Exception {
        assertThat(read("config-version: 1\n").books().chances()).isTrue();
        assertThat(read("books: {upgrade: false, upgrade-destroy: item, fail-takes-slot: false, creative: true}\n")
            .books()).isEqualTo(new BookSettings(false, false, false, true, true));
    }

    @Test
    void theKeyTurnsChancesOffAndLeavesTheOtherBookRules() throws Exception {
        assertThat(read("books: {chances: false}\n").books())
            .isEqualTo(new BookSettings(true, true, true, false, false));
        assertThat(read("books: {chances: true}\n").books()).isEqualTo(BookSettings.DEFAULTS);
    }

    @Test
    void aValueThatIsNotTrueOrFalseIsAProblemAtItsPath() {
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("books: {chances: sometimes}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("books.chances");
    }

    @Test
    void theCommentTellsAnOwnerWhatTurningChancesOffDoes() throws Exception {
        List<String> lines = Files.readAllLines(Path.of("src/main/resources/config.yml"));
        int key = lines.indexOf("  chances: true");
        StringBuilder comment = new StringBuilder();
        for (int line = key - 1; lines.get(line).startsWith("  #"); line--) {
            comment.insert(0, lines.get(line).substring(3).strip() + " ");
        }

        assertThat(comment.toString()).contains("always goes on", "never destroys", "dust", "scrambler",
            "/glintwork reload").doesNotContain("\u2014").doesNotContain("\u2013");
        assertThat(lines).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(120));
    }
}
