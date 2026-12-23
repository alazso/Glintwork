package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CeLoreTest {

    @TempDir
    Path plugins;

    private final CeAliases aliases = CeAliases.load();
    private final List<Exception> failures = new ArrayList<>();
    private Path crazy;
    private Path kept;

    @BeforeEach
    void start() throws IOException {
        crazy = Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        kept = plugins.resolve("Glintwork").resolve(CeLore.FILE);
        Files.writeString(crazy.resolve("Enchantments.yml"),
            "Enchantments:\n  Viper:\n    Name: '&cSnake Bite'\n    Enabled: true\n"
                + "  LifeSteal:\n    Name: '&7Drain'\n");
        Files.writeString(crazy.resolve("config.yml"), "Settings:\n  Prefix: '&8CE'\n  WhiteScroll:\n"
            + "    ProtectedName: '&b&lSAFE'\n  ProtectionCrystal:\n    Protected: '&6Warded'\n");
    }

    private CeLore load() {
        return CeLore.load(aliases, crazy, kept, failures::add);
    }

    private static void assertEdited(CeLore lore) {
        assertThat(lore.enchantLine("Snake Bite III", "Viper", 3)).isTrue();
        assertThat(lore.enchantLine("Drain 2", "lifesteal", 2)).isTrue();
        assertThat(lore.enchantLine("Viper III", "viper", 3)).isTrue();
        assertThat(lore.whiteScrollLine("\u00a7b\u00a7lSAFE")).isTrue();
        assertThat(lore.whiteScrollLine("PROTECTED")).isFalse();
        assertThat(lore.crystalLine("Warded")).isTrue();
        assertThat(lore.crystalLine("Ancient Protection")).isFalse();
    }

    @Test
    void theNamesAndTextsAreStillKnownOnceTheCrazyEnchantmentsFolderIsGone() throws IOException {
        assertEdited(load());
        Files.delete(crazy.resolve("Enchantments.yml"));
        Files.delete(crazy.resolve("config.yml"));
        Files.delete(crazy);

        assertEdited(load());

        assertThat(CeLore.load(aliases, crazy, failures::add).enchantLine("Snake Bite III", "viper", 3)).isFalse();
        assertThat(failures).isEmpty();
    }

    @Test
    void theKeptFileHoldsOnlyTheNamesAndTheTwoTextsAndIsWrittenOnce() throws Exception {
        load();
        String first = Files.readString(kept);
        Files.setLastModifiedTime(kept, java.nio.file.attribute.FileTime.fromMillis(1_000_000));

        load();
        Files.delete(crazy.resolve("config.yml"));
        load();

        assertThat(Files.readString(kept)).isEqualTo(first).doesNotContain("\r");
        assertThat(Files.getLastModifiedTime(kept).toMillis()).isEqualTo(1_000_000);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(first);
        assertThat(yaml.getKeys(true)).containsExactlyInAnyOrder("Enchantments", "Enchantments.Viper",
            "Enchantments.Viper.Name", "Enchantments.LifeSteal", "Enchantments.LifeSteal.Name", "Settings",
            "Settings.WhiteScroll", "Settings.WhiteScroll.ProtectedName", "Settings.ProtectionCrystal",
            "Settings.ProtectionCrystal.Protected");
        assertThat(first).startsWith("# ");
        assertThat(kept.resolveSibling(CeLore.FILE + ".tmp")).doesNotExist();
        assertThat(failures).isEmpty();
    }

    @Test
    void anEditOfTheCrazyEnchantmentsFilesReplacesWhatWasKept() throws IOException {
        load();
        Files.writeString(crazy.resolve("Enchantments.yml"), "Enchantments:\n  Viper:\n    Name: '&cAdder'\n");
        Files.writeString(crazy.resolve("config.yml"), "Settings:\n  Prefix: '&8CE'\n");

        load();
        Files.delete(crazy.resolve("Enchantments.yml"));
        Files.delete(crazy.resolve("config.yml"));
        CeLore lore = load();

        assertThat(lore.enchantLine("Adder I", "viper", 1)).isTrue();
        assertThat(lore.enchantLine("Snake Bite I", "viper", 1)).isFalse();
        assertThat(lore.enchantLine("Drain I", "lifesteal", 1)).isFalse();
        assertThat(lore.whiteScrollLine("PROTECTED")).isTrue();
        assertThat(lore.crystalLine("Ancient Protection")).isTrue();
        assertThat(failures).isEmpty();
    }

    @Test
    void aServerWithoutCrazyEnchantmentsFilesGetsNoKeptFile() throws IOException {
        Files.delete(crazy.resolve("Enchantments.yml"));
        Files.delete(crazy.resolve("config.yml"));

        CeLore lore = load();

        assertThat(kept).doesNotExist();
        assertThat(lore.enchantLine("Viper II", "viper", 2)).isTrue();
        assertThat(lore.whiteScrollLine("PROTECTED")).isTrue();
        assertThat(failures).isEmpty();
    }

    @Test
    void anUnreadableCrazyEnchantmentsFileLeavesWhatWasKept() throws IOException {
        load();
        Files.writeString(crazy.resolve("Enchantments.yml"), "Enchantments: [unclosed\n");

        assertEdited(load());

        assertThat(failures).hasSize(1);
    }

    @Test
    void anUnreadableKeptFileIsReportedAndLeftAloneWithoutCrazyEnchantmentsFiles() throws IOException {
        Files.createDirectories(kept.getParent());
        Files.writeString(kept, "Enchantments: [unclosed\n");
        Files.delete(crazy.resolve("Enchantments.yml"));
        Files.delete(crazy.resolve("config.yml"));

        CeLore lore = load();

        assertThat(failures).hasSize(1);
        assertThat(kept).hasContent("Enchantments: [unclosed\n");
        assertThat(lore.enchantLine("Viper II", "viper", 2)).isTrue();
    }
}
