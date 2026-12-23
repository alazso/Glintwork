package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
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
    void everyKeyNamesAShippedEnchantmentAndEveryShippedEnchantmentHasAKey() throws IOException {
        Path folder = Path.of("src/main/resources/enchantments");
        List<String> shipped = new ArrayList<>();
        for (String file : Files.readAllLines(folder.resolve("index.txt"))) {
            if (file.isBlank()) {
                continue;
            }
            try (Reader reader = Files.newBufferedReader(folder.resolve(file.strip()))) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
                if (yaml.getBoolean("enabled", true) && !yaml.getStringList("categories").contains("glintwork")) {
                    shipped.add(file.strip().replaceFirst("\\.yml$", ""));
                }
            }
        }

        assertThat(aliases.all().values()).containsExactlyInAnyOrderElementsOf(shipped);
    }

    @Test
    void matchesAKeyWithoutRegardToLetterCase() {
        assertThat(aliases.id("LifeSteal")).contains("lifesteal");
        assertThat(aliases.id("lifesteal")).contains("lifesteal");
        assertThat(aliases.id("VIPER")).contains("viper");
        assertThat(aliases.id("Sticky-Shot")).isPresent();
        assertThat(aliases.id("NotAnEnchantment")).isEmpty();
    }
}
