package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.DiagnosticReport;

class KitStoreTest {

    private static final String HERO = KitFixtures.items("material: iron_helmet", "enchantments: {hulk: 2}");
    private static final String BROKEN = KitFixtures.items("material: iron_helmet", "enchantments: {hulk: 5}");
    private static final String BYPASSED = KitFixtures.items("material: iron_helmet", "enchantments: {hulk: 5}",
        "bypass-policy: true");
    private static final String TOO_HIGH = "kits/hero.yml: items[0].enchantments.hulk gives up to level 5, above the"
        + " highest level 2 of hulk; lower it, or set bypass-policy: true on this item to give it as written.";

    private static final Eligibility POLICY = KitFixtures.eligibility(EnchantSettings.DEFAULTS);

    @TempDir
    Path folder;

    private final List<String> log = new ArrayList<>();
    private Logger logger;

    @BeforeEach
    void captureTheLog() {
        logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                log.add(record.getLevel() + " " + record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    private KitStore store() {
        return KitStore.load(new KitLoader(folder, KitFixtures.parser(), logger), logger);
    }

    private void write(String id, String text) throws Exception {
        Files.writeString(folder.resolve(id + ".yml"), text);
    }

    @Test
    void aBrokenFileIsLeftOutAndTheOthersLoad() throws Exception {
        write("starter", KitFixtures.MINIMAL);
        write("hero", BROKEN);
        write("armory", HERO);

        KitStore store = store();

        assertThat(store.get().keySet()).containsExactly("armory", "starter");
        assertThat(store.find("hero")).isEmpty();
        assertThat(store.find("starter")).isPresent();
        assertThat(log).containsExactly("SEVERE " + TOO_HIGH,
            "INFO Loaded 2 kits; 1 file has errors and gives no kit.");
    }

    @Test
    void aFolderWithoutAFileLoadsNoKit() {
        KitStore store = store();

        assertThat(store.get()).isEmpty();
        assertThat(store.shown()).isEmpty();
        assertThat(store.validate(POLICY)).isEmpty();
        assertThat(store.files()).isEmpty();
        assertThat(log).containsExactly("INFO Loaded 0 kits.");
    }

    @Test
    void aFolderThatIsNotThereLoadsNoKit() {
        KitStore store = KitStore.load(new KitLoader(folder.resolve("absent"), KitFixtures.parser(), logger), logger);

        assertThat(store.get()).isEmpty();
        assertThat(store.files()).isEmpty();
        assertThat(store.reload()).isTrue();
    }

    @Test
    void aKitWhoseFileBreaksAtAReloadIsWithdrawn() throws Exception {
        write("hero", HERO);
        write("starter", KitFixtures.MINIMAL);
        KitStore store = store();
        assertThat(store.get().keySet()).containsExactly("hero", "starter");
        log.clear();

        write("hero", BROKEN);

        assertThat(store.reload()).isFalse();
        assertThat(store.get().keySet()).containsExactly("starter");
        assertThat(store.find("hero")).isEmpty();
        assertThat(log).containsExactly("SEVERE " + TOO_HIGH,
            "INFO Loaded 1 kit; 1 file has errors and gives no kit.",
            "WARNING The kit hero is withdrawn until kits/hero.yml is fixed.");
        assertThat(store.withdrawn()).containsExactly("hero");

        assertThat(store.reload()).isFalse();
        assertThat(store.withdrawn()).isEmpty();

        write("hero", HERO);
        assertThat(store.reload()).isTrue();
        assertThat(store.get().keySet()).containsExactly("hero", "starter");
        assertThat(store.withdrawn()).isEmpty();
    }

    @Test
    void validateChecksTheKitsAgainstThePolicyItIsGivenAndNotTheOneInEffect() throws Exception {
        write("armory", KitFixtures.items("material: iron_helmet", "enchantments:", "  overload: {min: 1, max: 3}"));
        write("fresh", KitFixtures.items("material: iron_helmet", "enchantments: {newcomer: 1}"));
        KitStore store = store();
        assertThat(store.get().keySet()).containsExactly("armory");
        Eligibility onDisk = KitFixtures.eligibility(EnchantmentRegistry.of(List.of(
            KitFixtures.definition("overload", true, 2, "armor"),
            KitFixtures.definition("newcomer", true, 1, "helmet"))));

        assertThat(store.validate(onDisk)).containsExactly("kits/armory.yml: items[0].enchantments.overload gives up"
            + " to level 3, above the highest level 2 of overload; lower it, or set bypass-policy: true on this item"
            + " to give it as written.");
        assertThat(store.validate(POLICY)).singleElement().asString()
            .startsWith("kits/fresh.yml: items[0].enchantments.newcomer is not an enchantment of Glintwork");
        assertThat(store.get().keySet()).containsExactly("armory");
    }

    @Test
    void aFileThatIsNotYamlWithdrawsItsKit() throws Exception {
        write("hero", HERO);
        KitStore store = store();

        write("hero", "items: [\n");

        assertThat(store.reload()).isFalse();
        assertThat(store.get()).isEmpty();
        assertThat(store.validate(POLICY)).singleElement().asString().startsWith("kits/hero.yml");
    }

    @Test
    void aFileThatCannotBeReadIsNamedWithTheFolderBeforeItsName() throws Exception {
        Files.createDirectories(folder.resolve("old.yml"));

        KitStore store = store();

        assertThat(store.validate(POLICY)).singleElement().asString().startsWith("cannot read kits/old.yml: ");
        assertThat(log).first().asString().startsWith("SEVERE cannot read kits/old.yml: ");
    }

    @Test
    void aDeletedFileRemovesItsKit() throws Exception {
        write("hero", HERO);
        write("starter", KitFixtures.MINIMAL);
        KitStore store = store();
        log.clear();

        Files.delete(folder.resolve("hero.yml"));

        assertThat(store.reload()).isTrue();
        assertThat(store.get().keySet()).containsExactly("starter");
        assertThat(log).containsExactly("INFO Loaded 1 kit.",
            "INFO The kit hero is removed, because its file is gone.");
    }

    @Test
    void aReloadPutsNewAndChangedFilesInEffect() throws Exception {
        write("starter", KitFixtures.MINIMAL);
        KitStore store = store();

        write("starter", KitFixtures.MINIMAL + "order: 4\n");
        write("hero", HERO);

        assertThat(store.reload()).isTrue();
        assertThat(store.find("starter").orElseThrow().order()).isEqualTo(4);
        assertThat(store.find("hero")).isPresent();
    }

    @Test
    void validateNamesEachMistakeWithFileAndPathAndPutsNothingInEffect() throws Exception {
        write("starter", KitFixtures.MINIMAL);
        KitStore store = store();
        assertThat(store.validate(POLICY)).isEmpty();

        write("starter", KitFixtures.MINIMAL + "order: 9\n");
        write("hero", BROKEN);
        write("sleeper", KitFixtures.items("material: iron_helmet", "enchantments: {dormant: 1}"));
        write("notes", "items: [\n");

        List<String> lines = store.validate(POLICY);

        assertThat(lines).hasSize(3).contains(TOO_HIGH, "kits/sleeper.yml: warning: items[0].enchantments.dormant is"
            + " switched off, so claims leave it out.")
            .anySatisfy(line -> assertThat(line).startsWith("kits/notes.yml"));
        assertThat(store.get().keySet()).containsExactly("starter");
        assertThat(store.find("starter").orElseThrow().order()).isZero();
    }

    @Test
    void aWarningIsLoggedAndTheKitLoads() throws Exception {
        write("sleeper", KitFixtures.items("material: iron_helmet", "enchantments: {dormant: 1}"));

        KitStore store = store();

        assertThat(store.find("sleeper")).isPresent();
        assertThat(log).containsExactly("WARNING kits/sleeper.yml: items[0].enchantments.dormant is switched off, so"
            + " claims leave it out.", "INFO Loaded 1 kit.");
        assertThat(store.reload()).isTrue();
    }

    @Test
    void eachLoadLogsOneLineForAKitWhoseBypassSetsARuleAside() throws Exception {
        write("hero", BYPASSED);
        write("starter", KitFixtures.MINIMAL);

        KitStore store = store();

        assertThat(log).containsExactly(
            "INFO Kit hero: bypass-policy sets aside the highest level of hulk on 1 item.", "INFO Loaded 2 kits.");
        assertThat(store.diagnostics()).containsExactly(new DiagnosticReport.Line("Kits loaded", "2"),
            new DiagnosticReport.Line("Kits switched off", "0"),
            new DiagnosticReport.Line("Kits whose bypass-policy sets a rule aside", "1"));
    }

    @Test
    void theMenuOrderIsByOrderThenByIdWithoutTheSwitchedOffKits() throws Exception {
        write("zeta", KitFixtures.MINIMAL + "order: 1\n");
        write("beta", KitFixtures.MINIMAL + "order: 2\n");
        write("alpha", KitFixtures.MINIMAL + "order: 2\n");
        write("hidden", KitFixtures.MINIMAL + "enabled: false\n");

        KitStore store = store();

        assertThat(store.shown()).extracting(Kit::id).containsExactly("zeta", "alpha", "beta");
        assertThat(store.get().keySet()).containsExactly("alpha", "beta", "hidden", "zeta");
        assertThat(store.diagnostics()).contains(new DiagnosticReport.Line("Kits switched off", "1"));
    }

    @Test
    void theFilesOfTheFolderAreItsYmlFilesSortedByName() throws Exception {
        write("starter", KitFixtures.MINIMAL);
        write("hero", HERO);
        Files.writeString(folder.resolve("notes.txt"), "not a kit");
        Files.writeString(folder.resolve(".hidden.yml"), "not a kit");
        Files.createDirectories(folder.resolve("old.yml"));

        assertThat(store().files()).containsExactly(folder.resolve("hero.yml"), folder.resolve("starter.yml"));
    }

    @Test
    void aFileOfANewerVersionGivesNoKit() throws Exception {
        write("hero", HERO.replace("config-version: 1", "config-version: 2"));

        KitStore store = store();

        assertThat(store.get()).isEmpty();
        assertThat(log).contains("SEVERE kits/hero.yml: config-version is 2, newer than the version 1 this build"
            + " knows, so the file is not read");
    }

    @Test
    void aFolderThatBecameAFileHoldsNoKit() throws Exception {
        Path kits = folder.resolve("kits");
        Files.createDirectories(kits);
        Files.writeString(kits.resolve("hero.yml"), HERO);
        KitStore store = KitStore.load(new KitLoader(kits, KitFixtures.parser(), logger), logger);
        assertThat(store.get().keySet()).containsExactly("hero");

        Files.delete(kits.resolve("hero.yml"));
        Files.delete(kits);
        Files.writeString(kits, "a file where the folder was");

        assertThat(store.reload()).isTrue();
        assertThat(store.get()).isEmpty();
    }

    @Test
    void aFolderThatCannotBeListedAtTheStartLeavesTheStoreEmptyAndThePluginRunning() throws Exception {
        KitLoader loader = mock(KitLoader.class);
        when(loader.load()).thenThrow(new ConfigLoadException("cannot read the folder kits: AccessDeniedException"));
        when(loader.load(POLICY))
            .thenThrow(new ConfigLoadException("cannot read the folder kits: AccessDeniedException"));

        KitStore store = KitStore.load(loader, logger);

        assertThat(store.get()).isEmpty();
        assertThat(log).containsExactly("SEVERE The kits could not be read, so there is none until a reload reads"
            + " them: cannot read the folder kits: AccessDeniedException");
        assertThat(store.validate(POLICY)).containsExactly("cannot read the folder kits: AccessDeniedException");
    }

    @Test
    void aReloadThatCannotListTheFolderKeepsTheKitsInEffect() throws Exception {
        write("hero", HERO);
        KitLoader real = new KitLoader(folder, KitFixtures.parser(), logger);
        KitLoader loader = mock(KitLoader.class);
        when(loader.load()).thenReturn(real.load())
            .thenThrow(new ConfigLoadException("cannot read the folder kits: AccessDeniedException"));
        KitStore store = KitStore.load(loader, logger);
        log.clear();

        assertThat(store.reload()).isFalse();

        assertThat(store.get().keySet()).containsExactly("hero");
        assertThat(log).containsExactly("WARNING The kits in effect stay, because the reload failed: cannot read the"
            + " folder kits: AccessDeniedException");
    }
}
