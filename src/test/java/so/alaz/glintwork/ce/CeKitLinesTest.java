package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CeKitLinesTest {

    private static final CeKitLines.Entry ENTRY = new CeKitLines.Entry("Scout", "scout", "Items", 2);
    private static final String AT = "Kit Scout, Items line 2: ";

    private static void notImported(String line) {
        assertThat(CeLineKind.of(true, line)).as(line).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(CeLineKind.open(line)).as(line).isFalse();
    }

    private static void byHand(String line) {
        assertThat(CeLineKind.of(true, line)).as(line).isEqualTo(CeLineKind.BY_HAND);
        assertThat(CeLineKind.open(line)).as(line).isFalse();
    }

    private static void again(String line) {
        assertThat(CeLineKind.of(true, line)).as(line).isEqualTo(CeLineKind.AGAIN);
        assertThat(CeLineKind.open(line)).as(line).isTrue();
    }

    private static void note(String line) {
        assertThat(CeLineKind.of(false, line)).as(line).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.open(line)).as(line).isFalse();
    }

    @Test
    void eachLineOfAnItemStringIsWordForWordAndStandsUnderItsHeading() {
        List<String> lines = List.of(
            CeKitLines.unknownOption(ENTRY, "Sparkle:2"),
            CeKitLines.unknownItem(ENTRY, "Item:IRON_SPOON"),
            CeKitLines.noItem(ENTRY),
            CeKitLines.noVariant(ENTRY, "Item:IRON_SWORD:SPEED"),
            CeKitLines.amount(ENTRY, "Amount:many"),
            CeKitLines.damage(ENTRY, "Damage:900"),
            CeKitLines.level(ENTRY, "Protection:3-1"),
            CeKitLines.model(ENTRY, "Item-Model:loaf"),
            CeKitLines.playerName(ENTRY, "Player:Steve"),
            CeKitLines.colours(ENTRY, "Name:&xOdd"),
            CeKitLines.unbreakable(ENTRY, "Unbreakable-Item:maybe"),
            CeKitLines.noFile(ENTRY, "Hulk:1", "hulk"),
            CeKitLines.placeholder(ENTRY, "Name:%player_name%"),
            CeKitLines.unregistered(ENTRY, "Mermaid:1", "mermaid"));
        assertThat(lines).containsExactly(
            AT + "\"Sparkle:2\" names no option, enchantment or item flag. The option is left out.",
            AT + "\"Item:IRON_SPOON\" is no item of this server. The line is left out.",
            "Kit Scout, Items line 2 names no item. The line is left out.",
            AT + "\"Item:IRON_SWORD:SPEED\" names no potion type and no colour that this item can take. The item is"
                + " imported without it.",
            AT + "\"Amount:many\" is no whole number from 1 to 2304. The amount is 1.",
            AT + "\"Damage:900\" is no damage this item can take. The damage is left out.",
            AT + "\"Protection:3-1\" is no level and no range of levels from 0 to 255. The enchantment is left out.",
            AT + "\"Item-Model:loaf\" is not written as namespace!key. The model is left out.",
            AT + "\"Player:Steve\" is a player name, and a kit head takes a texture. The head is left plain.",
            AT + "the text of \"Name:&xOdd\" could not be turned into tags. It is imported without its colours.",
            AT + "\"Unbreakable-Item:maybe\" is neither true nor false. The item is imported breakable.",
            AT + "\"Hulk:1\" names hulk, which has no file in the enchantments folder. The option is left out.",
            AT + "the text of \"Name:%player_name%\" holds a placeholder, which a kit item shows as written.",
            AT + "\"Mermaid:1\" names mermaid, which the Enchantments.yml of CrazyEnchantments does not hold. The"
                + " option is left out.");
        lines.forEach(CeKitLinesTest::notImported);

        List<String> hand = List.of(
            CeKitLines.trim(ENTRY, "Trim-Pattern:coast"),
            CeKitLines.banner(ENTRY, "Stripe_Top:RED"),
            CeKitLines.hyphenated(ENTRY, "Over-Load:2", "overload"),
            CeKitLines.oldName(ENTRY, "Oxygen:2", "minecraft:respiration"),
            CeKitLines.texture(ENTRY, "Player:eyJ0ZXh0dXJlcyI6e319"));
        assertThat(hand).containsExactly(
            AT + "the trim \"Trim-Pattern:coast\" is not imported. To use it, add trim to the item in kits/scout.yml"
                + " by hand.",
            AT + "the banner pattern \"Stripe_Top:RED\" is not imported. To use it, write the banner with the item"
                + " key in kits/scout.yml by hand.",
            AT + "\"Over-Load:2\" is not the name of an enchantment. The option is left out. To use overload, add it"
                + " to the item in kits/scout.yml by hand.",
            AT + "\"Oxygen:2\" is an old name of minecraft:respiration and is not imported. To use it, add"
                + " minecraft:respiration to the item in kits/scout.yml by hand.",
            AT + "the head texture \"Player:eyJ0ZXh0dXJlcyI6e319\" is not imported. To use it, add a head with that"
                + " texture to the item in kits/scout.yml by hand.");
        hand.forEach(CeKitLinesTest::byHand);
    }

    @Test
    void eachLineOfAKitIsWordForWordAndStandsUnderItsHeading() {
        String icon = CeKitLines.icon("Scout", "IRON_SPOON");
        String empty = CeKitLines.empty("Scout");
        String unparsed = CeKitLines.unparsed("Scout", "items[0].damage: is 900, above the highest damage 164");
        assertThat(List.of(icon, empty, unparsed)).containsExactly(
            "Kit Scout: Display.Item \"IRON_SPOON\" is no item of this server. The kit is imported with a chest as its"
                + " icon.",
            "Kit Scout has no item and no command that could be imported. The kit is not imported.",
            "Kit Scout could not be written as a kit file: items[0].damage: is 900, above the highest damage 164. The"
                + " kit is not imported.");
        List.of(icon, empty, unparsed).forEach(CeKitLinesTest::notImported);

        String cooldown = CeKitLines.cooldown("Scout", "scout", "soon");
        String layout = CeKitLines.layout("GUI-Size");
        assertThat(List.of(cooldown, layout, CeKitLines.timeLore(3, "en"), CeKitLines.timeLore(1, "de")))
            .containsExactly(
                "Kit Scout: the cooldown \"soon\" is not a list of numbers with d, h, m or s. The kit is imported"
                    + " switched off. Set cooldown and enabled in kits/scout.yml by hand.",
                "GKitz.yml Settings.GUI-Size is edited. The kit menu is laid out in menus/kits.yml. Set it by hand.",
                "GKitz.yml: 3 lines of Display.Lore show the time left of a kit. They are not imported, since the kit"
                    + " button shows it. To match their wording, set gui.kits.kit.cooldown in lang/en.yml.",
                "GKitz.yml: 1 line of Display.Lore shows the time left of a kit. It is not imported, since the kit"
                    + " button shows it. To match its wording, set gui.kits.kit.cooldown in lang/de.yml.");
        List.of(cooldown, layout, CeKitLines.timeLore(3, "en"), CeKitLines.timeLore(1, "de"))
            .forEach(CeKitLinesTest::byHand);

        String unwritten = CeKitLines.unwritten("scout", "Access is denied");
        String dotted = CeKitLines.dotted("Scout");
        assertThat(List.of(unwritten, dotted)).containsExactly(
            "kits/scout.yml could not be written: Access is denied. Fix it and import again.",
            "Kit Scout: a kit name with a dot cannot be read. Rename the kit in GKitz.yml and import again.");
        List.of(unwritten, dotted).forEach(CeKitLinesTest::again);

        List<String> notes = List.of(
            CeKitLines.timeAndCooldown("Scout", "1d", "12h"),
            CeKitLines.noCooldown("Scout"),
            CeKitLines.differs("Scout", "scout"),
            CeKitLines.deleted("Scout", "scout"),
            CeKitLines.lowered("Scout", 4),
            CeKitLines.lowered("Scout", 1),
            CeKitLines.numbered("SCOUT", "scout_2", "scout", "Scout"));
        assertThat(notes).containsExactly(
            "Kit Scout has Time \"1d\" and Cooldown \"12h\". Time is imported.",
            "Kit Scout has no Cooldown, so it is imported without a wait between claims.",
            "kits/scout.yml differs from the kit Scout of GKitz.yml and stays as it is, since the import never"
                + " replaces a kit file. To take the kit of CrazyEnchantments, delete kits/scout.yml and its line in"
                + " received-kits.txt, then run the import once more.",
            "Kit Scout was imported before and kits/scout.yml is gone, so the kit stays deleted. To take it once more,"
                + " remove the line scout.yml from received-kits.txt, then run the import.",
            "Kit Scout: 4 levels are lowered to the MaxPower of their enchantments, since UnSafe-Enchantments is"
                + " false.",
            "Kit Scout: 1 level is lowered to the MaxPower of its enchantment, since UnSafe-Enchantments is false.",
            "Kit SCOUT is imported under the id scout_2, since the id scout belongs to kit Scout.");
        notes.forEach(CeKitLinesTest::note);
    }

    @Test
    void eachLineOfTheKitFilesTheRecordAndTheTextsIsWordForWordAndStandsUnderItsHeading() {
        List<String> again = List.of(
            CeKitLines.unread("scout", "Input length = 1"),
            CeKitLines.unreadRecord("Access is denied"),
            CeKitLines.unwrittenRecord("Disk full.\n"),
            CeKitLines.latin1Text("Scout", "Name"),
            CeKitLines.latin1Text("Scout", "Lore"),
            CeKitLines.latin1Kit("Scout"));
        assertThat(again).containsExactly(
            "kits/scout.yml could not be read: Input length = 1. Fix it and import again.",
            "received-kits.txt could not be read: Access is denied. No kit is imported. Fix it and import again.",
            "received-kits.txt could not be written: Disk full. Fix it and import again.",
            "GKitz.yml of CrazyEnchantments: GKitz.Scout.Display.Name holds letters outside English and GKitz.yml is"
                + " not UTF-8, so it is not imported. Save GKitz.yml as UTF-8, then import again.",
            "GKitz.yml of CrazyEnchantments: GKitz.Scout.Display.Lore holds letters outside English and GKitz.yml is"
                + " not UTF-8, so it is not imported. Save GKitz.yml as UTF-8, then import again.",
            "Kit Scout: Items, Fake-Items or Commands hold letters outside English and GKitz.yml is not UTF-8, so the"
                + " kit is not imported. Save GKitz.yml as UTF-8, then import again.");
        again.forEach(CeKitLinesTest::again);

        String unplain = CeKitLines.unplain("Scout", "Lore", "kit.scout.description", "de");
        assertThat(unplain).isEqualTo("GKitz.yml of CrazyEnchantments: GKitz.Scout.Display.Lore could not be written"
            + " as plain text, so it is not imported. Set kit.scout.description in lang/de.yml by hand.");
        byHand(unplain);
    }

    @Test
    void theImportedLinesCountEachPartAndNameTheTextsThatWereWritten() {
        assertThat(CeKitLines.imported("Scout", "scout", 4, 1, 1, "12h")).isEqualTo(
            "Kit Scout is imported as kits/scout.yml: 4 items, 1 preview item, 1 command, cooldown 12h.");
        assertThat(CeKitLines.imported("Scout", "scout", 1, 0, 2, null)).isEqualTo(
            "Kit Scout is imported as kits/scout.yml: 1 item, 0 preview items, 2 commands, cooldown none.");
        assertThat(CeKitLines.texts("Scout", "en", true, true))
            .isEqualTo("The name and the description of kit Scout are written to lang/en.yml.");
        assertThat(CeKitLines.texts("Scout", "en", true, false))
            .isEqualTo("The name of kit Scout is written to lang/en.yml.");
        assertThat(CeKitLines.texts("Scout", "fr", false, true))
            .isEqualTo("The description of kit Scout is written to lang/fr.yml.");
    }

    @Test
    void aShortQuoteIsTheTextAsWritten() {
        assertThat(CeKitLines.quote("Item:IRON_HELMET")).isEqualTo("Item:IRON_HELMET");
        assertThat(CeKitLines.quote("")).isEmpty();
        assertThat(CeKitLines.quote("x".repeat(CeKitLines.LONGEST))).isEqualTo("x".repeat(60));
    }

    @Test
    void aLongQuoteIsCutToSixtyCharactersWithThreeDots() {
        String quoted = CeKitLines.quote("Lore:" + "a".repeat(80));

        assertThat(quoted).hasSize(60).endsWith("...").startsWith("Lore:aaa");
        assertThat(CeKitLines.quote("Name:one\ntwo")).isEqualTo("Name:one two");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Name:Set by hand", "Lore:Done. Set it", "Name:a, To use it", "Name:x: To hide it",
        "Name:A. To match", "Name:import again", "Name:it has errors", "Name:it could not be read",
        "Name:reimport again soon", "has errors", "could not be read"})
    void aQuoteThatWouldSortALineByItselfIsCutToItsFirstWord(String option) {
        String quoted = CeKitLines.quote(option);

        assertThat(quoted).isEqualTo(option.substring(0, option.indexOf(' ')) + "...");
        notImported(CeKitLines.unknownOption(ENTRY, option));
        notImported(CeKitLines.noItem(new CeKitLines.Entry(option, "scout", "Fake-Items", 1)));
        note(CeKitLines.noCooldown(option));
        byHand(CeKitLines.trim(ENTRY, option));
        again(CeKitLines.dotted(option));
        again(CeKitLines.latin1Text(option, "Name"));
        again(CeKitLines.latin1Kit(option));
        byHand(CeKitLines.unplain(option, "Name", "kit.scout.name", "en"));
        notImported(CeKitLines.empty(option));
        assertThat(CeKitLines.latin1Kit(option)).startsWith("Kit " + quoted + ": Items");
        assertThat(CeKitLines.unplain(option, "Name", "kit.scout.name", "en")).contains("GKitz." + quoted + ".Display");
    }

    @Test
    void aCutThatWouldMakeAWordingIsCutToTheFirstWordToo() {
        String option = "Name:" + "w".repeat(43) + " end. Settlement";

        assertThat(option.substring(0, 57)).endsWith(". Set");
        assertThat(CeLineKind.of(true, option)).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(CeKitLines.quote(option)).isEqualTo("Name:" + "w".repeat(43) + "...");
        notImported(CeKitLines.unknownOption(ENTRY, option));
        notImported(CeKitLines.unparsed("Scout", "commands[0]: is only a slash, set the command after it"));
        assertThat(CeKitLines.unparsed("Scout", "commands[0]: is only a slash, set the command after it"))
            .isEqualTo("Kit Scout could not be written as a kit file: commands[0]:... The kit is not imported.");
        String problem = "items[0].name: is not text MiniMessage reads; write the name with tags such as <red>";
        assertThat(CeKitLines.unparsed("Scout", problem)).isEqualTo("Kit Scout could not be written as a kit file: "
            + problem.substring(0, 57) + "... The kit is not imported.");
        assertThat(CeKitLines.unparsed("Scout", "items: is empty.")).isEqualTo(
            "Kit Scout could not be written as a kit file: items: is empty. The kit is not imported.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Set the cooldown first", "set it to 12h", "Set it by hand", "Set", "set:1"})
    void aProblemThatWouldSortTheUnparsedLineAfterItsColonIsCutToThreeDots(String problem) {
        String line = CeKitLines.unparsed("Scout", problem);

        assertThat(line).isEqualTo("Kit Scout could not be written as a kit file: ... The kit is not imported.");
        notImported(line);
    }

    @Test
    void aProblemThatOnlySortsTheUnparsedLineByItsWholeTextKeepsItsFirstWord() {
        String line = CeKitLines.unparsed("Scout", "To use it, add it");

        assertThat(line).isEqualTo("Kit Scout could not be written as a kit file: To... The kit is not imported.");
        notImported(line);
        notImported(CeKitLines.unparsed("Scout", "To hide"));
        notImported(CeKitLines.unparsed("Scout", "Settings are read"));
        assertThat(CeKitLines.unparsed("Scout", "Settings are read")).contains(": Settings are read. The kit");
    }

    @Test
    void aWriteFailureIsOneLineWithOnePeriodAfterTheMessage() {
        assertThat(CeKitLines.unwritten("scout", "Disk full.\nSecond line\r\n")).isEqualTo(
            "kits/scout.yml could not be written: Disk full. Second line. Fix it and import again.");
        assertThat(CeKitLines.unwritten("scout", "Disk full.")).isEqualTo(
            "kits/scout.yml could not be written: Disk full. Fix it and import again.");
        again(CeKitLines.unwritten("scout", "Set it by hand"));
    }
}
