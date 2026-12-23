package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static so.alaz.glintwork.enchanter.KitFixtures.MINIMAL;
import static so.alaz.glintwork.enchanter.KitFixtures.errors;
import static so.alaz.glintwork.enchanter.KitFixtures.item;
import static so.alaz.glintwork.enchanter.KitFixtures.items;
import static so.alaz.glintwork.enchanter.KitFixtures.kit;
import static so.alaz.glintwork.enchanter.KitFixtures.with;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.config.YamlFolder;

class KitParserTest {

    private static final String AS_WRITTEN = "set bypass-policy: true on this item to give it as written.";

    @Test
    void aFileWithOneItemHasTheDefaultOfEveryOtherKey() throws Exception {
        Kit kit = kit("starter", MINIMAL);

        assertThat(kit).isEqualTo(new Kit("starter", true, 0, Duration.ZERO, false,
            new Kit.Icon("chest", false, null, List.of()),
            List.of(new KitItem("bread", null, 64, 1, null, List.of(), List.of(), List.of(), null, null, List.of(),
                null, false, 0, false)),
            List.of(), List.of(), List.of()));
    }

    @Test
    void everyKeyOfTheFileIsRead() throws Exception {
        Kit kit = kit("hero", """
            config-version: 1
            enabled: false
            order: 7
            cooldown: 12h
            auto-equip: true
            icon:
              material: MINECRAFT:Iron_Chestplate
              glow: true
              item-model: "myserver:hero"
              custom-model-data: [1, 2.5]
            items:
              - material: bread
                amount: 16
            preview-items:
              - material: enchanted_book
                name: "<yellow>A book"
            commands:
              - "/say <player> claimed"
              - say done
            """);

        assertThat(kit.id()).isEqualTo("hero");
        assertThat(kit.enabled()).isFalse();
        assertThat(kit.order()).isEqualTo(7);
        assertThat(kit.cooldown()).isEqualTo(Duration.ofHours(12));
        assertThat(kit.autoEquip()).isTrue();
        assertThat(kit.icon()).isEqualTo(new Kit.Icon("iron_chestplate", true, "myserver:hero", List.of(1f, 2.5f)));
        assertThat(kit.items()).extracting(KitItem::material, KitItem::amount)
            .containsExactly(tuple("bread", 16));
        assertThat(kit.previewItems()).extracting(KitItem::material, KitItem::name)
            .containsExactly(tuple("enchanted_book", "<yellow>A book"));
        assertThat(kit.commands()).containsExactly("say <player> claimed", "say done");
        assertThat(kit.setAside()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hero", "hero kit", "2nd", "hero-kit"})
    void aFileNameThatIsNoIdIsAnError(String id) throws Exception {
        try {
            KitFixtures.parser().parse(id, id + ".yml", StrictYaml.parse(MINIMAL, id + ".yml"));
        } catch (ConfigLoadException failure) {
            assertThat(failure.problems()).singleElement().satisfies(problem -> {
                assertThat(problem.file()).isEqualTo(id + ".yml");
                assertThat(problem.message()).isEqualTo("the file name without .yml is the id of the kit and must be"
                    + " lowercase letters, digits and underscores, starting with a letter, such as starter.yml;"
                    + " rename the file.");
            });
            return;
        }
        throw new AssertionError(id + " loads");
    }

    @Test
    void aKeyTheFormatDoesNotHaveIsAnErrorWhereverItStands() {
        assertThat(errors(MINIMAL + "cooldwn: 5m\n"))
            .containsExactly("cooldwn is not a key this file has; rename it to cooldown, or remove it.");
        assertThat(errors(MINIMAL + "icon: {material: chest, name: Hero}\n"))
            .containsExactly("icon.name is not a key this file has; remove it.");
        assertThat(errors(items("material: bread", "glow: true")))
            .containsExactly("items[0].glow is not a key this file has; remove it.");
        assertThat(errors(items("material: iron_helmet", "trim: {material: copper, pattern: coast, color: red}")))
            .containsExactly("items[0].trim.color is not a key this file has; remove it.");
        assertThat(errors(items("material: iron_helmet", "enchantments:", "  glowing: {min: 0, max: 1, odds: 5}")))
            .containsExactly("items[0].enchantments.glowing.odds is not a key this file has; remove it.");
        assertThat(errors(items("material: player_head", "head: {texture: abc, name: Alex}")))
            .containsExactly("items[0].head.name is not a key this file has; remove it.");
        assertThat(errors(MINIMAL + "preview-items:\n  - {material: bread, order: 1}\n"))
            .containsExactly("preview-items[0].order is not a key this file has; remove it.");
    }

    @Test
    void aMisspeltKeyIsNamedWithTheKeyOfItsOwnGroup() {
        assertThat(errors(MINIMAL + "icon: {material: chest, glwo: true}\n"))
            .containsExactly("icon.glwo is not a key this file has; rename it to glow, or remove it.");
        assertThat(errors(items("material: bread", "amout: 2")))
            .containsExactly("items[0].amout is not a key this file has; rename it to amount, or remove it.");
        assertThat(errors(items("material: iron_helmet", "enchantments:", "  glowing: {min: 0, max: 1, maxx: 1}")))
            .containsExactly("items[0].enchantments.glowing.maxx is not a key this file has; rename it to max, or"
                + " remove it.");
        assertThat(errors(items("material: iron_helmet", "trim: {material: copper, pattern: coast, patern: x}")))
            .containsExactly("items[0].trim.patern is not a key this file has; rename it to pattern, or remove it.");
        assertThat(errors(items("material: player_head", "head: {texture: abc, urll: x}")))
            .containsExactly("items[0].head.urll is not a key this file has; rename it to url, or remove it.");
    }

    @Test
    void everyProblemNamesItsFileAndItsPath() {
        assertThat(KitFixtures.problems(KitFixtures.parser(), items("material: bread", "amount: 0") + "order: -1\n"))
            .extracting(ConfigProblem::file, ConfigProblem::path, ConfigProblem::severity)
            .containsExactly(
                tuple("starter.yml", "order", ConfigProblem.Severity.ERROR),
                tuple("starter.yml", "items[0].amount", ConfigProblem.Severity.ERROR));
    }

    @Test
    void enabledAndAutoEquipAreTrueOrFalse() throws Exception {
        assertThat(with("enabled: false\n").enabled()).isFalse();
        assertThat(with("auto-equip: true\n").autoEquip()).isTrue();
        assertThat(errors(MINIMAL + "enabled: sometimes\n")).containsExactly(
            "enabled is \"sometimes\", which is not true or false; set it to true or false.");
        assertThat(errors(MINIMAL + "auto-equip: 1\n")).containsExactly(
            "auto-equip is 1, which is not true or false; set it to true or false.");
    }

    @Test
    void aSwitchedOffKitIsStillChecked() {
        assertThat(errors(items("material: bread", "amount: 0") + "enabled: false\n")).hasSize(1);
    }

    @Test
    void theOrderIsAWholeNumberFromZeroToTenThousand() throws Exception {
        assertThat(with("order: 10000\n").order()).isEqualTo(10000);
        assertThat(errors(MINIMAL + "order: 10001\n")).containsExactly("order is 10001, which is not a whole number"
            + " from 0 to 10000; set it to a whole number from 0 to 10000.");
        assertThat(errors(MINIMAL + "order: first\n")).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "'\"0\"', 0", "1s, 1", "30s, 30", "5m, 300", "12h, 43200", "12H, 43200", "7d, 604800",
        "36500d, 3153600000"})
    void theCooldownIsZeroOrOneNumberWithAUnit(String written, long seconds) throws Exception {
        assertThat(with("cooldown: " + written + "\n").cooldown()).isEqualTo(Duration.ofSeconds(seconds));
    }

    @Test
    void aFileWithoutACooldownHasNoWait() throws Exception {
        assertThat(kit("starter", MINIMAL).cooldown()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"500ms", "1h30m", "1h 30m", "0s", "36501d", "30", "-5m", "soon", "[1h]", "1.5h"})
    void anyOtherCooldownIsAnError(String written) {
        assertThat(errors(MINIMAL + "cooldown: " + written + "\n")).singleElement().asString()
            .startsWith("cooldown is ")
            .endsWith(", which is not 0 or one whole number followed by s, m, h or d, from 1s to 36500d; set it to one"
                + " length of time such as 12h, or to 0 for no wait.");
    }

    @Test
    void theIconIsAnItemOfTheServer() throws Exception {
        assertThat(with("icon: {material: Iron_Sword}\n").icon().material()).isEqualTo("iron_sword");
        assertThat(with("icon: {glow: true}\n").icon()).isEqualTo(new Kit.Icon("chest", true, null, List.of()));
        assertThat(with("icon: {custom-model-data: 4}\n").icon().customModelData()).containsExactly(4f);
        assertThat(errors(MINIMAL + "icon: {material: water}\n")).containsExactly(
            "icon.material is \"water\", which is not an item of this server; name an item, such as chest.");
        assertThat(errors(MINIMAL + "icon: {material: air}\n")).hasSize(1);
        assertThat(errors(MINIMAL + "icon: {material: not_a_thing}\n")).containsExactly("icon.material is"
            + " \"not_a_thing\"; expected the name of an item such as paper or minecraft:paper.");
        assertThat(errors(MINIMAL + "icon: chest\n")).containsExactly("icon is \"chest\"; expected a group of keys.");
    }

    @Test
    void aValueTaffyOnlyWarnsAboutIsAnError() {
        assertThat(errors(MINIMAL + "icon: {item-model: \"not a key\"}\n")).containsExactly("icon.item-model is"
            + " \"not a key\"; expected a key such as minecraft:diamond_sword, so no item model is set.");
        assertThat(errors(items("material: bread", "custom-model-data: high"))).hasSize(1);
        assertThat(errors(items("material: bread", "lore: one line"))).hasSize(1);
        assertThat(errors(items("material: bread", "name: [a, b]"))).hasSize(1);
    }

    @Test
    void itemsIsAListOfGroupsOfKeys() {
        assertThat(errors("config-version: 1\nitems: bread\n")).containsExactly("items is \"bread\", which is not a"
            + " list of items; write each item as a list entry with its keys.");
        assertThat(errors("config-version: 1\nitems:\n  - material: bread\n  - stone\n")).containsExactly(
            "items[1] is \"stone\", which is not a group of keys; write the keys of the item beneath it.");
        assertThat(errors("config-version: 1\npreview-items: {material: bread}\ncommands: [say hi]\n")).hasSize(1);
    }

    @Test
    void aKeyNamedLikeAnEntryOfTheListIsAnError() {
        assertThat(errors(MINIMAL + "\"items[0]\": {material: stone}\n"))
            .contains("items[0] is not a key this file has; remove it.");
    }

    @Test
    void aKitThatGivesNothingIsAnError() throws Exception {
        String nothing = "items is empty and commands is empty, so the kit gives nothing; add an item or a command.";
        assertThat(errors("config-version: 1\n")).containsExactly(nothing);
        assertThat(errors("config-version: 1\nitems: []\ncommands: []\n")).containsExactly(nothing);
        assertThat(errors("config-version: 1\npreview-items:\n  - material: bread\n")).containsExactly(nothing);
        assertThat(kit("starter", "config-version: 1\ncommands: [say hi]\n").items()).isEmpty();
        assertThat(kit("starter", MINIMAL).commands()).isEmpty();
    }

    @Test
    void aCommandIsATextAndLosesItsLeadingSlash() throws Exception {
        assertThat(with("commands: [\"/say hi\", \"  say <uuid>  \", \"//worldedit\"]\n").commands())
            .containsExactly("say hi", "say <uuid>", "/worldedit");
        assertThat(with("commands: say hi\n").commands()).containsExactly("say hi");
        assertThat(errors(MINIMAL + "commands: [\"say hi\", \"\"]\n")).containsExactly(
            "commands[1] is \"\", which is not a text; set it to a text.");
        assertThat(errors(MINIMAL + "commands: [\"/\"]\n")).containsExactly(
            "commands[0] is only a slash; write the command after it.");
        assertThat(errors(MINIMAL + "commands: {a: b}\n")).hasSize(1);
    }

    @Test
    void aKitThatCanNeverFitIsAnError() throws Exception {
        StringBuilder full = new StringBuilder("config-version: 1\nitems:\n");
        for (int index = 0; index < 36; index++) {
            full.append("  - material: iron_sword\n");
        }
        assertThat(kit("starter", full.toString()).slots()).isEqualTo(36);
        assertThat(errors(full + "  - material: bread\n")).containsExactly("items needs 37 inventory slots and a"
            + " player has 36, so the kit can never be claimed; lower the amounts or take items out.");
    }

    @Test
    void anItemCountsTheStacksItsAmountFills() throws Exception {
        assertThat(kit("starter", items("material: bread", "amount: 64")).slots()).isEqualTo(1);
        assertThat(kit("starter", items("material: bread", "amount: 65")).slots()).isEqualTo(2);
        assertThat(kit("starter", items("material: bread", "amount: 2304")).slots()).isEqualTo(36);
        assertThat(kit("starter", items("material: ender_pearl", "amount: 17")).slots()).isEqualTo(2);
        assertThat(errors(items("material: iron_sword", "amount: 37"))).singleElement().asString()
            .startsWith("items needs 37 inventory slots");
        assertThat(errors(items("material: ender_pearl", "amount: 577"))).hasSize(1);
    }

    @Test
    void withAutoEquipTheFirstSinglePieceForEachArmorSlotCountsForNoSlot() throws Exception {
        String armor = """
            config-version: 1
            items:
              - material: iron_helmet
              - material: iron_chestplate
              - material: iron_leggings
              - material: iron_boots
              - material: leather_helmet
              - material: iron_sword
            """;
        assertThat(kit("starter", armor).slots()).isEqualTo(6);
        assertThat(kit("starter", armor + "auto-equip: true\n").slots()).isEqualTo(2);
        assertThat(kit("starter", items("material: iron_helmet", "amount: 2") + "auto-equip: true\n").slots())
            .isEqualTo(2);

        StringBuilder full = new StringBuilder(armor);
        for (int index = 0; index < 34; index++) {
            full.append("  - material: iron_sword\n");
        }
        assertThat(kit("starter", full + "auto-equip: true\n").slots()).isEqualTo(36);
        assertThat(errors(full.toString())).singleElement().asString().startsWith("items needs 40 inventory slots");
    }

    @Test
    void previewItemsCountForNoSlotAndAreNeverGiven() throws Exception {
        StringBuilder previews = new StringBuilder(MINIMAL + "preview-items:\n");
        for (int index = 0; index < 40; index++) {
            previews.append("  - material: iron_sword\n");
        }
        Kit kit = kit("starter", previews.toString());
        assertThat(kit.slots()).isEqualTo(1);
        assertThat(kit.previewItems()).hasSize(40);
    }

    @Test
    void theMaterialIsAnItemInAnyCaseWithOrWithoutItsNamespace() throws Exception {
        assertThat(item("material: IRON_SWORD").material()).isEqualTo("iron_sword");
        assertThat(item("material: minecraft:iron_sword").material()).isEqualTo("iron_sword");
        assertThat(item("material: Minecraft:Iron_Sword").stackSize()).isEqualTo(1);
        assertThat(errors(items("material: water"))).containsExactly("items[0].material is \"water\", which is not"
            + " an item of this server; name an item, such as iron_sword.");
        assertThat(errors(items("material: sowrd"))).containsExactly("items[0].material is \"sowrd\"; expected the"
            + " name of an item such as paper or minecraft:paper.");
    }

    @Test
    void anItemHasExactlyOneOfMaterialAndItem() {
        assertThat(errors(items("material: potion", "item: '" + KitFixtures.POTION + "'")))
            .containsExactly("items[0].item is set beside material; keep one of the two.");
        assertThat(errors(items("amount: 3"))).containsExactly("items[0].material is missing; add material, or item"
            + " with an item as the give command writes it.");
        assertThat(errors("config-version: 1\nitems:\n  - {}\n")).hasSize(1);
    }

    @Test
    void anItemTextIsReadByTheServerAndTheOtherKeysApplyOverIt() throws Exception {
        KitItem potion = item("item: '" + KitFixtures.POTION + "'", "name: \"<aqua>Speed\"", "amount: 3");
        assertThat(potion.item()).isEqualTo(KitFixtures.POTION);
        assertThat(potion.material()).isEqualTo("potion");
        assertThat(potion.name()).isEqualTo("<aqua>Speed");
        assertThat(potion.stacks()).isEqualTo(3);

        KitItem pearls = item("item: '" + KitFixtures.PEARLS + "'", "amount: 9");
        assertThat(pearls.stackSize()).isEqualTo(4);
        assertThat(pearls.stacks()).isEqualTo(3);
        assertThat(item("material: bread").item()).isNull();
    }

    @Test
    void anItemTextTheServerRefusesIsAnError() {
        assertThat(errors(items("item: minecraft:not_a_thing"))).containsExactly(
            "items[0].item is \"minecraft:not_a_thing\", which names no item of this server.");
        assertThat(errors(items("item: 'serialized:AAAA'"))).containsExactly("items[0].item is in the serialized"
            + " form, which a kit file does not take; write the item as the give command does, such as"
            + " minecraft:potion.");
        assertThat(errors(items("item: [a, b]"))).containsExactly(
            "items[0].item is [a, b]; expected an item as the give command writes it.");
    }

    @Test
    void anItemTextThatHoldsGlintworkDataIsAnError() {
        assertThat(errors(items("item: '" + KitFixtures.ENCHANTED + "'"))).containsExactly("items[0].item gives an"
            + " item that holds Glintwork enchantments; take them out of the text and name them under enchantments.");
    }

    @Test
    void theAmountIsFromOneToThirtySixStacks() throws Exception {
        assertThat(item("material: bread").amount()).isEqualTo(1);
        assertThat(item("material: bread", "amount: 2304").amount()).isEqualTo(2304);
        assertThat(errors(items("material: bread", "amount: 0"))).containsExactly("items[0].amount is 0, which is"
            + " not a whole number from 1 to 2304; set it to a whole number from 1 to 2304.");
        assertThat(errors(items("material: bread", "amount: 2305"))).hasSize(1);
        assertThat(errors(items("material: bread", "amount: many"))).hasSize(1);
    }

    @Test
    void nameAndLoreAreKeptAsWritten() throws Exception {
        KitItem item = item("material: bread", "name: \"<aqua>Loaf\"", "lore: [\"<gray>Fresh.\", \"\"]");
        assertThat(item.name()).isEqualTo("<aqua>Loaf");
        assertThat(item.lore()).containsExactly("<gray>Fresh.", "");
    }

    @Test
    void aNameOrALoreLineMiniMessageRefusesIsAnError() {
        String fix = "write colours as tags such as <red>, without the section sign of the old colour codes.";
        assertThat(errors(items("material: bread", "name: \"\u00a7cBlade\"",
            "lore: [\"<gray>Fresh.\", \"\u00a77Old\"]")))
            .containsExactly("items[0].name is not text MiniMessage reads; " + fix,
                "items[0].lore[1] is not text MiniMessage reads; " + fix);
        assertThat(errors(MINIMAL + "preview-items:\n  - {material: bread, name: \"\u00a7cBlade\"}\n"))
            .containsExactly("preview-items[0].name is not text MiniMessage reads; " + fix);
    }

    @Test
    void aFlagIsAnItemFlagNameInLowerCase() throws Exception {
        assertThat(item("material: bread", "flags: [hide_enchants, hide_attributes]").flags())
            .containsExactly("hide_enchants", "hide_attributes");
        assertThat(errors(items("material: bread", "flags: [hide_enchants, hide_armor_trims]"))).containsExactly(
            "items[0].flags[1] is \"hide_armor_trims\", which is not an item flag; use hide_armor_trim.");
        assertThat(errors(items("material: bread", "flags: [HIDE_ENCHANTS]"))).hasSize(1);
        assertThat(errors(items("material: bread", "flags: {a: b}"))).hasSize(1);
    }

    @Test
    void aTrimNeedsAKnownMaterialAndPatternOnAnArmorPiece() throws Exception {
        assertThat(item("material: iron_boots", "trim: {material: Copper, pattern: coast}").trim())
            .isEqualTo(new KitItem.Trim("copper", "coast"));
        assertThat(item("material: bread").trim()).isNull();
        assertThat(errors(items("material: iron_boots", "trim: {material: copper}"))).containsExactly(
            "items[0].trim needs a material and a pattern, such as quartz and sentry, so no trim is set.");
        assertThat(errors(items("material: iron_boots", "trim: {material: coper, pattern: cost}"))).containsExactly(
            "items[0].trim.material is \"coper\", which is not a trim material of this server; use the key of a trim"
                + " material, such as copper.",
            "items[0].trim.pattern is \"cost\", which is not a trim pattern of this server; use the key of a trim"
                + " pattern, such as coast.");
        assertThat(errors(items("material: iron_sword", "trim: {material: copper, pattern: coast}")))
            .containsExactly("items[0].trim is set on iron_sword, which is not a helmet, a chestplate, leggings or"
                + " boots; remove it.");
    }

    @Test
    void itemModelAndCustomModelDataAreReadAsTaffyReadsThem() throws Exception {
        KitItem item = item("material: bread", "item-model: \"myserver:loaf\"", "custom-model-data: [3, 0.5]");
        assertThat(item.itemModel()).isEqualTo("myserver:loaf");
        assertThat(item.customModelData()).containsExactly(3f, 0.5f);
        assertThat(item("material: bread", "custom-model-data: 7").customModelData()).containsExactly(7f);
        assertThat(errors(items("material: bread", "item-model: \"My Server:loaf\""))).hasSize(1);
    }

    @Test
    void aHeadTakesATextureOrAnAddressOnAPlayerHead() throws Exception {
        assertThat(item("material: player_head", "head: {texture: abc}").head())
            .isEqualTo(new KitItem.Head("abc", null));
        assertThat(item("material: player_head", "head: {url: \"http://textures.example/abc\"}").head())
            .isEqualTo(new KitItem.Head(null, "http://textures.example/abc"));
        assertThat(item("material: player_head").head()).isNull();
        assertThat(errors(items("material: player_head", "head: {texture: abc, url: def}")))
            .containsExactly("items[0].head needs exactly one of texture and url.");
        assertThat(errors(items("material: player_head", "head: {}"))).hasSize(1);
        assertThat(errors(items("material: player_head", "head: Alex"))).containsExactly(
            "items[0].head is \"Alex\", which is not a group of keys; put texture or url beneath it.");
        assertThat(errors(items("material: stone", "head: {texture: abc}"))).containsExactly("items[0].head is set"
            + " on stone, and only a player_head takes a head; remove it, or name a player_head.");
    }

    @Test
    void unbreakableAndBypassPolicyAreTrueOrFalse() throws Exception {
        assertThat(item("material: iron_sword").unbreakable()).isFalse();
        assertThat(item("material: iron_sword", "unbreakable: true").unbreakable()).isTrue();
        assertThat(item("material: iron_sword").bypassPolicy()).isFalse();
        assertThat(item("material: iron_sword", "bypass-policy: true").bypassPolicy()).isTrue();
        assertThat(errors(items("material: iron_sword", "unbreakable: very"))).hasSize(1);
        assertThat(errors(items("material: iron_sword", "bypass-policy: 1"))).hasSize(1);
    }

    @Test
    void theDamageStaysBelowTheDurabilityOfTheItem() throws Exception {
        assertThat(item("material: iron_sword").damage()).isZero();
        assertThat(item("material: iron_sword", "damage: 249").damage()).isEqualTo(249);
        assertThat(errors(items("material: iron_sword", "damage: 250"))).containsExactly(
            "items[0].damage is 250, above the highest damage 249 of iron_sword; lower it.");
        assertThat(errors(items("material: iron_sword", "damage: -1"))).hasSize(1);
        assertThat(errors(items("material: bread", "damage: 0"))).containsExactly(
            "items[0].damage is set on bread, which has no durability; remove it.");
    }

    @Test
    void anEnchantmentIsAGlintworkIdOrAVanillaKeyWithALevelOrARange() throws Exception {
        KitItem helmet = item("material: iron_helmet", "enchantments:", "  minecraft:protection: 2",
            "  minecraft:respiration: {min: 1, max: 3}", "  glowing: {min: 0, max: 1}", "  overload: 255",
            "bypass-policy: true");

        assertThat(helmet.enchantments()).containsExactly(new KitEnchant("minecraft:protection", true, 2, 2),
            new KitEnchant("minecraft:respiration", true, 1, 3), new KitEnchant("glowing", false, 0, 1),
            new KitEnchant("overload", false, 255, 255));
    }

    @Test
    void aVanillaLevelIsNotHeldToTheVanillaCap() throws Exception {
        assertThat(item("material: iron_sword", "enchantments: {minecraft:sharpness: 255}").enchantments())
            .containsExactly(new KitEnchant("minecraft:sharpness", true, 255, 255));
    }

    @Test
    void aBareVanillaNameIsAnErrorThatSaysHowToWriteIt() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {protection: 2}"))).containsExactly(
            "items[0].enchantments.protection is a vanilla enchantment and no Glintwork id; write"
                + " minecraft:protection.");
    }

    @Test
    void anEnchantmentNobodyHasIsAnError() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {hluk: 1}"))).containsExactly(
            "items[0].enchantments.hluk is not an enchantment of Glintwork; use the id of an enchantment file, or the"
                + " key of a vanilla one, such as minecraft:protection.");
        assertThat(errors(items("material: iron_helmet", "enchantments: {minecraft:protecton: 1}")))
            .containsExactly("items[0].enchantments.minecraft:protecton is not an enchantment of this server; use the"
                + " key of one, such as minecraft:protection.");
    }

    @Test
    void aLevelIsOneNumberOrARangeWithinZeroToTwoHundredFiftyFive() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: 0}"))).containsExactly(
            "items[0].enchantments.glowing is 0, which adds nothing; remove it, or write min and max for a level"
                + " that is drawn at each claim.");
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: 256}"))).containsExactly(
            "items[0].enchantments.glowing is 256, which is not a level; write a whole number from 1 to 255, or min"
                + " and max.");
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: high}"))).hasSize(1);
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: {min: 2, max: 1}}")))
            .containsExactly("items[0].enchantments.glowing.min is 2, above max 1; swap the two.");
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: {min: 0, max: 0}}")))
            .containsExactly("items[0].enchantments.glowing.max is 0, so the enchantment is never added; raise it,"
                + " or remove the enchantment.");
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: {min: 1, max: 256}}")))
            .containsExactly("items[0].enchantments.glowing.max is 256, which is not a whole number from 0 to 255;"
                + " set it to a whole number from 0 to 255.");
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: {min: -1, max: 1}}"))).hasSize(1);
        assertThat(errors(items("material: iron_helmet", "enchantments: {glowing: {max: 1}}"))).containsExactly(
            "items[0].enchantments.glowing.min is missing; add a whole number from 0 to 255.");
        assertThat(errors(items("material: iron_helmet", "enchantments: [glowing]"))).hasSize(1);
    }

    @Test
    void anItemThatKeepsThePolicyLoads() throws Exception {
        KitItem boots = item("material: iron_boots", "enchantments:", "  gears: {min: 1, max: 3}", "  overload: 5",
            "  minecraft:feather_falling: 4");
        assertThat(boots.enchantments()).hasSize(3);
        assertThat(kit("starter", items("material: iron_boots", "enchantments: {gears: 3}")).setAside()).isEmpty();
    }

    @Test
    void aLevelAboveTheHighestLevelIsAnError() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {hulk: 5}"))).containsExactly(
            "items[0].enchantments.hulk gives up to level 5, above the highest level 2 of hulk; lower it, or "
                + AS_WRITTEN);
        assertThat(errors(items("material: iron_helmet", "enchantments: {hulk: {min: 1, max: 3}}"))).hasSize(1);
    }

    @Test
    void anEnchantmentOnAnItemOutsideItsGroupsIsAnError() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {gears: 1}"))).containsExactly(
            "items[0].enchantments.gears cannot go on iron_helmet: gears takes the item groups boots; take it off"
                + " this item, or " + AS_WRITTEN);
    }

    @Test
    void twoEnchantmentsThatExcludeEachOtherAreAnError() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {hulk: 1, overload: 1}"))).containsExactly(
            "items[0].enchantments.overload conflicts with hulk on the same item; remove one of the two, or "
                + AS_WRITTEN);
    }

    @Test
    void moreEnchantmentsThanAnItemMayHoldAreAnError() {
        KitParser tight = new KitParser(KitFixtures.server(),
            KitFixtures.eligibility(new EnchantSettings(1, 1, false, false, false)));
        String file = items("material: iron_helmet", "enchantments: {overload: 1, glowing: 1}");
        assertThat(KitFixtures.problems(tight, file))
            .extracting(ConfigProblem::message).containsExactly("items[0].enchantments.glowing is one enchantment"
                + " more than the 1 an item may hold; remove an enchantment, or " + AS_WRITTEN);
    }

    @Test
    void vanillaEnchantmentsCountForTheLimitWhenTheSettingsSaySo() throws Exception {
        KitParser counting = new KitParser(KitFixtures.server(),
            KitFixtures.eligibility(new EnchantSettings(2, 2, true, false, false)));
        String file = items("material: iron_helmet", "enchantments:", "  minecraft:protection: 1",
            "  minecraft:respiration: 1", "  glowing: 1");
        assertThat(KitFixtures.problems(counting, file)).extracting(ConfigProblem::path)
            .containsExactly("items[0].enchantments.glowing");
        assertThat(kit("starter", file).items()).hasSize(1);
    }

    @Test
    void bypassPolicyGivesTheItemAsWrittenAndTheKitNamesWhatItSetsAside() throws Exception {
        Kit kit = kit("hero", """
            config-version: 1
            items:
              - material: iron_helmet
                enchantments: {hulk: 5, overload: {min: 1, max: 9}}
                bypass-policy: true
              - material: iron_chestplate
                enchantments: {hulk: 4, gears: 1}
                bypass-policy: true
              - material: iron_boots
                enchantments: {gears: 3}
                bypass-policy: true
              - material: iron_leggings
                enchantments: {hulk: 2}
            """);

        assertThat(kit.setAside()).containsExactly("the highest level of hulk on 2 items",
            "the conflict of overload with hulk on 1 item", "the item groups of gears on 1 item");
        assertThat(kit.items()).extracting(KitItem::bypassPolicy).containsExactly(true, true, true, false);
        assertThat(kit.items().getFirst().enchantments()).contains(new KitEnchant("overload", false, 1, 9));
    }

    @Test
    void bypassPolicySetsTheLimitAside() throws Exception {
        KitParser tight = new KitParser(KitFixtures.server(),
            KitFixtures.eligibility(new EnchantSettings(1, 1, false, false, false)));
        YamlFolder.Parsed<Kit> parsed = tight.parse("hero", "hero.yml", StrictYaml.parse(items("material: iron_helmet",
            "enchantments: {overload: 1, glowing: 1}", "bypass-policy: true"), "hero.yml"));

        assertThat(parsed.entry().setAside()).containsExactly("the enchantment limit on 1 item");
        assertThat(parsed.problems()).isEmpty();
    }

    @Test
    void withBypassPolicyAnUnknownIdAndALevelOutsideTheRangeStayErrors() {
        assertThat(errors(items("material: iron_helmet", "enchantments: {hluk: 5}", "bypass-policy: true")))
            .singleElement().asString().startsWith("items[0].enchantments.hluk is not an enchantment of Glintwork");
        assertThat(errors(items("material: iron_helmet", "enchantments: {hulk: 256}", "bypass-policy: true")))
            .singleElement().asString().startsWith("items[0].enchantments.hulk is 256, which is not a level");
    }

    @Test
    void aSwitchedOffEnchantmentIsAWarningOfAKitThatLoads() throws Exception {
        YamlFolder.Parsed<Kit> parsed = KitFixtures.parser().parse("hero", "hero.yml", StrictYaml.parse(
            items("material: iron_helmet", "enchantments: {dormant: 9, glowing: 1}"), "hero.yml"));

        assertThat(parsed.problems()).containsExactly(new ConfigProblem("hero.yml", "items[0].enchantments.dormant",
            ConfigProblem.Severity.WARNING, "items[0].enchantments.dormant is switched off, so claims leave it out.",
            null));
        assertThat(parsed.entry().items().getFirst().enchantments()).hasSize(2);
        assertThat(parsed.entry().setAside()).isEmpty();
    }

    @Test
    void aSwitchedOffEnchantmentTakesNoPlaceOfTheLimit() throws Exception {
        KitParser tight = new KitParser(KitFixtures.server(),
            KitFixtures.eligibility(new EnchantSettings(1, 1, false, false, false)));
        YamlFolder.Parsed<Kit> parsed = tight.parse("hero", "hero.yml", StrictYaml.parse(
            items("material: iron_helmet", "enchantments: {dormant: 1, glowing: 1}"), "hero.yml"));

        assertThat(parsed.problems()).extracting(ConfigProblem::severity)
            .containsExactly(ConfigProblem.Severity.WARNING);
    }

    @Test
    void thePolicyIsNotAskedForAPreviewItemAndItsBypassPolicyIsNotKept() throws Exception {
        Kit kit = with("""
            preview-items:
              - material: iron_helmet
                enchantments: {hulk: 9, overload: 9, gears: 3, dormant: 1, minecraft:protection: 10}
                bypass-policy: true
            """);

        assertThat(kit.previewItems().getFirst().enchantments()).hasSize(5);
        assertThat(kit.previewItems().getFirst().bypassPolicy()).isFalse();
        assertThat(kit.setAside()).isEmpty();
    }

    @Test
    void aPreviewItemStillNamesEnchantmentsThatExist() {
        assertThat(errors(MINIMAL + "preview-items:\n  - material: iron_helmet\n    enchantments: {hluk: 1}\n"))
            .singleElement().asString().startsWith("preview-items[0].enchantments.hluk is not an enchantment of");
        assertThat(errors(MINIMAL + "preview-items:\n  - material: iron_helmet\n"
            + "    enchantments: {protection: 1, minecraft:nope: 1}\n")).hasSize(2);
    }

    @Test
    void everyErrorOfAFileIsReportedAtOnce() {
        assertThat(errors("""
            config-version: 1
            order: -1
            cooldown: 1h30m
            icon: {material: water}
            items:
              - material: bread
                amount: 0
                flags: [shiny]
              - material: iron_sword
                damage: 999
                enchantments: {hulk: 1}
            commands: ["/"]
            extra: true
            """)).hasSize(9);
    }

    @Test
    void anArmorPieceIsKnownByTheEndingOfItsId() {
        assertThat(KitItem.Armor.of("turtle_helmet")).contains(KitItem.Armor.HELMET);
        assertThat(KitItem.Armor.of("netherite_chestplate")).contains(KitItem.Armor.CHESTPLATE);
        assertThat(KitItem.Armor.of("leather_leggings")).contains(KitItem.Armor.LEGGINGS);
        assertThat(KitItem.Armor.of("iron_boots")).contains(KitItem.Armor.BOOTS);
        assertThat(KitItem.Armor.of("elytra")).isEmpty();
        assertThat(KitItem.Armor.of("carved_pumpkin")).isEmpty();
    }
}
