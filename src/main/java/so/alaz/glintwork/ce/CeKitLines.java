package so.alaz.glintwork.ce;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The report lines of the import of the kits of CrazyEnchantments. Each line sorts under its heading of the report
 * by its wording, as {@link CeLineKind} reads it, and a text of a file in a line is quoted with
 * {@link #quote(String)}, so that it never moves the line to another heading.
 */
final class CeKitLines {

    /** The most characters a quoted text keeps. */
    static final int LONGEST = 60;

    private static final String CUT = "...";
    private static final Pattern BREAKS = Pattern.compile("\\R");

    private CeKitLines() {
    }

    /**
     * Where an item string stands in {@code GKitz.yml}.
     *
     * @param kit the name of the kit in {@code GKitz.yml}
     * @param id the id of the kit file
     * @param list the list of the item string, {@code Items} or {@code Fake-Items}
     * @param line the line of the item string in its list, counted from 1
     */
    record Entry(String kit, String id, String list, int line) {
    }

    /**
     * {@code text} as a line quotes it: on one line, cut to {@link #LONGEST} characters with three dots at the end,
     * and cut after its first word when it would sort the line under another heading by itself.
     */
    static String quote(String text) {
        // The space stands for the text a line puts in front of a kit name, so that " has errors" is found too.
        return quote(" ", text);
    }

    /**
     * {@code text} as {@link #quote(String)} gives it for a line that puts {@code before} right in front of it: cut
     * after its first word when it would sort the line under another heading together with {@code before}, and to
     * three dots alone when its first word would.
     */
    private static String quote(String before, String text) {
        String flat = BREAKS.matcher(text).replaceAll(" ");
        String shown = flat.length() > LONGEST ? flat.substring(0, LONGEST - CUT.length()) + CUT : flat;
        if (neutral(before + shown)) {
            return shown;
        }
        int space = shown.indexOf(' ');
        String word = space < 0 ? CUT : shown.substring(0, space) + CUT;
        return neutral(before + word) ? word : CUT;
    }

    /** Whether {@code text} sorts a line under no heading but the one of its wording. */
    private static boolean neutral(String text) {
        return !CeLineKind.open(text) && CeLineKind.of(false, text) == CeLineKind.NOTE;
    }

    /** {@code text} on one line, without the whitespace at its ends, with a period at its end. */
    private static String sentence(String text) {
        String flat = BREAKS.matcher(text.strip()).replaceAll(" ");
        return flat.endsWith(".") ? flat : flat + ".";
    }

    private static String at(Entry entry) {
        return "Kit " + quote(entry.kit()) + ", " + entry.list() + " line " + entry.line();
    }

    private static String option(Entry entry, String option) {
        return at(entry) + ": \"" + quote(option) + "\"";
    }

    private static String file(Entry entry) {
        return file(entry.id());
    }

    private static String file(String id) {
        return "kits/" + id + ".yml";
    }

    private static String plural(int count, String one, String more) {
        return count + " " + (count == 1 ? one : more);
    }

    /** The option names nothing the import knows. */
    static String unknownOption(Entry entry, String option) {
        return option(entry, option) + " names no option, enchantment or item flag. The option is left out.";
    }

    /** The {@code Item} option names no material of the server, so the item is left out. */
    static String unknownItem(Entry entry, String option) {
        return option(entry, option) + " is no item of this server. The line is left out.";
    }

    /** The item string has no {@code Item} option with a material. */
    static String noItem(Entry entry) {
        return at(entry) + " names no item. The line is left out.";
    }

    /** The word after the material is no potion type or colour that the item takes. */
    static String noVariant(Entry entry, String option) {
        return option(entry, option) + " names no potion type and no colour that this item can take. The item is"
            + " imported without it.";
    }

    /** The amount is no whole number from 1 to 2304, so it is 1. */
    static String amount(Entry entry, String option) {
        return option(entry, option) + " is no whole number from 1 to 2304. The amount is 1.";
    }

    /** The damage is no damage the item takes. */
    static String damage(Entry entry, String option) {
        return option(entry, option) + " is no damage this item can take. The damage is left out.";
    }

    /** The level of an enchantment is no level or range of levels a kit file takes. */
    static String level(Entry entry, String option) {
        return option(entry, option) + " is no level and no range of levels from 0 to 255. The enchantment is left"
            + " out.";
    }

    /** The item model is not written as a namespace and a key joined by an exclamation mark. */
    static String model(Entry entry, String option) {
        return option(entry, option) + " is not written as namespace!key. The model is left out.";
    }

    /** A trim option, which is not imported. */
    static String trim(Entry entry, String option) {
        return at(entry) + ": the trim \"" + quote(option) + "\" is not imported. To use it, add trim to the item in "
            + file(entry) + " by hand.";
    }

    /** The head is of a player name, so it is left plain. */
    static String playerName(Entry entry, String option) {
        return option(entry, option) + " is a player name, and a kit head takes a texture. The head is left plain.";
    }

    /** A head texture, which is not imported. */
    static String texture(Entry entry, String option) {
        return at(entry) + ": the head texture \"" + quote(option) + "\" is not imported. To use it, add a head with"
            + " that texture to the item in " + file(entry) + " by hand.";
    }

    /** A banner pattern, which is not imported. */
    static String banner(Entry entry, String option) {
        return at(entry) + ": the banner pattern \"" + quote(option) + "\" is not imported. To use it, write the banner"
            + " with the item key in " + file(entry) + " by hand.";
    }

    /** A name or lore with a code that has no tag, imported without its colours. */
    static String colours(Entry entry, String option) {
        return at(entry) + ": the text of \"" + quote(option) + "\" could not be turned into tags. It is imported"
            + " without its colours.";
    }

    /** A name or lore of an item that is given, with a placeholder that a kit item shows as written. */
    static String placeholder(Entry entry, String option) {
        return at(entry) + ": the text of \"" + quote(option) + "\" holds a placeholder, which a kit item shows as"
            + " written.";
    }

    /** An {@code Unbreakable-Item} value that is neither true nor false. */
    static String unbreakable(Entry entry, String option) {
        return option(entry, option) + " is neither true nor false. The item is imported breakable.";
    }

    /** The option names the enchantment {@code id}, which has no file in the enchantments folder. */
    static String noFile(Entry entry, String option, String id) {
        return option(entry, option) + " names " + id + ", which has no file in the enchantments folder. The option"
            + " is left out.";
    }

    /** The option names the enchantment {@code id}, whose key the {@code Enchantments.yml} of the server lacks. */
    static String unregistered(Entry entry, String option, String id) {
        return option(entry, option) + " names " + id + ", which the Enchantments.yml of CrazyEnchantments does not"
            + " hold. The option is left out.";
    }

    /** The option names the enchantment {@code id} only without its hyphens. */
    static String hyphenated(Entry entry, String option, String id) {
        return option(entry, option) + " is not the name of an enchantment. The option is left out. To use " + id
            + ", add it to the item in " + file(entry) + " by hand.";
    }

    /** The option is an old name of the vanilla enchantment {@code key}. */
    static String oldName(Entry entry, String option, String key) {
        return option(entry, option) + " is an old name of " + key + " and is not imported. To use it, add " + key
            + " to the item in " + file(entry) + " by hand.";
    }

    /** {@code Display.Item} names no material of the server, so the icon is a chest. */
    static String icon(String kit, String value) {
        return "Kit " + quote(kit) + ": Display.Item \"" + quote(value) + "\" is no item of this server. The kit is"
            + " imported with a chest as its icon.";
    }

    /** The kit has nothing to give. */
    static String empty(String kit) {
        return "Kit " + quote(kit) + " has no item and no command that could be imported. The kit is not imported.";
    }

    /** The kit file of the kit does not load, with the first problem of the file. */
    static String unparsed(String kit, String problem) {
        return "Kit " + quote(kit) + " could not be written as a kit file: " + sentence(quote(": ", problem.strip()))
            + " The kit is not imported.";
    }

    /** The cooldown is not a list of numbers with a unit, so the kit is switched off. */
    static String cooldown(String kit, String id, String value) {
        return "Kit " + quote(kit) + ": the cooldown \"" + quote(value) + "\" is not a list of numbers with d, h, m or"
            + " s. The kit is imported switched off. Set cooldown and enabled in " + file(id) + " by hand.";
    }

    /** An edited key of {@code Settings} of {@code GKitz.yml}. */
    static String layout(String key) {
        return "GKitz.yml Settings." + quote(key) + " is edited. The kit menu is laid out in menus/kits.yml. Set it by"
            + " hand.";
    }

    /** {@code count} lines of {@code Display.Lore} that show the time left, which the kit button shows. */
    static String timeLore(int count, String code) {
        boolean one = count == 1;
        return "GKitz.yml: " + plural(count, "line", "lines") + " of Display.Lore " + (one ? "shows" : "show")
            + " the time left of a kit. " + (one ? "It is" : "They are") + " not imported, since the kit button shows"
            + " it. To match " + (one ? "its" : "their") + " wording, set gui.kits.kit.cooldown in lang/" + code
            + ".yml.";
    }

    /** The kit file could not be written, with the message of the failure. */
    static String unwritten(String id, String message) {
        return file(id) + " could not be written: " + sentence(message) + " Fix it and import again.";
    }

    /** The kit file could not be read, with the message of the failure. */
    static String unread(String id, String message) {
        return file(id) + " could not be read: " + sentence(message) + " Fix it and import again.";
    }

    /** The record of the kit files the server received could not be read, so that no kit is imported. */
    static String unreadRecord(String message) {
        return "received-kits.txt could not be read: " + sentence(message) + " No kit is imported. Fix it and import"
            + " again.";
    }

    /** The record of the kit files the server received could not be written. */
    static String unwrittenRecord(String message) {
        return "received-kits.txt could not be written: " + sentence(message) + " Fix it and import again.";
    }

    /**
     * The edited name or description of a kit holds letters outside ASCII in a file that is not UTF-8.
     *
     * @param leaf {@code Name} or {@code Lore}
     */
    static String latin1Text(String kit, String leaf) {
        return "GKitz.yml of CrazyEnchantments: GKitz." + quote(kit) + ".Display." + leaf + " holds letters outside"
            + " English and GKitz.yml is not UTF-8, so it is not imported. Save GKitz.yml as UTF-8, then import again.";
    }

    /** The item strings or commands of a kit hold letters outside ASCII in a file that is not UTF-8. */
    static String latin1Kit(String kit) {
        return "Kit " + quote(kit) + ": Items, Fake-Items or Commands hold letters outside English and GKitz.yml is"
            + " not UTF-8, so the kit is not imported. Save GKitz.yml as UTF-8, then import again.";
    }

    /**
     * The edited name or description of a kit could not be written as plain text.
     *
     * @param leaf {@code Name} or {@code Lore}
     * @param key the key of the text in the language file
     */
    static String unplain(String kit, String leaf, String key, String code) {
        return "GKitz.yml of CrazyEnchantments: GKitz." + quote(kit) + ".Display." + leaf + " could not be written as"
            + " plain text, so it is not imported. Set " + key + " in lang/" + code + ".yml by hand.";
    }

    /** The kit name holds a dot. */
    static String dotted(String kit) {
        return "Kit " + quote(kit) + ": a kit name with a dot cannot be read. Rename the kit in GKitz.yml and import"
            + " again.";
    }

    /** The kit has both {@code Time} and {@code Cooldown}. */
    static String timeAndCooldown(String kit, String time, String cooldown) {
        return "Kit " + quote(kit) + " has Time \"" + quote(time) + "\" and Cooldown \"" + quote(cooldown) + "\". Time"
            + " is imported.";
    }

    /** The kit has no cooldown. */
    static String noCooldown(String kit) {
        return "Kit " + quote(kit) + " has no Cooldown, so it is imported without a wait between claims.";
    }

    /** The kit file exists and differs from the kit. */
    static String differs(String kit, String id) {
        return file(id) + " differs from the kit " + quote(kit) + " of GKitz.yml and stays as it is, since the import"
            + " never replaces a kit file. To take the kit of CrazyEnchantments, delete " + file(id) + " and its line"
            + " in received-kits.txt, then run the import once more.";
    }

    /** The kit was imported before and its file was deleted since. */
    static String deleted(String kit, String id) {
        return "Kit " + quote(kit) + " was imported before and " + file(id) + " is gone, so the kit stays deleted. To"
            + " take it once more, remove the line " + id + ".yml from received-kits.txt, then run the import.";
    }

    /** {@code count} levels are lowered to the highest level of their enchantments. */
    static String lowered(String kit, int count) {
        boolean one = count == 1;
        return "Kit " + quote(kit) + ": " + plural(count, "level", "levels") + (one ? " is" : " are") + " lowered to"
            + " the MaxPower of " + (one ? "its enchantment" : "their enchantments") + ", since UnSafe-Enchantments"
            + " is false.";
    }

    /** The kit takes the id {@code id}, since {@code base} is the id of the kit {@code other}. */
    static String numbered(String kit, String id, String base, String other) {
        return "Kit " + quote(kit) + " is imported under the id " + id + ", since the id " + base + " belongs to kit "
            + quote(other) + ".";
    }

    /**
     * The kit is written as a kit file.
     *
     * @param cooldown the cooldown as the kit file writes it, or {@code null} for none
     */
    static String imported(String kit, String id, int items, int previews, int commands, @Nullable String cooldown) {
        return "Kit " + quote(kit) + " is imported as " + file(id) + ": " + plural(items, "item", "items") + ", "
            + plural(previews, "preview item", "preview items") + ", " + plural(commands, "command", "commands")
            + ", cooldown " + (cooldown == null ? "none" : cooldown) + ".";
    }

    /** The name, the description or both of the kit are written to a language file. */
    static String texts(String kit, String code, boolean name, boolean description) {
        String texts = name && description ? "The name and the description" : name ? "The name" : "The description";
        return texts + " of kit " + quote(kit) + (name && description ? " are" : " is") + " written to lang/" + code
            + ".yml.";
    }
}
