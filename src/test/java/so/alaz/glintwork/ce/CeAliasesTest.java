package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Ids;

class CeAliasesTest {

    private final CeAliases aliases = CeAliases.load();

    @Test
    void mapsEveryCrazyEnchantmentsKeyToOneId() {
        assertThat(aliases.all()).hasSize(105);
        assertThat(aliases.all().values()).allMatch(Ids::valid);
        assertThat(new HashSet<>(aliases.all().values())).hasSize(105);
    }

    @Test
    void matchesAKeyWithoutRegardToLetterCase() {
        assertThat(aliases.id("LifeSteal")).contains("lifesteal");
        assertThat(aliases.id("lifesteal")).contains("lifesteal");
        assertThat(aliases.id("VIPER")).contains("viper");
        assertThat(aliases.id("Sticky-Shot")).isPresent();
        assertThat(aliases.id("NotAnEnchantment")).isEmpty();
    }

    @Test
    void holdsTheTableOfTheParityDocument() throws Exception {
        Map<String, String> documented = new TreeMap<>();
        boolean inTables = false;
        for (String line : Files.readAllLines(Path.of("docs", "PARITY.md"))) {
            if (line.startsWith("### Declarative") || line.startsWith("### Built-in")) {
                inTables = true;
            }
            String[] cells = line.split("\\|");
            if (inTables && line.startsWith("| ") && cells.length > 2 && !cells[1].contains("CE key")
                && !cells[1].contains("---")) {
                documented.put(cells[1].trim().toLowerCase(Locale.ROOT), cells[2].trim());
            }
        }

        assertThat(aliases.all()).isEqualTo(documented);
    }
}
