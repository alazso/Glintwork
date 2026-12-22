package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;

class CeDefaultsTest {

    /** The environment variable that names a default {@code Enchantments.yml} of CrazyEnchantments on this machine. */
    private static final String SOURCE = "GLINTWORK_CE_DEFAULTS";

    private final CeDefaults defaults = CeDefaults.load();

    private static Properties table() throws Exception {
        Properties table = new Properties();
        try (InputStream stream = CeDefaultsTest.class.getResourceAsStream("/ce-defaults.properties")) {
            table.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        return table;
    }

    @Test
    void everyKeyHasSixPartsAndTheHashOfItsDescription() throws Exception {
        Properties table = table();

        assertThat(table).hasSize(105);
        assertThat(defaults.size()).isEqualTo(105);
        table.forEach((key, value) -> {
            assertThat(value.toString().split(";", -1)).as(key.toString()).hasSize(6);
            assertThat(defaults.of(key.toString()).orElseThrow().description()).as(key.toString())
                .matches("[0-9a-f]{16}");
        });
        assertThat(defaults.of("VIPER")).isEqualTo(defaults.of("Viper")).isPresent();
        assertThat(defaults.of("Nothing")).isEmpty();
    }

    @Test
    void theTypesAreTheTenOfTheDefaultFileInItsOrder() {
        assertThat(defaults.typeNames()).containsExactly("Helmet", "Boots", "Armor", "Bow", "Sword", "Axe", "Hoe",
            "Pickaxe", "Tool", "Damaged-Items");
        assertThat(defaults.typeNames().stream().map(type -> defaults.typeItems(type).orElseThrow().size()))
            .containsExactly(7, 6, 25, 1, 6, 6, 6, 6, 25, 58);
        assertThat(defaults.typeItems("bow")).contains(java.util.Set.of("bow"));
        assertThat(defaults.typeItems("damaged-items")).isEqualTo(defaults.typeItems("Damaged-Items")).isPresent();
        assertThat(defaults.typeItems("helmet").orElseThrow()).first().isEqualTo("leather_helmet");
        assertThat(defaults.typeItems("Wands")).isEmpty();
    }

    @Test
    void everyItemOfADefaultTypeIsInTheShippedGroupOfThatType() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream stream = getClass().getResourceAsStream("/groups.yml")) {
            yaml.loadFromString(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
        ItemGroups groups = ItemGroups.read(yaml, "groups.yml", new TestMaterials());

        for (String type : defaults.typeNames()) {
            String group = type.toLowerCase(java.util.Locale.ROOT).replace('-', '_');
            assertThat(groups.materials(group)).as(type).containsAll(defaults.typeItems(type).orElseThrow());
        }
    }

    @Test
    void theDescriptionHashesMatchTheDefaultFile() throws Exception {
        String source = System.getenv(SOURCE);
        assumeTrue(source != null && !source.isBlank(), SOURCE + " names no file");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of(source)));
        ConfigurationSection section = yaml.getConfigurationSection("Enchantments");
        Properties table = table();

        List<String> corrected = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            String hash = CeText.hash(CeText.body(section.getStringList(key + ".Info.Description")).text());
            if (!hash.equals(defaults.of(key).orElseThrow().description())) {
                String line = table.getProperty(key);
                corrected.add(key + "=" + line.substring(0, line.lastIndexOf(';') + 1) + hash);
            }
        }

        assertThat(section.getKeys(false)).hasSize(defaults.size());
        assertThat(corrected).as("the lines of ce-defaults.properties to correct:\n" + String.join("\n", corrected))
            .isEmpty();
    }
}
