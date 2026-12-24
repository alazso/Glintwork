package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.MemoryKitCooldowns;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.platform.ImportReport;

/**
 * The default {@code GKitz.yml}, {@code config.yml}, {@code Enchantments.yml} and {@code Data.yml} of
 * CrazyEnchantments, read from the folders {@link CeSettingsDefaultsTest#SOURCE} and
 * {@link CeSettingsDefaultsTest#SOURCE_281} name. Skipped where a variable names no folder.
 */
class CeKitDefaultFilesTest {

    private static final Set<String> SHIPPED = CeConfigFixture.shipped("/enchantments/index.txt").lines()
        .filter(line -> !line.isBlank()).map(line -> line.replace(".yml", "")).collect(Collectors.toSet());

    private static YamlConfiguration read(Path folder, String file) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(folder.resolve(file)));
        return yaml;
    }

    @ParameterizedTest
    @ValueSource(strings = {CeSettingsDefaultsTest.SOURCE, CeSettingsDefaultsTest.SOURCE_281})
    void theDefaultGkitzFileImportsWithNoReportLines(String variable) throws Exception {
        String source = System.getenv(variable);
        assumeTrue(source != null && !source.isBlank(), variable + " names no folder");
        Path folder = Path.of(source);
        CeKitImport.Source files = new CeKitImport.Source(read(folder, CeKeys.KITS), false,
            read(folder, CeKeys.CONFIG), read(folder, "Enchantments.yml").getConfigurationSection("Enchantments"));
        CeKitFixture.MemoryStore store = new CeKitFixture.MemoryStore();
        MemoryFile lang = CeConfigFixture.lang();
        String before = lang.text;

        ImportReport.Builder texts = ImportReport.builder();
        ImportReport.Builder report = ImportReport.builder();
        CeKitImport.Kits kits = CeKitFixture.kits().run(files, new CeKitImport.Target(store, SHIPPED::contains,
            new CeLangImport.Lang(lang, false, texts), "en"), false, report);
        ImportReport first = report.build();

        assertThat(first.skipped()).isEmpty();
        assertThat(first.warnings()).isEmpty();
        assertThat(first.imported()).hasSize(3);
        assertThat(texts.build().imported()).isEmpty();
        assertThat(lang.text).isEqualTo(before);
        assertThat(store.files).containsOnlyKeys("hero", "peacekeeper", "villain");
        Eligibility catalog = CeKitFixture.shipped();
        for (String id : store.files.keySet()) {
            Kit kit = CeKitFixture.parse(id, store.files.get(id), catalog);
            assertThat(kit.items()).as(id).isNotEmpty();
            assertThat(kit.items()).as(id).filteredOn(item -> KitItem.Armor.of(item.material()).isPresent())
                .isNotEmpty().allMatch(KitItem::bypassPolicy);
        }
        assertThat(CeConfigFixture.parse(lang.text).contains("kit.hero")).isFalse();
        assertThat(kits.kept()).containsExactlyInAnyOrder("Hero", "PeaceKeeper", "Villain");
        MemoryKitCooldowns waits = new MemoryKitCooldowns(CeFilesFixture.CLOCK);
        ImportReport.Builder cooldowns = ImportReport.builder();
        String nothing = new CeKitCooldowns(waits, CeFilesFixture.CLOCK).run(read(folder, CeKitCooldowns.FILE), kits,
            false, cooldowns);
        assertThat(cooldowns.build()).isEqualTo(ImportReport.builder().build());
        assertThat(nothing).isEqualTo(CeKitCooldowns.NONE);
        assertThat(waits.size()).isZero();
        assertThat(waits.imported().join()).isEmpty();

        ImportReport.Builder again = ImportReport.builder();
        CeKitFixture.kits().run(files, new CeKitImport.Target(store, SHIPPED::contains,
            new CeLangImport.Lang(lang, false, ImportReport.builder()), "en"), false, again);
        ImportReport second = again.build();

        assertThat(second.imported()).isEmpty();
        assertThat(second.skipped()).isEmpty();
        assertThat(second.warnings()).isEmpty();
        assertThat(List.copyOf(store.received)).containsExactly("hero.yml", "peacekeeper.yml", "villain.yml");
    }
}
