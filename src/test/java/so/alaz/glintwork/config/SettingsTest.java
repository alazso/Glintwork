package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.Price;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class SettingsTest {

    /** A line that sets the base limit, so a read of the rest of a file warns of nothing else. */
    private static final String BASE = "enchanting: {base-limit: 8}\n";

    private static Settings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(text, "config.yml"), "config.yml");
    }

    @Test
    void theShippedFileHoldsTheDefaults() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            Settings shipped = read(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            assertThat(shipped.lore()).isEqualTo(LoreSettings.DEFAULTS);
            assertThat(shipped.engine()).isEqualTo(EngineSettings.DEFAULTS);
            assertThat(shipped.enchant()).isEqualTo(EnchantSettings.DEFAULTS);
            assertThat(shipped.books()).isEqualTo(BookSettings.DEFAULTS);
            assertThat(shipped.locale()).isEqualTo(LocaleSettings.DEFAULTS);
            assertThat(shipped.economy()).isEqualTo(EconomySettings.DEFAULTS);
            assertThat(shipped.shop()).isEqualTo(ShopSettings.DEFAULTS);
            assertThat(shipped.lostBooks()).isEqualTo(LostBookSettings.DEFAULTS);
            assertThat(shipped.dust()).isEqualTo(DustSettings.DEFAULTS);
            assertThat(shipped.scrolls()).isEqualTo(ScrollSettings.DEFAULTS);
            assertThat(shipped.info()).isEqualTo(InfoSettings.DEFAULTS);
            assertThat(shipped.protection()).isEqualTo(ProtectionSettings.DEFAULTS);
            assertThat(shipped.relations()).isEqualTo(RelationSettings.DEFAULTS);
            assertThat(shipped.acquisition()).isEqualTo(AcquisitionSettings.DEFAULTS);
        }
    }

    @Test
    void theRangesOfTheBlackScrollAreRead() throws Exception {
        assertThat(read("config-version: 1\n").scrolls())
            .isEqualTo(new ScrollSettings(new IntRange(30, 70), new IntRange(5, 20)));
        assertThat(read("scrolls: {black: {success: {min: 10, max: 10}, destroy: {min: 0, max: 100}}}\n").scrolls())
            .isEqualTo(new ScrollSettings(new IntRange(10, 10), new IntRange(0, 100)));
        assertThat(read("scrolls: {black: {success: {max: 50}}}\n").scrolls())
            .isEqualTo(new ScrollSettings(new IntRange(30, 50), new IntRange(5, 20)));
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("scrolls: {black: {success: {min: 80, max: 20}, destroy: {min: -1, max: 101}}}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactlyInAnyOrder("scrolls.black.success",
                "scrolls.black.destroy.min", "scrolls.black.destroy.max");
    }

    @Test
    void aSingleNumberIsAFixedRangeOfTheBlackScrollAndAnythingElseIsAnError() throws Exception {
        assertThat(read("scrolls: {black: {success: 100, destroy: 0}}\n").scrolls())
            .isEqualTo(new ScrollSettings(new IntRange(100, 100), new IntRange(0, 0)));
        assertThat(read("scrolls: {black: {destroy: 15}}\n").scrolls())
            .isEqualTo(new ScrollSettings(new IntRange(30, 70), new IntRange(15, 15)));
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("scrolls: {black: {success: \"50-60\", destroy: [1, 2]}}\n"))
            .problems()).extracting(ConfigProblem::path)
            .containsExactlyInAnyOrder("scrolls.black.success", "scrolls.black.destroy");
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("scrolls: {black: {success: 101}}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("scrolls.black.success");
    }

    @Test
    void aRangeWithoutMinAndMaxAndABlackScrollThatIsNoSectionAreErrors() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("scrolls: {black: {success: {low: 10}, destroy: {}}}\n"))
            .problems()).extracting(ConfigProblem::path)
            .containsExactlyInAnyOrder("scrolls.black.success", "scrolls.black.destroy");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("scrolls: {black: 50}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("scrolls.black");
    }

    @Test
    void aScramblerThatIsNoSectionIsAnError() {
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("scrambler: false\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("scrambler");
    }

    @Test
    void scrollRangesOutside0To100AreRefused() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new ScrollSettings(new IntRange(-1, 10), new IntRange(0, 10)));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new ScrollSettings(new IntRange(0, 101), new IntRange(0, 10)));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new ScrollSettings(new IntRange(0, 10), new IntRange(-1, 10)));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new ScrollSettings(new IntRange(0, 10), new IntRange(0, 101)));
    }

    @Test
    void theSharesAndTheLowestPercentOfMysteryDustAreRead() throws Exception {
        assertThat(read("config-version: 1\n").dust()).isEqualTo(new DustSettings(40, 40, 20, 1));
        assertThat(read("dust: {mystery: {success: 1, destroy: 0, failed: 3, lowest: 5}}\n").dust())
            .isEqualTo(new DustSettings(1, 0, 3, 5));
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("dust: {mystery: {success: -1, lowest: 0}}\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("dust.mystery.success", "dust.mystery.lowest");
    }

    @Test
    void aMysteryDustWithoutAnOutcomeIsAnError() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("dust: {mystery: {success: 0, destroy: 0, failed: 0}}\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("dust.mystery");
    }

    @Test
    void dustSettingsOutsideTheirRangesAreRefused() {
        assertThatIllegalArgumentException().isThrownBy(() -> new DustSettings(-1, 1, 1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new DustSettings(1, -1, 1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new DustSettings(1, 1, -1, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new DustSettings(0, 0, 0, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new DustSettings(1, 1, 1, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new DustSettings(1, 1, 1, 101));
        assertThatIllegalArgumentException()
            .isThrownBy(() -> new DustSettings(Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 1));
    }

    @Test
    void theUnhookedPvpCheckIsReadAndProbesByDefault() throws Exception {
        assertThat(ProtectionSettings.DEFAULTS.unhookedPvpCheck()).isEqualTo(ProtectionSettings.Fallback.PROBE);
        assertThat(read("config-version: 1\n").protection()).isEqualTo(ProtectionSettings.DEFAULTS);
        assertThat(read("protection: {}\n").protection()).isEqualTo(ProtectionSettings.DEFAULTS);
        assertThat(read("protection: {unhooked-pvp-check: deny}\n").protection())
            .isEqualTo(new ProtectionSettings(ProtectionSettings.Fallback.DENY));
        assertThat(read("protection: {unhooked-pvp-check: allow}\n").protection().unhookedPvpCheck().id())
            .isEqualTo("allow");
    }

    @Test
    void anUnknownCheckOrAProtectionThatIsNoSectionIsAnError() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("protection: {unhooked-pvp-check: ask}\n")).problems()).singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo("protection.unhooked-pvp-check");
                assertThat(problem.message()).contains("probe", "deny", "allow");
            });
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("protection: probe\n")).problems())
            .singleElement().extracting(ConfigProblem::message).asString().contains("which is not a section");
    }

    @Test
    void theTeamsThatMakeFriendsAreReadAndCountFriendlyFireOffByDefault() throws Exception {
        assertThat(RelationSettings.DEFAULTS.scoreboardTeams()).isEqualTo(RelationSettings.Teams.FRIENDLY_FIRE_OFF);
        assertThat(read("config-version: 1\n").relations()).isEqualTo(RelationSettings.DEFAULTS);
        assertThat(read("relations: {}\n").relations()).isEqualTo(RelationSettings.DEFAULTS);
        assertThat(read("relations: {scoreboard-teams: all}\n").relations())
            .isEqualTo(new RelationSettings(RelationSettings.Teams.ALL));
        assertThat(read("relations: {scoreboard-teams: 'off'}\n").relations())
            .isEqualTo(new RelationSettings(RelationSettings.Teams.OFF));
        assertThat(read("relations:\n  scoreboard-teams: off\n").relations())
            .isEqualTo(new RelationSettings(RelationSettings.Teams.OFF));
        assertThat(read("relations: {scoreboard-teams: friendly-fire-off}\n").relations())
            .isEqualTo(RelationSettings.DEFAULTS);
    }

    @Test
    void anUnknownTeamRuleOrRelationsThatAreNoSectionIsAnError() {
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("relations: {scoreboard-teams: some}\n")).problems()).singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo("relations.scoreboard-teams");
                assertThat(problem.message()).contains("friendly-fire-off", "all", "off");
            });
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("relations: {scoreboard-teams: on}\n")).problems()).singleElement()
            .extracting(ConfigProblem::path).isEqualTo("relations.scoreboard-teams");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("relations: all\n")).problems())
            .singleElement().extracting(ConfigProblem::message).asString().contains("which is not a section");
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
    void theEnchantingRulesAreRead() throws Exception {
        int limit = EnchantSettings.DEFAULTS.limit();
        assertThat(read("config-version: 1\n").enchant()).isEqualTo(new EnchantSettings(limit, limit, false, false,
            false));
        assertThat(read("enchanting: {limit: 4, count-vanilla: true, require-permission: true, grindstone-removes: true}\n")
            .enchant())
            .isEqualTo(new EnchantSettings(4, 4, true, true, true));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("enchanting: {limit: -1}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("enchanting.limit");
    }

    @Test
    void theInfoSettingsAreRead() throws Exception {
        assertThat(InfoSettings.DEFAULTS).isEqualTo(new InfoSettings(true, true));
        assertThat(read("config-version: 1\n").info()).isEqualTo(new InfoSettings(true, true));
        assertThat(read("info: {book-right-click: false}\n").info()).isEqualTo(new InfoSettings(false, true));
        assertThat(read("info: {open-on-held-item: false}\n").info()).isEqualTo(new InfoSettings(true, false));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("info: {book-right-click: often}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("info.book-right-click");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("info: {open-on-held-item: ask}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("info.open-on-held-item");
    }

    @Test
    void anInfoThatIsNoSectionIsAnError() {
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("info: false\n"))
            .problems()).singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo("info");
                assertThat(problem.fix()).isEqualTo("write book-right-click and open-on-held-item beneath it");
            });
    }

    @Test
    void theBaseLimitIsReadAndABaseAboveTheMaximumIsAWarning() throws Exception {
        assertThat(EnchantSettings.DEFAULTS.baseLimit()).isPositive().isLessThan(EnchantSettings.DEFAULTS.limit());
        assertThat(read("enchanting: {base-limit: 0, limit: 0}\n").enchant())
            .isEqualTo(new EnchantSettings(0, 0, false, false, false));
        List<String> warnings = new ArrayList<>();
        assertThat(Settings.read(StrictYaml.parse("enchanting: {base-limit: 12, limit: 1000}\n", "config.yml"),
            "config.yml", warnings::add).enchant()).isEqualTo(new EnchantSettings(12, 1000, false, false, false));
        assertThat(warnings).isEmpty();

        assertThat(Settings.read(StrictYaml.parse("enchanting: {base-limit: 6, limit: 5}\n", "config.yml"),
            "config.yml", warnings::add).enchant().baseLimit()).isEqualTo(6);
        assertThat(warnings).singleElement().asString().contains("enchanting.base-limit", "5",
            "an item without lost places has 6", "only gives back places failed books took");
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("enchanting: {base-limit: -1, limit: 1001}\n")).problems()).extracting(ConfigProblem::path)
            .containsExactlyInAnyOrder("enchanting.base-limit", "enchanting.limit");
        assertThatIllegalArgumentException().isThrownBy(() -> new EnchantSettings(-1, 0, false, false, false));
        assertThatIllegalArgumentException().isThrownBy(() -> new EnchantSettings(0, -1, false, false, false));
    }

    @Test
    void aMissingBaseLimitIsTheLimitWithOneWarningNamingTheNumberUsed() throws Exception {
        List<String> warnings = new ArrayList<>();
        assertThat(Settings.read(StrictYaml.parse("enchanting: {limit: 20}\n", "config.yml"), "config.yml",
            warnings::add).enchant()).isEqualTo(new EnchantSettings(20, 20, false, false, false));
        assertThat(warnings).singleElement().asString().contains("enchanting.base-limit", "missing", "20",
            "a slot crystal adds no place", "below enchanting.limit");
        warnings.clear();

        assertThat(Settings.read(StrictYaml.parse("enchanting: {limit: 5}\n", "config.yml"), "config.yml",
            warnings::add).enchant().baseLimit()).isEqualTo(5);
        assertThat(warnings).singleElement().asString().contains("missing", "5").doesNotContain("above");
        warnings.clear();

        assertThat(Settings.read(StrictYaml.parse("config-version: 1\n", "config.yml"), "config.yml",
            warnings::add).enchant().baseLimit()).isEqualTo(EnchantSettings.DEFAULTS.limit());
        assertThat(warnings).singleElement().asString().contains("missing");
        warnings.clear();

        assertThat(Settings.read(StrictYaml.parse("enchanting: {base-limit: 8, limit: 10}\n", "config.yml"),
            "config.yml", warnings::add).enchant()).isEqualTo(EnchantSettings.DEFAULTS);
        assertThat(warnings).isEmpty();
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("enchanting: {limit: ten}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("enchanting.limit");
    }

    @Test
    void theBookRulesAreRead() throws Exception {
        assertThat(read("config-version: 1\n").books()).isEqualTo(BookSettings.DEFAULTS);
        assertThat(read("books: {upgrade: false, upgrade-destroy: item, fail-takes-slot: false, creative: true}\n")
            .books()).isEqualTo(new BookSettings(false, false, false, true));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("books: {upgrade-destroy: both}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("books.upgrade-destroy");
    }

    @Test
    void theLanguageSettingsAreRead() throws Exception {
        assertThat(read("config-version: 1\n").locale()).isEqualTo(LocaleSettings.DEFAULTS);
        assertThat(read("locale: {default: pt_br, per-player: false}\n").locale())
            .isEqualTo(new LocaleSettings("pt_br", false));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("locale: {default: Deutsch!}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("locale.default");
    }

    @Test
    void theEconomyIsRead() throws Exception {
        assertThat(read("config-version: 1\n").economy()).isEqualTo(EconomySettings.DEFAULTS);
        assertThat(read("economy: {provider: coinsengine, currency: gems}\n").economy())
            .isEqualTo(new EconomySettings("coinsengine", "gems"));
        assertThat(read("economy: {provider: none, currency: 7}\n").economy())
            .isEqualTo(new EconomySettings("none", "7"));
        assertThat(EconomySettings.PROVIDERS).allSatisfy(provider ->
            assertThat(read("economy: {provider: " + provider + "}\n").economy().provider()).isEqualTo(provider));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("economy: {provider: gold}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("economy.provider");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("economy: {currency: [a, b]}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("economy.currency");
    }

    @Test
    void anEconomyWithoutItsCurrencyIsReadWithAWarning() throws Exception {
        List<String> warnings = new ArrayList<>();

        Settings blank = Settings.read(
            StrictYaml.parse(BASE + "economy: {provider: coinsengine, currency: \"  \"}\n", "config.yml"),
            "config.yml", warnings::add);

        assertThat(blank.economy()).isEqualTo(new EconomySettings("coinsengine", ""));
        assertThat(blank.economy().unnamedCurrency()).isTrue();
        assertThat(warnings).singleElement().asString().contains("economy.currency", "coinsengine");
        warnings.clear();
        assertThat(Settings.read(StrictYaml.parse(BASE + "economy: {provider: coinsengine}\n", "config.yml"),
            "config.yml", warnings::add).economy().unnamedCurrency()).isTrue();
        assertThat(warnings).hasSize(1);
        warnings.clear();
        Settings.read(StrictYaml.parse(BASE + "economy: {provider: coinsengine, currency: gems}\n", "config.yml"),
            "config.yml", warnings::add);
        Settings.read(StrictYaml.parse(BASE + "economy: {provider: vault, currency: \"\"}\n", "config.yml"),
            "config.yml", warnings::add);
        assertThat(warnings).isEmpty();
        assertThat(read("economy: {provider: coinsengine}\n").economy().provider()).isEqualTo("coinsengine");
    }

    @Test
    void theSoundAndFireworkSwitchesOfLostBooksAreRead() throws Exception {
        assertThat(read("config-version: 1\n").lostBooks()).isEqualTo(new LostBookSettings(true, false));
        assertThat(read("lost-books: {sound: false, firework: true}\n").lostBooks())
            .isEqualTo(new LostBookSettings(false, true));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("lost-books: {firework: loud}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("lost-books.firework");
    }

    @Test
    void theEnchantingTableSwitchOfTheShopIsRead() throws Exception {
        assertThat(read("config-version: 1\n").shop().enchantingTable()).isFalse();
        assertThat(read("shop: {enchanting-table: true}\n").shop())
            .isEqualTo(new ShopSettings(true, ShopSettings.DEFAULTS.items()));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("shop: {enchanting-table: sometimes}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("shop.enchanting-table");
    }

    @Test
    void theCommandNamesOfCrazyEnchantmentsAreOffUntilTheSwitchIsSet() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            assertThat(read(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).imports())
                .isEqualTo(ImportSettings.DEFAULTS);
        }
        assertThat(ImportSettings.DEFAULTS.ceAliases()).isFalse();
        assertThat(read(BASE).imports().ceAliases()).isFalse();
        assertThat(read(BASE + "import: {}\n").imports().ceAliases()).isFalse();
        assertThat(read(BASE + "import: {ce-aliases: true}\n").imports().ceAliases()).isTrue();
        assertThat(read(BASE + "import:\n  ce-aliases: false\n").imports().ceAliases()).isFalse();
    }

    @Test
    void anImportThatIsNoSectionOrASwitchThatIsNoBooleanIsAnError() {
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("import: 5\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("import");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("import: {ce-aliases: maybe}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("import.ce-aliases");
    }

    @Test
    void theKitsSwitchIsRead() throws Exception {
        assertThat(read("config-version: 1\n").kits()).isTrue();
        assertThat(read("kits: {enabled: false}\n").kits()).isFalse();
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("kits: {enabled: maybe}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("kits.enabled");
    }

    @Test
    void theMetricsSwitchIsRead() throws Exception {
        assertThat(read("config-version: 1\n").metrics()).isTrue();
        assertThat(read("metrics: {enabled: false}\n").metrics()).isFalse();
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("metrics: {enabled: maybe}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("metrics.enabled");
    }

    @Test
    void theEngineLimitsAreRead() throws Exception {
        assertThat(read("config-version: 1\n").engine()).isEqualTo(EngineSettings.DEFAULTS);
        assertThat(read("engine:\n  budget: {targets: 4, blocks: 9}\n  mobs: false\n").engine())
            .isEqualTo(new EngineSettings(4, 9, false, 16, 24));
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("engine:\n  budget: {targets: 0}\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("engine.budget.targets");
    }

    @Test
    void theAllyCapsAreRead() throws Exception {
        assertThat(EngineSettings.DEFAULTS.alliesPerPlayer()).isEqualTo(16);
        assertThat(EngineSettings.DEFAULTS.alliesPerChunk()).isEqualTo(24);
        assertThat(read("engine:\n  allies: {per-player: 1, per-chunk: 256}\n").engine())
            .isEqualTo(new EngineSettings(16, 64, true, 1, 256));
        assertThat(read("engine:\n  allies: {per-player: 64, per-chunk: 1}\n").engine())
            .isEqualTo(new EngineSettings(16, 64, true, 64, 1));
    }

    @Test
    void aFileWithoutAnAllyCapTakesItsShippedValue() throws Exception {
        assertThat(read("engine:\n  budget: {targets: 4}\n").engine())
            .isEqualTo(new EngineSettings(4, 64, true, 16, 24));
        assertThat(read("engine:\n  allies: {per-player: 8}\n").engine())
            .isEqualTo(new EngineSettings(16, 64, true, 8, 24));
        assertThat(read("engine:\n  allies: {per-chunk: 8}\n").engine())
            .isEqualTo(new EngineSettings(16, 64, true, 16, 8));
    }

    @Test
    void anAllyCapOutsideItsRangeIsAnErrorThatNamesItsPathAndItsRange() {
        ConfigLoadException low = catchThrowableOfType(ConfigLoadException.class,
            () -> read("engine:\n  allies: {per-player: 0, per-chunk: 0}\n"));
        ConfigLoadException high = catchThrowableOfType(ConfigLoadException.class,
            () -> read("engine:\n  allies: {per-player: 65, per-chunk: 257}\n"));

        assertThat(low.problems()).extracting(ConfigProblem::path)
            .containsExactly("engine.allies.per-player", "engine.allies.per-chunk");
        assertThat(high.problems()).extracting(ConfigProblem::path)
            .containsExactly("engine.allies.per-player", "engine.allies.per-chunk");
        assertThat(high.getMessage()).contains("is 65, which is not a whole number from 1 to 64",
            "is 257, which is not a whole number from 1 to 256");
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("engine:\n  allies: {per-player: many}\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("engine.allies.per-player");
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

    @Test
    void thePricesOfTheShopAreRead() throws Exception {
        ShopSettings shop = read("shop:\n  items:\n    mystery-dust: {cost: 3, currency: xp_points, percent: 60}\n"
            + "    scrambler: {enabled: false}\n").shop();

        assertThat(shop.items().get(ShopItem.MYSTERY_DUST))
            .isEqualTo(new ShopItemSettings(new Price(true, 3, "xp_points"), 60));
        assertThat(shop.items().get(ShopItem.SCRAMBLER))
            .isEqualTo(new ShopItemSettings(new Price(false, 25, "xp_levels"), 0));
        assertThat(shop.items().get(ShopItem.WHITE_SCROLL)).isEqualTo(ShopSettings.DEFAULTS.items()
            .get(ShopItem.WHITE_SCROLL));
        assertThat(shop.items()).hasSize(9).doesNotContainKey(ShopItem.LOST_BOOK);
        assertThat(read("shop: {items: {}}\n").shop()).isEqualTo(ShopSettings.DEFAULTS);
    }

    @Test
    void aWrongPriceOfTheShopIsAnErrorThatNamesItsPath() {
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("shop:\n  items:\n"
            + "    white-scroll: {enabled: often, cost: -1, currency: gold}\n"
            + "    success-dust: {percent: 0}\n    destroy-dust: {percent: 101}\n    slot-crystal: 5\n"))
            .problems()).extracting(ConfigProblem::path).containsExactlyInAnyOrder(
                "shop.items.white-scroll.enabled", "shop.items.white-scroll.cost", "shop.items.white-scroll.currency",
                "shop.items.success-dust.percent", "shop.items.destroy-dust.percent", "shop.items.slot-crystal");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("shop: {items: cheap}\n"))
            .problems()).singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo("shop.items");
                assertThat(problem.message()).contains("cheap");
            });
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read("shop: {items: {black-scroll: {cost: 1000000001}}}\n")).problems())
            .extracting(ConfigProblem::path).containsExactly("shop.items.black-scroll.cost");
    }

    @Test
    void anUnknownItemOfTheShopIsLeftOutWithAWarning() throws Exception {
        List<String> warnings = new ArrayList<>();

        Settings settings = Settings.read(StrictYaml.parse(BASE + "shop: {items: {sucess-dust: {cost: 1}}}\n",
            "config.yml"), "config.yml", warnings::add);

        assertThat(settings.shop()).isEqualTo(ShopSettings.DEFAULTS);
        assertThat(warnings).singleElement().asString()
            .contains("shop.items.sucess-dust", "not an item the shop sells", "success-dust");
    }

    @Test
    void aLostBookUnderTheItemsOfTheShopPointsToCategoriesYml() throws Exception {
        List<String> warnings = new ArrayList<>();

        Settings settings = Settings.read(StrictYaml.parse(BASE
            + "shop: {items: {lost-book: {cost: 10}, lost-books: {cost: 10}}}\n", "config.yml"), "config.yml",
            warnings::add);

        assertThat(settings.shop()).isEqualTo(ShopSettings.DEFAULTS);
        assertThat(warnings).hasSize(2).allSatisfy(warning -> assertThat(warning)
            .contains("sets no price here", "lost-book of each category in categories.yml", "move it there")
            .doesNotContain("not an item the shop sells"));
    }

    @Test
    void anItemPricedInMoneyWithoutAnEconomyIsReadWithAWarning() throws Exception {
        List<String> warnings = new ArrayList<>();
        String items = "shop: {items: {slot-crystal: {currency: money}, scrambler: {currency: money, cost: 0},"
            + " transmog-scroll: {currency: money, enabled: false}}}\n";

        Settings none = Settings.read(StrictYaml.parse(BASE + "economy: {provider: none}\n" + items, "config.yml"),
            "config.yml", warnings::add);

        assertThat(none.shop().items().get(ShopItem.SLOT_CRYSTAL).price()).isEqualTo(new Price(true, 50, "money"));
        assertThat(warnings).singleElement().asString()
            .contains("shop.items.slot-crystal.currency", "economy.provider");
        warnings.clear();
        Settings.read(StrictYaml.parse(BASE + "economy: {provider: vault}\n" + items, "config.yml"), "config.yml",
            warnings::add);
        assertThat(warnings).isEmpty();
    }
}
