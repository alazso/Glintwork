package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.charset.MalformedInputException;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.platform.ImportReport;

class CeKitImportTest {

    private static final Set<String> FILES = Set.of("overload", "hulk", "glowing", "implants", "gears", "rocket",
        "antigravity", "sticky_shot");
    private static final Eligibility ANY = CeKitFixture.anything(FILES);
    private static final String ENCHANTMENTS = """
        Enchantments:
          OverLoad:
            Name: '&9Overload'
            MaxPower: 3
          Hulk:
            Name: '&2Green Giant'
            MaxPower: 2
          Glowing:
            Name: '&eHalo'
            MaxPower: 1
          Implants:
            Name: '&aGrafts'
            MaxPower: 4
          Gears:
            Name: '&6Cogs'
          Rocket:
            Name: '&cRocket'
            MaxPower: 1
          AntiGravity:
            Name: '&bAnti Gravity'
            MaxPower: 3
        """;
    /** Three kits in the shapes CrazyEnchantments reads, with texts and items of their own. */
    private static final String SHAPED = """
        Settings:
          GUI-Size: 27
          Inventory-Name: '&8&lThe kit list'
          GUI-Customization:
            - 'Item:LIGHT_BLUE_STAINED_GLASS_PANE, Name:&7, Slot:4'
        GKitz:
        """ + shaped("Scout", "LIME", "IRON", 11) + shaped("Ranger", "GREEN", "CHAINMAIL", 13)
        + shaped("Rogue", "BLACK", "LEATHER", 15);

    private CeSettingsDefaults defaults = CeConfigFixture.DEFAULTS;
    private final CeKitFixture.MemoryStore store = new CeKitFixture.MemoryStore();
    private final MemoryFile lang = CeConfigFixture.lang();
    private ImportReport.Builder texts = ImportReport.builder();
    private @Nullable YamlConfiguration config;
    private @Nullable String enchantments = ENCHANTMENTS;
    private boolean latin1;
    private CeKitImport.Kits kept = CeKitImport.Kits.NONE;

    private static String shaped(String kit, String pane, String armor, int slot) {
        return """
              %1$s:
                Display:
                  Slot: %4$d
                  Item: %2$s_STAINED_GLASS_PANE
                  Model:
                    Namespace: ''
                    Key: ''
                  Glowing: true
                  Name: '&a&l%1$s'
                  Lore:
                    - '&7A kit for the %1$s.'
                    - ''
                    - '&7Ready again in &f%%hour%%h %%minute%%m'
                Cooldown: '18h'
                Auto-Equip: false
                Items:
                  - 'Item:%3$s_HELMET, Amount:1, Name:&b&lTrail cap, Hulk:1-4, Unbreaking:2, Implants:0-3, \
            Glowing:0-1, Fire_Protection:2, Overload:1-3, Lore:&7Light and quick.,&7Keep it dry.'
                  - 'Item:%3$s_CHESTPLATE, Name:&b&lTrail coat, Hulk:1-4, Projectile_Protection:2, Overload:1-3, \
            Lore:&7Light and quick.'
                  - 'Item:%3$s_LEGGINGS, Amount:1, Name:&b&lTrail legs, Overload:1-3, Blast_Protection:1, Hulk:1-4'
                  - 'Item:%3$s_BOOTS, Name:&b&lTrail shoes, Rocket:0-1, Feather_Falling:2, Anti-Gravity:1-2, \
            Gears:1-3, Hulk:1-4, Overload:1-3'
                Fake-Items:
                  - 'Item:PAPER, Name:&eA note, Lore:&7Read me.,'
                Commands:
                  - 'ce book gears 1 1 %%Player%%'
            """.formatted(kit, pane, armor, slot);
    }

    /** {@link #defaults} with the texts of {@link #SHAPED} as the defaults of their keys. */
    private static CeSettingsDefaults shapedDefaults() {
        YamlConfiguration yaml = CeConfigFixture.parse(SHAPED);
        CeSettingsDefaults table = CeConfigFixture.DEFAULTS.with(CeKeys.KITS, "Settings.GUI-Size", "27");
        for (String path : List.of("Settings.Inventory-Name", "Settings.GUI-Customization", "GKitz.Scout.Display.Name",
            "GKitz.Scout.Display.Lore", "GKitz.Ranger.Display.Name", "GKitz.Ranger.Display.Lore",
            "GKitz.Rogue.Display.Name", "GKitz.Rogue.Display.Lore")) {
            table = table.with(CeKeys.KITS, path, CeSettingsDefaults.stored(CeKeys.Shape.TEXT, yaml.get(path)));
        }
        return table;
    }

    private CeKitImport kits() {
        return new CeKitImport(defaults, CeAliases.load(), CeDefaults.load(), CeKitFixture.server(),
            CeKitFixture.PATTERNS::contains);
    }

    private ImportReport run(String gkitz) {
        return run(gkitz, false);
    }

    private ImportReport run(String gkitz, boolean dryRun) {
        texts = ImportReport.builder();
        ImportReport.Builder report = ImportReport.builder();
        ConfigurationSection section = enchantments == null ? null
            : CeConfigFixture.parse(enchantments).getConfigurationSection("Enchantments");
        kept = kits().run(new CeKitImport.Source(CeConfigFixture.parse(gkitz), latin1, config, section),
            new CeKitImport.Target(store, FILES::contains, new CeLangImport.Lang(lang, false, texts), "en"), dryRun,
            report);
        return report.build();
    }

    /** {@code GKitz.yml} with the one kit {@code name}, whose keys are {@code keys}, each indented by four spaces. */
    private static String kit(String name, String keys) {
        return "GKitz:\n  " + name + ":\n" + keys.indent(4);
    }

    private static String items(String... items) {
        StringBuilder text = new StringBuilder("Items:\n");
        for (String item : items) {
            text.append("  - '").append(item).append("'\n");
        }
        return text.toString();
    }

    private Kit written(String id) throws Exception {
        return CeKitFixture.parse(id, store.files.get(id), ANY);
    }

    private YamlConfiguration language() {
        return CeConfigFixture.parse(lang.text);
    }

    @Test
    void aFileShapedLikeTheDefaultImportsWithNoReportLines() throws Exception {
        defaults = shapedDefaults();

        ImportReport first = run(SHAPED);

        assertThat(first.skipped()).isEmpty();
        assertThat(first.warnings()).isEmpty();
        assertThat(first.read()).isEqualTo(3);
        assertThat(first.imported()).containsExactly(
            "Kit Scout is imported as kits/scout.yml: 4 items, 1 preview item, 1 command, cooldown 18h.",
            "Kit Ranger is imported as kits/ranger.yml: 4 items, 1 preview item, 1 command, cooldown 18h.",
            "Kit Rogue is imported as kits/rogue.yml: 4 items, 1 preview item, 1 command, cooldown 18h.");
        assertThat(texts.build().imported()).isEmpty();
        assertThat(lang.writes).isZero();
        assertThat(store.received).containsExactly("ranger.yml", "rogue.yml", "scout.yml");
        for (String id : List.of("scout", "ranger", "rogue")) {
            Kit kit = written(id);
            assertThat(kit.items()).hasSize(4).allMatch(KitItem::bypassPolicy);
            assertThat(kit.previewItems()).singleElement().matches(item -> !item.bypassPolicy());
            assertThat(kit.commands()).containsExactly("ce book gears 1 1 <player>");
            assertThat(kit.cooldown()).isEqualTo(Duration.ofHours(18));
            assertThat(kit.icon().glow()).isTrue();
            assertThat(kit.items().getFirst().enchantments()).contains(new KitEnchant("glowing", false, 0, 1),
                new KitEnchant("hulk", false, 1, 4), new KitEnchant("minecraft:fire_protection", true, 2, 2));
            assertThat(kit.items().getLast().enchantments()).extracting(KitEnchant::key)
                .doesNotContain("antigravity").contains("rocket", "minecraft:feather_falling");
        }
        assertThat(written("scout").order()).isEqualTo(11);
        assertThat(written("scout").icon().material()).isEqualTo("lime_stained_glass_pane");

        ImportReport second = run(SHAPED);

        assertThat(second.imported()).isEmpty();
        assertThat(second.skipped()).isEmpty();
        assertThat(second.warnings()).isEmpty();
        assertThat(second.read()).isEqualTo(3);
        assertThat(store.creates).isEqualTo(3);
        assertThat(lang.writes).isZero();
    }

    @Test
    void eachKeyOfAKitIsCarriedToItsKitFile() throws Exception {
        ImportReport report = run(kit("Scout", """
            Display:
              Slot: 7
              Item: 'DIAMOND_SWORD#12'
              Model:
                Namespace: myserver
                Key: scout
              Glowing: true
            Auto-Equip: true
            Time: '2d'
            """ + items("Item:IRON_SWORD, Sharpness:2") + """
            Fake-Items:
              - 'Item:BREAD, Amount:3'
            Commands:
              - '/say hi %PLAYER% and %player%'
              - 'eco give %Player% 10'
              - '  '
            """));

        assertThat(report.imported()).containsExactly(
            "Kit Scout is imported as kits/scout.yml: 1 item, 1 preview item, 2 commands, cooldown 2d.");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        Kit kit = written("scout");
        assertThat(kit.order()).isEqualTo(7);
        assertThat(kit.icon()).isEqualTo(new Kit.Icon("diamond_sword", true, "myserver:scout", List.of(12f)));
        assertThat(kit.autoEquip()).isTrue();
        assertThat(kit.enabled()).isTrue();
        assertThat(kit.cooldown()).isEqualTo(Duration.ofDays(2));
        assertThat(kit.items()).singleElement().satisfies(item -> {
            assertThat(item.material()).isEqualTo("iron_sword");
            assertThat(item.enchantments()).containsExactly(new KitEnchant("minecraft:sharpness", true, 2, 2));
            assertThat(item.bypassPolicy()).isFalse();
        });
        assertThat(kit.previewItems()).singleElement().extracting(KitItem::amount).isEqualTo(3);
        assertThat(kit.commands()).containsExactly("say hi <player> and <player>", "eco give <player> 10");
    }

    @Test
    void aKitWithoutDisplayHasTheDefaultIconAndOrder() throws Exception {
        ImportReport report = run(kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.skipped()).isEmpty();
        Kit kit = written("scout");
        assertThat(kit.order()).isZero();
        assertThat(kit.icon()).isEqualTo(new Kit.Icon("chest", false, null, List.of()));
        assertThat(store.files.get("scout")).doesNotContain("icon:").doesNotContain("order:");

        run(kit("Ranger", """
            Display:
              Slot: first
              Model:
                Namespace: myserver
                Key: ''
            Cooldown: 1h
            """ + items("Item:BREAD")));
        assertThat(written("ranger").order()).isZero();
        assertThat(written("ranger").icon().itemModel()).isNull();
    }

    @Test
    void anIconThatIsNoItemOfTheServerIsAChest() throws Exception {
        ImportReport report = run(kit("Scout", "Display:\n  Item: IRON_SPOON\nCooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.skipped()).containsExactly("Kit Scout: Display.Item \"IRON_SPOON\" is no item of this"
            + " server. The kit is imported with a chest as its icon.");
        assertThat(written("scout").icon().material()).isEqualTo("chest");
    }

    @Test
    void anIconWithDataAfterAColonIsTheItemBeforeTheColon() throws Exception {
        Map<String, Kit.Icon> icons = new LinkedHashMap<>();
        icons.put("DIAMOND_SWORD:5#3", new Kit.Icon("diamond_sword", false, null, List.of(3f)));
        icons.put("DIAMOND_SWORD:5", new Kit.Icon("diamond_sword", false, null, List.of()));
        icons.put("POTION:SPEED", new Kit.Icon("potion", false, null, List.of()));
        icons.put("LEATHER_HELMET:RED#7", new Kit.Icon("leather_helmet", false, null, List.of(7f)));
        icons.put("golden apple:1:2", new Kit.Icon("golden_apple", false, null, List.of()));
        int number = 0;
        for (Map.Entry<String, Kit.Icon> icon : icons.entrySet()) {
            String id = "kit" + ++number;

            ImportReport report = run(kit(id, "Display:\n  Item: '" + icon.getKey() + "'\nCooldown: 1h\n"
                + items("Item:BREAD")));

            assertThat(report.skipped()).as(icon.getKey()).isEmpty();
            assertThat(written(id).icon()).as(icon.getKey()).isEqualTo(icon.getValue());
        }
        assertThat(run(kit("other", "Display:\n  Item: 'IRON_SPOON:5#3'\nCooldown: 1h\n" + items("Item:BREAD")))
            .skipped()).containsExactly("Kit other: Display.Item \"IRON_SPOON:5#3\" is no item of this server. The kit"
            + " is imported with a chest as its icon.");
    }

    @Test
    void timeIsReadBeforeCooldownAndTheTwoGetANoteWhenTheyDiffer() throws Exception {
        ImportReport report = run(kit("Scout", "Time: '1d'\nCooldown: '12h'\n" + items("Item:BREAD")));

        assertThat(report.warnings()).containsExactly("Kit Scout has Time \"1d\" and Cooldown \"12h\". Time is"
            + " imported.");
        assertThat(written("scout").cooldown()).isEqualTo(Duration.ofDays(1));
        assertThat(run(kit("Ranger", "Time: '12h'\nCooldown: '12h'\n" + items("Item:BREAD"))).warnings()).isEmpty();
        assertThat(run(kit("Rogue", "Time: ' '\nCooldown: '3h'\n" + items("Item:BREAD"))).warnings()).isEmpty();
        assertThat(written("rogue").cooldown()).isEqualTo(Duration.ofHours(3));
    }

    @Test
    void aCooldownOfSeveralPartsIsSummedAndWrittenAsOneToken() throws Exception {
        Map<String, Duration> cooldowns = Map.of("1d 12h", Duration.ofHours(36), "1d12h", Duration.ofHours(36),
            "1D 30m", Duration.ofMinutes(1470), "90 m", Duration.ofMinutes(90), "1h 1s", Duration.ofSeconds(3601),
            "36500d", Duration.ofDays(36500));
        int number = 0;
        for (Map.Entry<String, Duration> cooldown : cooldowns.entrySet()) {
            String id = "kit" + ++number;
            ImportReport report = run(kit(id, "Cooldown: '" + cooldown.getKey() + "'\n" + items("Item:BREAD")));

            assertThat(report.skipped()).as(cooldown.getKey()).isEmpty();
            assertThat(written(id).cooldown()).as(cooldown.getKey()).isEqualTo(cooldown.getValue());
            assertThat(written(id).enabled()).isTrue();
        }
        assertThat(store.files.get("kit1")).contains("\ncooldown: ");
    }

    @Test
    void aCooldownThatCannotBeReadSwitchesTheKitOff() throws Exception {
        for (String cooldown : List.of("soon", "12", "36501d", "99999999999999999999d", "9223372036854775807d 1d",
            "1w", "-1d")) {
            store.files.clear();
            store.received.clear();
            ImportReport report = run(kit("Scout", "Cooldown: '" + cooldown + "'\n" + items("Item:BREAD")));

            assertThat(report.skipped()).as(cooldown).containsExactly("Kit Scout: the cooldown \"" + cooldown
                + "\" is not a list of numbers with d, h, m or s. The kit is imported switched off. Set cooldown and"
                + " enabled in kits/scout.yml by hand.");
            assertThat(written("scout").enabled()).as(cooldown).isFalse();
            assertThat(written("scout").cooldown()).isZero();
        }
    }

    @Test
    void aKitWithoutACooldownGetsANoteAndNoWait() throws Exception {
        ImportReport report = run(kit("Scout", items("Item:BREAD")));

        assertThat(report.warnings()).containsExactly("Kit Scout has no Cooldown, so it is imported without a wait"
            + " between claims.");
        assertThat(report.imported()).containsExactly("Kit Scout is imported as kits/scout.yml: 1 item, 0 preview"
            + " items, 0 commands, cooldown none.");
        assertThat(written("scout").cooldown()).isZero();
        assertThat(run(kit("Ranger", "Cooldown: '0'\n" + items("Item:BREAD"))).warnings()).isEmpty();
    }

    @Test
    void aDefaultNameAndLoreAreLeftOutAndEditedOnesAreWrittenPlain() throws Exception {
        defaults = shapedDefaults();
        String edited = SHAPED.replace("Name: '&a&lScout'", "Name: '&6&lThe  Champion'")
            .replace("- '&7A kit for the Ranger.'", "- '&7A kit for &cbrave &7people.'");

        run(edited);

        YamlConfiguration written = language();
        assertThat(written.getString("kit.scout.name")).isEqualTo("The Champion");
        assertThat(written.contains("kit.scout.description")).isFalse();
        assertThat(written.contains("kit.ranger.name")).isFalse();
        assertThat(written.getStringList("kit.ranger.description")).containsExactly("A kit for brave people.");
        assertThat(written.contains("kit.rogue")).isFalse();
        assertThat(texts.build().imported()).containsExactly("The name of kit Scout is written to lang/en.yml.",
            "The description of kit Ranger is written to lang/en.yml.");
        assertThat(run(edited).skipped()).containsExactly(CeKitLines.timeLore(1, "en"));
        assertThat(texts.build().imported()).isEmpty();
    }

    @Test
    void theLinesThatShowTheTimeLeftGetOneLineOnlyInEditedLore() {
        defaults = shapedDefaults();
        String edited = SHAPED.replace("- '&7A kit for the Ranger.'", "- '&7Back in %HOUR% hours.'")
            .replace("- '&7A kit for the Rogue.'", "- '&7Edited.'");

        ImportReport report = run(edited);

        assertThat(report.skipped()).containsExactly("GKitz.yml: 3 lines of Display.Lore show the time left of a kit."
            + " They are not imported, since the kit button shows it. To match their wording, set"
            + " gui.kits.kit.cooldown in lang/en.yml.");
        YamlConfiguration written = language();
        assertThat(written.contains("kit.ranger.description")).isFalse();
        assertThat(written.getStringList("kit.rogue.description")).containsExactly("Edited.");
        assertThat(run(SHAPED.replace("GUI-Size: 27", "GUI-Size: 54")).skipped()).containsExactly(
            "GKitz.yml Settings.GUI-Size is edited. The kit menu is laid out in menus/kits.yml. Set it by hand.");
    }

    @Test
    void aNameOrDescriptionTheLanguageFileHoldsIsNotReplaced() {
        lang.text = lang.text + "kit.scout.name: \"Mine\"\n";
        String before = lang.text;

        run(kit("Scout", "Display:\n  Name: '&aScouts'\n  Lore:\n    - '&7Fast.'\nCooldown: 1h\n"
            + items("Item:BREAD")));

        YamlConfiguration written = language();
        assertThat(written.getString("kit.scout.name")).isEqualTo("Mine");
        assertThat(written.getStringList("kit.scout.description")).containsExactly("Fast.");
        assertThat(lang.text).startsWith(before);
        assertThat(texts.build().imported()).containsExactly("The description of kit Scout is written to"
            + " lang/en.yml.");
    }

    @Test
    void onlyAKitThatIsWrittenOrFoundEqualGetsItsTexts() {
        store.files.put("ranger", "config-version: 1\nitems:\n  - material: stone\n");
        String gkitz = "GKitz:\n"
            + "  Scout:\n    Display:\n      Name: '&aFirst'\n    Cooldown: 1h\n    Items:\n      - 'Item:IRON_SPOON'\n"
            + "  Ranger:\n    Display:\n      Name: '&aSecond'\n      Lore:\n        - '&7Mine.'\n    Cooldown: 1h\n"
            + "    Items:\n      - 'Item:BREAD'\n"
            + "  Rogue:\n    Display:\n      Name: '&aThird'\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n";
        String before = lang.text;

        ImportReport report = run(gkitz);

        assertThat(report.skipped()).contains(CeKitLines.empty("Scout"));
        assertThat(report.warnings()).containsExactly(CeKitLines.differs("Ranger", "ranger"));
        assertThat(texts.build().imported()).containsExactly("The name of kit Rogue is written to lang/en.yml.");
        assertThat(language().contains("kit.scout")).isFalse();
        assertThat(language().contains("kit.ranger")).isFalse();
        assertThat(language().getString("kit.rogue.name")).isEqualTo("Third");

        store.files.remove("rogue");
        lang.text = before;
        int writes = lang.writes;

        ImportReport again = run(gkitz);

        assertThat(again.warnings()).contains(CeKitLines.deleted("Rogue", "rogue"));
        assertThat(texts.build().imported()).isEmpty();
        assertThat(lang.writes).isEqualTo(writes);
        assertThat(lang.text).isEqualTo(before);
    }

    @Test
    void theKitsWhoseFileIsWrittenEqualOrLeftBecauseItDiffersAreKeptForTheirCooldowns() {
        store.files.put("ranger", "config-version: 1\nitems:\n  - material: stone\n");
        String gkitz = "GKitz:\n"
            + "  Scout:\n    Cooldown: 1h\n    Items:\n      - 'Item:IRON_SPOON'\n"
            + "  Ranger:\n    Display:\n      Name: '&aSecond'\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n"
            + "  Rogue:\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n"
            + "  Mr.Hero:\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n";

        run(gkitz, true);
        CeKitImport.Kits preview = kept;
        run(gkitz);

        assertThat(kept).isEqualTo(preview);
        assertThat(kept.ids()).containsExactly(Map.entry("Scout", "scout"), Map.entry("Ranger", "ranger"),
            Map.entry("Rogue", "rogue"));
        assertThat(kept.kept()).containsExactlyInAnyOrder("Ranger", "Rogue");
        assertThat(texts.build().imported()).isEmpty();
        assertThat(language().contains("kit.ranger")).isFalse();
        run(gkitz);
        assertThat(kept.kept()).containsExactlyInAnyOrder("Ranger", "Rogue");

        store.files.remove("rogue");
        run(gkitz);

        assertThat(kept.kept()).containsExactly("Ranger");
    }

    @Test
    void aKitThatTheRecordOrTheLettersOfItsFileRefusedIsNotKept() {
        String gkitz = kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD, Name:&aPain dor\u00e9"));
        latin1 = true;
        run(gkitz);
        assertThat(kept.ids()).containsOnlyKeys("Scout");
        assertThat(kept.kept()).isEmpty();

        latin1 = false;
        store.receivedFailure = new IOException("Access is denied");
        run(gkitz);

        assertThat(kept.ids()).containsOnlyKeys("Scout");
        assertThat(kept.kept()).isEmpty();
        store.receivedFailure = null;
        run("Other: 1\n");
        assertThat(kept).isEqualTo(CeKitImport.Kits.NONE);
    }

    @Test
    void aKeptKitIsFoundByItsExactNameThenWithoutRegardToCase() {
        CeKitImport.Kits kits = new CeKitImport.Kits(Map.of("Rogue", "rogue", "ROGUE", "rogue_2", "Scout", "scout"),
            Set.of("Rogue", "Scout"));

        assertThat(kits.id("Rogue")).hasValue("rogue");
        assertThat(kits.id("ROGUE")).isEmpty();
        assertThat(kits.id("scout")).hasValue("scout");
        assertThat(kits.id("Miner")).isEmpty();
    }

    @Test
    void aTimeLineInTheLoreOfAKitThatIsNotImportedIsNotCounted() {
        ImportReport report = run(kit("Scout", "Display:\n  Lore:\n    - '&7Back in %hour%h.'\nCooldown: 1h\n"
            + items("Item:IRON_SPOON")));

        assertThat(report.skipped()).doesNotContain(CeKitLines.timeLore(1, "en"));
        assertThat(run(kit("Scout", "Display:\n  Lore:\n    - '&7Back in %hour%h.'\nCooldown: 1h\n"
            + items("Item:BREAD"))).skipped()).containsExactly(CeKitLines.timeLore(1, "en"));
    }

    @Test
    void anEditedTitleIsWrittenAndTheOtherSettingsAreSetByHand() {
        defaults = shapedDefaults();

        ImportReport report = run(SHAPED.replace("'&8&lThe kit list'", "'&8My kits'")
            .replace("Name:&7, Slot:4'", "Name:&7, Slot:5'"));

        assertThat(texts.build().imported()).containsExactly("lang/en.yml: gui.kits.title Kits to My kits");
        assertThat(language().getString("gui.kits.title")).isEqualTo("My kits");
        assertThat(report.skipped()).containsExactly("GKitz.yml Settings.GUI-Customization is edited. The kit menu is"
            + " laid out in menus/kits.yml. Set it by hand.");
    }

    @Test
    void aNameOrDescriptionWithLettersOutsideEnglishInAFileThatIsNotUtf8IsNotImported() throws Exception {
        latin1 = true;

        ImportReport report = run(kit("Scout", "Display:\n  Name: '&aH\u00e9ros'\n  Lore:\n    - '&7Tr\u00e8s'\n"
            + "    - '&7\u00c0 bient\u00f4t'\nCooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.skipped()).containsExactly(
            "GKitz.yml of CrazyEnchantments: GKitz.Scout.Display.Name holds letters outside English and GKitz.yml is"
                + " not UTF-8, so it is not imported. Save GKitz.yml as UTF-8, then import again.",
            "GKitz.yml of CrazyEnchantments: GKitz.Scout.Display.Lore holds letters outside English and GKitz.yml is"
                + " not UTF-8, so it is not imported. Save GKitz.yml as UTF-8, then import again.");
        assertThat(report.imported()).hasSize(1);
        assertThat(written("scout").items()).hasSize(1);
        assertThat(language().contains("kit.scout")).isFalse();
        assertThat(texts.build().imported()).isEmpty();
    }

    @Test
    void aKitWhoseItemsOrCommandsHoldLettersOutsideEnglishInAFileThatIsNotUtf8IsNotImported() throws Exception {
        latin1 = true;
        String line = "Kit Scout: Items, Fake-Items or Commands hold letters outside English and GKitz.yml is not"
            + " UTF-8, so the kit is not imported. Save GKitz.yml as UTF-8, then import again.";
        List<String> kits = List.of(
            kit("Scout", "Display:\n  Name: '&aFirst'\nCooldown: 1h\n" + items("Item:BREAD, Name:&aPain dor\u00e9")),
            kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD") + "Fake-Items:\n  - 'Item:BOOK, Lore:&7\u00dcber'\n"),
            kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD") + "Commands:\n  - 'say Gr\u00fc\u00df <player>'\n"));
        for (String gkitz : kits) {
            ImportReport report = run(gkitz);

            assertThat(report.skipped()).as(gkitz).containsExactly(line);
            assertThat(report.imported()).as(gkitz).isEmpty();
            assertThat(store.files).as(gkitz).isEmpty();
            assertThat(store.received).as(gkitz).isEmpty();
            assertThat(language().contains("kit.scout")).as(gkitz).isFalse();
        }

        latin1 = false;
        run(kits.getFirst());
        assertThat(written("scout").items().getFirst().name()).isEqualTo("<green>Pain dor\u00e9");
    }

    @Test
    void aNameThatCannotBeWrittenAsPlainTextIsSetByHand() {
        ImportReport report = run(kit("Scout", "Display:\n  Name: \"&aScout\\a\"\nCooldown: 1h\n"
            + items("Item:BREAD")));

        assertThat(report.skipped()).containsExactly("GKitz.yml of CrazyEnchantments: GKitz.Scout.Display.Name could"
            + " not be written as plain text, so it is not imported. Set kit.scout.name in lang/en.yml by hand.");
        assertThat(report.imported()).hasSize(1);
        assertThat(language().contains("kit.scout")).isFalse();
    }

    @Test
    void everyImportedItemWithAGlintworkEnchantmentBypassesThePolicy() throws Exception {
        run(kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_HELMET, Hulk:2", "Item:IRON_SWORD, Sharpness:5",
            "Item:BREAD") + "Fake-Items:\n  - 'Item:BOOK, Hulk:5'\n"));

        Kit kit = written("scout");
        assertThat(kit.items()).extracting(KitItem::bypassPolicy).containsExactly(true, false, false);
        assertThat(kit.previewItems()).extracting(KitItem::bypassPolicy).containsExactly(false);
        assertThat(store.files.get("scout")).contains("bypass-policy: true").contains("# An item with bypass-policy");
    }

    @Test
    void withUnsafeEnchantmentsOffLevelsStopAtMaxPower() throws Exception {
        config = CeConfigFixture.parse("Settings:\n  EnchantmentOptions:\n    UnSafe-Enchantments: false\n");
        String gkitz = kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_CHESTPLATE, Hulk:1-5, OverLoad:4,"
            + " Protection:10, Glowing:0-1", "Item:IRON_BOOTS, Gears:4-6") + "Fake-Items:\n  - 'Item:BOOK, Hulk:5'\n");

        ImportReport report = run(gkitz);

        assertThat(report.warnings()).containsExactly("Kit Scout: 3 levels are lowered to the MaxPower of their"
            + " enchantments, since UnSafe-Enchantments is false.");
        Kit kit = written("scout");
        assertThat(kit.items().get(0).enchantments()).containsExactly(new KitEnchant("hulk", false, 1, 2),
            new KitEnchant("overload", false, 3, 3), new KitEnchant("minecraft:protection", true, 10, 10),
            new KitEnchant("glowing", false, 0, 1));
        assertThat(kit.items().get(1).enchantments()).containsExactly(new KitEnchant("gears", false, 1, 1));
        assertThat(kit.previewItems().getFirst().enchantments()).containsExactly(new KitEnchant("hulk", false, 5, 5));

        store.files.clear();
        store.received.clear();
        config = CeConfigFixture.parse("Settings:\n  EnchantmentOptions:\n    UnSafe-Enchantments: true\n");
        assertThat(run(gkitz).warnings()).isEmpty();
        assertThat(written("scout").items().getFirst().enchantments().getFirst())
            .isEqualTo(new KitEnchant("hulk", false, 1, 5));
    }

    @Test
    void withUnsafeEnchantmentsOffAndNoEnchantmentsYmlLevelsStopAtTheDefaultMaxPower() throws Exception {
        config = CeConfigFixture.parse("Settings:\n  EnchantmentOptions:\n    UnSafe-Enchantments: false\n");
        enchantments = null;

        ImportReport report = run(kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_BOOTS, Hulk:1-9, Gears:7")));

        int hulk = CeDefaults.load().of("Hulk").orElseThrow().maxPower();
        int gears = CeDefaults.load().of("Gears").orElseThrow().maxPower();
        assertThat(report.warnings()).containsExactly("Kit Scout: 2 levels are lowered to the MaxPower of their"
            + " enchantments, since UnSafe-Enchantments is false.");
        assertThat(written("scout").items().getFirst().enchantments()).containsExactly(
            new KitEnchant("hulk", false, 1, hulk), new KitEnchant("gears", false, gears, gears));
    }

    @Test
    void theImportReadsNoCatalog() {
        for (Constructor<?> constructor : CeKitImport.class.getDeclaredConstructors()) {
            assertThat(Arrays.asList(constructor.getParameterTypes())).doesNotContain(Supplier.class,
                EnchantmentRegistry.class, Eligibility.class);
        }
        assertThat(Arrays.stream(CeKitImport.class.getDeclaredFields()).<Class<?>>map(field -> field.getType())
            .toList()).doesNotContain(Supplier.class, EnchantmentRegistry.class, Eligibility.class);
    }

    @Test
    void anEnchantmentWithoutANodeInEnchantmentsYmlIsLeftOut() throws Exception {
        enchantments = "Enchantments:\n  Gears:\n    Name: '&6Cogs'\n";

        ImportReport report = run(kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_BOOTS, Hulk:1, Cogs:2")));

        assertThat(report.skipped()).containsExactly("Kit Scout, Items line 1: \"Hulk:1\" names hulk, which the"
            + " Enchantments.yml of CrazyEnchantments does not hold. The option is left out.");
        assertThat(written("scout").items().getFirst().enchantments())
            .containsExactly(new KitEnchant("gears", false, 2, 2));

        enchantments = null;
        store.files.clear();
        store.received.clear();
        assertThat(run(kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_BOOTS, Hulk:1"))).skipped()).isEmpty();
    }

    @Test
    void twoEnchantmentsWithOneNameGiveTheFirstOfTheFile() throws Exception {
        String gkitz = kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_BOOTS, Giant:2"));
        enchantments = "Enchantments:\n  Hulk:\n    Name: '&2Giant'\n  Gears:\n    Name: '&6Giant'\n";

        run(gkitz);

        assertThat(written("scout").items().getFirst().enchantments()).extracting(KitEnchant::key)
            .containsExactly("hulk");
        store.files.clear();
        store.received.clear();
        enchantments = "Enchantments:\n  Gears:\n    Name: '&6Giant'\n  Hulk:\n    Name: '&2Giant'\n";
        run(gkitz);
        assertThat(written("scout").items().getFirst().enchantments()).extracting(KitEnchant::key)
            .containsExactly("gears");
    }

    @Test
    void anExistingEqualFileIsRecordedAndNotWritten() throws Exception {
        String gkitz = kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_HELMET, Hulk:2"));
        run(gkitz);
        String text = store.files.get("scout");
        store.received.clear();
        store.files.put("scout", "# my own comment\n" + text.replace("cooldown: 1h", "cooldown: 60m"));

        ImportReport report = run(gkitz);

        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(store.files.get("scout")).startsWith("# my own comment\n");
        assertThat(store.received).containsExactly("scout.yml");
        assertThat(store.creates).isEqualTo(1);
    }

    @Test
    void anExistingFileThatDiffersStaysAsItIs() {
        store.files.put("scout", "config-version: 1\nitems:\n  - material: stone\n");

        ImportReport report = run(kit("Scout", "Display:\n  Name: '&aMine'\nCooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.warnings()).containsExactly("kits/scout.yml differs from the kit Scout of GKitz.yml and"
            + " stays as it is, since the import never replaces a kit file. To take the kit of CrazyEnchantments,"
            + " delete kits/scout.yml and its line in received-kits.txt, then run the import once more.");
        assertThat(report.imported()).isEmpty();
        assertThat(store.files.get("scout")).isEqualTo("config-version: 1\nitems:\n  - material: stone\n");
        assertThat(store.received).isEmpty();
        assertThat(language().contains("kit.scout")).isFalse();
        store.files.put("scout", "items: [");
        assertThat(run(kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD"))).warnings()).hasSize(1);
    }

    @Test
    void aDeletedImportedKitStaysDeleted() {
        String gkitz = kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD"));
        run(gkitz);
        store.files.remove("scout");

        ImportReport report = run(gkitz);

        assertThat(report.warnings()).containsExactly("Kit Scout was imported before and kits/scout.yml is gone, so"
            + " the kit stays deleted. To take it once more, remove the line scout.yml from received-kits.txt, then"
            + " run the import.");
        assertThat(report.imported()).isEmpty();
        assertThat(store.files).isEmpty();
        assertThat(store.creates).isEqualTo(1);
    }

    @Test
    void aKitNameWithADotIsNotImported() {
        ImportReport report = run("GKitz:\n  Mr.Hero:\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n"
            + "  Scout:\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n");

        assertThat(report.skipped()).containsExactly("Kit Mr.Hero: a kit name with a dot cannot be read. Rename the"
            + " kit in GKitz.yml and import again.");
        assertThat(store.files).containsOnlyKeys("scout");
        assertThat(report.read()).isEqualTo(2);
    }

    @Test
    void twoNamesWithOneIdGetANumberedId() {
        ImportReport report = run("GKitz:\n  Scout:\n    Cooldown: 1h\n    Items:\n      - 'Item:BREAD'\n"
            + "  SCOUT:\n    Cooldown: 1h\n    Items:\n      - 'Item:STONE'\n");

        assertThat(report.warnings()).containsExactly("Kit SCOUT is imported under the id scout_2, since the id"
            + " scout belongs to kit Scout.");
        assertThat(store.files).containsOnlyKeys("scout", "scout_2");
    }

    @Test
    void aKitThatGivesNothingIsNotImported() {
        ImportReport report = run(kit("Scout", "Cooldown: 1h\n" + items("Item:IRON_SPOON") + "Commands: []\n"));

        assertThat(report.skipped()).containsExactly(
            "Kit Scout, Items line 1: \"Item:IRON_SPOON\" is no item of this server. The line is left out.",
            "Kit Scout has no item and no command that could be imported. The kit is not imported.");
        assertThat(store.files).isEmpty();
        assertThat(store.received).isEmpty();
        assertThat(run("GKitz:\n  Scout: 5\n").skipped()).containsExactly("Kit Scout has no item and no command"
            + " that could be imported. The kit is not imported.");
        assertThat(run(kit("Scout", "Cooldown: 1h\nCommands:\n  - 'say hi'\n")).imported()).containsExactly(
            "Kit Scout is imported as kits/scout.yml: 0 items, 0 preview items, 1 command, cooldown 1h.");
    }

    @Test
    void aKitWhoseFileWouldNotLoadIsNotImported() {
        String swords = String.join("", java.util.Collections.nCopies(37, "  - 'Item:IRON_SWORD'\n"));

        ImportReport report = run(kit("Scout", "Display:\n  Name: '&aMany'\nCooldown: 1h\nItems:\n" + swords));

        assertThat(report.skipped()).singleElement().asString().startsWith("Kit Scout could not be written as a kit"
            + " file: ").contains("37 inventory slots").endsWith(" The kit is not imported.");
        assertThat(store.files).isEmpty();
        assertThat(language().contains("kit.scout")).isFalse();
    }

    @Test
    void aKitFileThatCannotBeWrittenGetsALineToImportAgain() {
        store.createFailure = new IOException("Access is denied");

        ImportReport report = run(kit("Scout", "Display:\n  Name: '&aMine'\nCooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.skipped()).containsExactly("kits/scout.yml could not be written: Access is denied. Fix it"
            + " and import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(store.creates).isEqualTo(1);
        assertThat(store.received).isEmpty();
        assertThat(language().contains("kit.scout")).isFalse();
    }

    @Test
    void aKitFileThatCannotBeReadGetsALineToImportAgain() {
        store.readFailure = new MalformedInputException(1);

        ImportReport report = run(kit("Scout", "Display:\n  Name: '&aMine'\nCooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.skipped()).containsExactly("kits/scout.yml could not be read: Input length = 1. Fix it and"
            + " import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(store.creates).isZero();
        assertThat(store.received).isEmpty();
        assertThat(language().contains("kit.scout")).isFalse();
    }

    @Test
    void aRecordThatCannotBeReadImportsNoKitAndNoText() {
        store.receivedFailure = new IOException("Access is denied");

        ImportReport report = run(kit("Scout", "Display:\n  Name: '&aMine'\n  Lore:\n    - '&7Back in %hour%h.'\n"
            + "Cooldown: 1h\n" + items("Item:BREAD")));

        assertThat(report.skipped()).containsExactly("received-kits.txt could not be read: Access is denied. No kit is"
            + " imported. Fix it and import again.");
        assertThat(report.read()).isEqualTo(1);
        assertThat(report.imported()).isEmpty();
        assertThat(store.files).isEmpty();
        assertThat(store.creates).isZero();
        assertThat(texts.build().imported()).isEmpty();
        assertThat(language().contains("kit.scout")).isFalse();
    }

    @Test
    void aRecordThatCannotBeWrittenGetsALineToImportAgainAndTheNextImportRecordsTheKit() {
        store.recordFailure = new IOException("Disk full");
        String gkitz = kit("Scout", "Cooldown: 1h\n" + items("Item:BREAD"));

        ImportReport report = run(gkitz);

        assertThat(report.skipped()).containsExactly("received-kits.txt could not be written: Disk full. Fix it and"
            + " import again.");
        assertThat(report.imported()).containsExactly("Kit Scout is imported as kits/scout.yml: 1 item, 0 preview"
            + " items, 0 commands, cooldown 1h.");
        assertThat(store.files).containsOnlyKeys("scout");
        assertThat(store.received).isEmpty();

        store.recordFailure = null;
        ImportReport again = run(gkitz);

        assertThat(again.skipped()).isEmpty();
        assertThat(again.imported()).isEmpty();
        assertThat(store.received).containsExactly("scout.yml");
        assertThat(store.creates).isEqualTo(1);
    }

    @Test
    void thePreviewEqualsTheApplyAndWritesNothing() {
        defaults = shapedDefaults();
        String edited = SHAPED.replace("Name: '&a&lScout'", "Name: '&6Champion'")
            .replace("Hulk:1-4", "Hulk:1-4, Sparkle")
            .replace("'&8&lThe kit list'", "'&8My kits'");

        ImportReport preview = run(edited, true);
        ImportReport previewTexts = texts.build();

        assertThat(store.files).isEmpty();
        assertThat(store.creates).isZero();
        assertThat(store.records).isZero();
        assertThat(lang.writes).isZero();
        ImportReport apply = run(edited);
        assertThat(apply).isEqualTo(preview);
        assertThat(texts.build()).isEqualTo(previewTexts);
        assertThat(previewTexts.imported()).hasSize(2);
        assertThat(preview.imported()).hasSize(3);
        assertThat(preview.skipped()).isNotEmpty();
    }

    @Test
    void aSecondApplyChangesNoFileAndImportsNothing() {
        defaults = shapedDefaults();
        String edited = SHAPED.replace("Name: '&a&lScout'", "Name: '&6Champion'")
            .replace("Hulk:1-4", "Hulk:1-4, Sparkle")
            .replace("'&8&lThe kit list'", "'&8My kits'").replace("Cooldown: '18h'", "Cooldown: '1d 2h'");
        ImportReport first = run(edited);
        Map<String, String> files = Map.copyOf(store.files);
        String text = lang.text;
        int writes = lang.writes;

        ImportReport second = run(edited);

        assertThat(second.imported()).isEmpty();
        assertThat(texts.build().imported()).isEmpty();
        assertThat(store.files).isEqualTo(files);
        assertThat(lang.text).isEqualTo(text);
        assertThat(lang.writes).isEqualTo(writes);
        assertThat(store.creates).isEqualTo(3);
        assertThat(second.skipped()).isEqualTo(first.skipped());
        assertThat(second.warnings()).isEqualTo(first.warnings());
    }

    @Test
    void aFileWithoutKitsGetsOneNote() {
        assertThat(run("Settings:\n  GUI-Size: 27\n").warnings())
            .containsExactly("GKitz.yml of CrazyEnchantments holds no kits.");
        assertThat(run("GKitz: {}\n").warnings()).containsExactly("GKitz.yml of CrazyEnchantments holds no kits.");
    }
}
