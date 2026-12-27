package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;

class ItemEnchanterTest {

    private static final Applicant ADMIN = Applicant.of("Sam", Eligibility.BYPASS::equals);
    private static final Applicant PLAYER = Applicant.of("Alex", permission -> false);

    @TempDir
    Path folder;

    private final List<String> log = new ArrayList<>();
    private ItemAccess access;
    private ItemEnchanter enchanter;

    /** A diamond sword without vanilla enchantments. */
    private static final class Sword extends MemoryItem {

        @Override
        public Map<Enchantment, Integer> getEnchantments() {
            return Map.of();
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("groups:\n  sword: {materials: [diamond_sword]}\n");
        ItemGroups groups = ItemGroups.read(yaml, "groups.yml", new MaterialSource() {
            @Override
            public Set<String> items() {
                return Set.of("diamond_sword");
            }

            @Override
            public Optional<Set<String>> tag(String name) {
                return Optional.empty();
            }

            @Override
            public Set<String> blocks() {
                return Set.of();
            }

            @Override
            public Optional<Set<String>> blockTag(String name) {
                return Optional.empty();
            }

            @Override
            public Set<String> entities() {
                return Set.of();
            }

            @Override
            public Optional<Set<String>> entityTag(String name) {
                return Optional.empty();
            }
        });
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("viper", true, 3,
            Set.of("sword"), Set.of(), Set.of(), Set.of(), List.of(), List.of(), null)));
        Eligibility eligibility = new Eligibility(() -> registry, () -> groups, () -> EnchantSettings.DEFAULTS,
            log::add);
        CeAliases aliases = CeAliases.load();
        Path crazy = Files.createDirectory(folder.resolve("crazyenchantments"));
        access = new ItemAccess(new ItemData(new CeItemFormat(aliases, () -> false,
            CeLore.load(aliases, crazy, failure -> { }))), mock(Presentation.class));
        enchanter = new ItemEnchanter(access, eligibility);
    }

    @Test
    void aBypassOfARouteThatLogsItsOwnIsWrittenWithoutALogLine() {
        Sword sword = new Sword();
        assertThat(Material.DIAMOND_SWORD).isEqualTo(sword.getType());

        ItemEnchanter.Outcome outcome = enchanter.add(sword, "viper", 5, ADMIN, true, false);

        assertThat(outcome.written()).isTrue();
        assertThat(outcome.verdict().bypassed()).isTrue();
        assertThat(access.view(sword).state().enchants()).containsEntry("viper", 5);
        assertThat(log).isEmpty();
    }

    @Test
    void aBypassIsLoggedUnlessTheRouteSaysOtherwise() {
        enchanter.add(new Sword(), "viper", 5, ADMIN, true, true);
        enchanter.add(new Sword(), "viper", 4, ADMIN, true);

        assertThat(log).hasSize(2).allMatch(line -> line.startsWith("Sam bypassed the enchantment policy: viper"));
    }

    @Test
    void whatThePolicyRefusesIsNotWrittenWhateverIsLogged() {
        Sword sword = new Sword();

        ItemEnchanter.Outcome outcome = enchanter.add(sword, "viper", 5, PLAYER, true, false);

        assertThat(outcome.written()).isFalse();
        assertThat(outcome.verdict().allowed()).isFalse();
        assertThat(access.view(sword).state().enchants()).isEmpty();
        assertThat(enchanter.add(sword, "viper", 3, PLAYER, false, false).written()).isTrue();
        assertThat(log).isEmpty();
    }
}
