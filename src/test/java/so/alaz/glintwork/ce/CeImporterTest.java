package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Scheduler;

class CeImporterTest {

    private static final String SOURCE = """
        Enchantments:
          Viper:
            Enabled: true
            Name: '&7Viper'
            MaxPower: 7
            Enchantment-Type: 'Sword'
            Categories:
              - Common
              - Rare
              - Legendary
            Chance-System:
              Base: 10
              Increase: 5
        """;

    @TempDir
    Path plugins;
    private Path source;
    private Path data;
    private CeImporter importer;

    @BeforeEach
    void folders() throws IOException {
        source = plugins.resolve("CrazyEnchantments");
        data = plugins.resolve("Glintwork");
        Files.createDirectories(data.resolve("enchantments"));
        try (InputStream stream = getClass().getResourceAsStream("/enchantments/viper.yml")) {
            Files.write(data.resolve("enchantments/viper.yml"), stream.readAllBytes());
        }
        importer = new CeImporter(source, data, new CeEnchantmentImport(CeAliases.load(), CeDefaults.load(),
            () -> Set.of("sword"), () -> Set.of("common", "rare", "legendary")),
            mock(Scheduler.class));
    }

    private void write(String text) throws IOException {
        Files.createDirectories(source);
        Files.writeString(source.resolve("Enchantments.yml"), text);
    }

    /** Every file under the plugins folder with its bytes as text. */
    private TreeMap<String, String> tree() throws IOException {
        TreeMap<String, String> tree = new TreeMap<>();
        try (Stream<Path> files = Files.walk(plugins)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                tree.put(plugins.relativize(file).toString().replace('\\', '/'),
                    new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1));
            }
        }
        return tree;
    }

    @Test
    void theImportIsPresentOnlyWhileTheFolderOfCrazyEnchantmentsExists() throws IOException {
        assertThat(importer.id()).isEqualTo("crazyenchantments");
        assertThat(importer.present()).isFalse();
        write(SOURCE);
        assertThat(importer.present()).isTrue();
    }

    @Test
    void aDryRunLeavesEveryFileAsItWas() throws IOException {
        write(SOURCE);
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(true);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(tree()).isEqualTo(before);
    }

    @Test
    void aRealRunChangesTheDefinitionKeepsACopyAndLeavesTheSourceAlone() throws IOException {
        write(SOURCE);
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(false);
        ImportReport again = importer.work(false);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(again.imported()).isEmpty();
        TreeMap<String, String> after = tree();
        assertThat(after.get("CrazyEnchantments/Enchantments.yml")).isEqualTo(SOURCE);
        assertThat(after.get("Glintwork/enchantments/viper.yml"))
            .isEqualTo(before.get("Glintwork/enchantments/viper.yml").replace("max-level: 3", "max-level: 7"));
        List<String> copies = after.keySet().stream().filter(name -> name.startsWith("Glintwork/backups/import/"))
            .toList();
        assertThat(copies).singleElement().satisfies(copy -> {
            assertThat(copy).contains("viper.yml").endsWith(".bak");
            assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/enchantments/viper.yml"));
        });
        assertThat(after).hasSize(3);
    }

    @Test
    void aMissingABrokenAndAnEmptySourceFileAreWarnings() throws IOException {
        Files.createDirectories(source);
        assertThat(importer.work(false).warnings()).singleElement().asString()
            .endsWith("Enchantments.yml does not exist, so no enchantment is imported.");
        write("Enchantments: [");
        assertThat(importer.work(false).warnings()).singleElement().asString()
            .startsWith("Enchantments.yml of CrazyEnchantments has errors, so no enchantment is imported: ");
        write("Other: 1\n");
        assertThat(importer.work(false).warnings())
            .containsExactly("Enchantments.yml of CrazyEnchantments has no Enchantments section.");
    }

    @Test
    void aSourceFileThatIsNotUtf8IsReadWithAWarning() throws IOException {
        Files.createDirectories(source);
        Files.write(source.resolve("Enchantments.yml"),
            SOURCE.replace("'&7Viper'", "'&7Vip\u00e8re'").getBytes(StandardCharsets.ISO_8859_1));

        ImportReport report = importer.work(true);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.warnings()).contains("Enchantments.yml of CrazyEnchantments is not UTF-8 text. It is read as"
            + " Latin-1, so check the letters outside English.");
    }
}
