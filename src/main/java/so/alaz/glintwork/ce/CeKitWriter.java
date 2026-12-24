package so.alaz.glintwork.ce;

import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;

/**
 * Writes a kit as the text of a kit file: a header comment, then the keys in the order of a kit file, each only when
 * it differs from its default. The text parses back to the same kit.
 */
final class CeKitWriter {

    private static final String DEFAULT_ICON = "chest";
    private static final String ITEM = "  - ";
    private static final String KEY = "    ";
    private static final String LINE = "      - ";

    private CeKitWriter() {
    }

    /**
     * The text of the kit file of {@code kit}.
     *
     * @param name the name of the kit in {@code GKitz.yml}, which the header names on one line
     */
    static String write(String name, Kit kit) {
        StringBuilder text = new StringBuilder();
        text.append("# The kit ").append(oneLine(name)).append(" of the GKitz.yml of CrazyEnchantments, as the import")
            .append(" wrote it.\n# The import never replaces this file.\n");
        if (kit.items().stream().anyMatch(KitItem::bypassPolicy)) {
            text.append("# An item with bypass-policy: true gives its enchantments as written, past the rules of")
                .append(" Glintwork such as\n# the highest level of an enchantment. To make an item follow those")
                .append(" rules, delete its bypass-policy line:\n# /glintwork validate then names each enchantment")
                .append(" that breaks one.\n");
        }
        text.append("config-version: 1\n");
        if (!kit.enabled()) {
            text.append("enabled: false\n");
        }
        if (kit.order() != 0) {
            text.append("order: ").append(kit.order()).append('\n');
        }
        String cooldown = cooldown(kit.cooldown());
        if (cooldown != null) {
            text.append("cooldown: ").append(cooldown).append('\n');
        }
        if (kit.autoEquip()) {
            text.append("auto-equip: true\n");
        }
        icon(text, kit.icon());
        items(text, "items", kit.items());
        items(text, "preview-items", kit.previewItems());
        if (!kit.commands().isEmpty()) {
            text.append("commands:\n");
            kit.commands().forEach(command -> text.append("  - ").append(LangEdit.quoted(command)).append('\n'));
        }
        return text.toString();
    }

    /** The cooldown {@code cooldown} as one number and the largest of d, h, m and s it is a whole number of. */
    static @Nullable String cooldown(Duration cooldown) {
        long seconds = cooldown.toSeconds();
        if (seconds <= 0) {
            return null;
        }
        if (seconds % Duration.ofDays(1).toSeconds() == 0) {
            return seconds / Duration.ofDays(1).toSeconds() + "d";
        }
        if (seconds % Duration.ofHours(1).toSeconds() == 0) {
            return seconds / Duration.ofHours(1).toSeconds() + "h";
        }
        return seconds % Duration.ofMinutes(1).toSeconds() == 0 ? seconds / Duration.ofMinutes(1).toSeconds() + "m"
            : seconds + "s";
    }

    private static void icon(StringBuilder text, Kit.Icon icon) {
        if (icon.material().equals(DEFAULT_ICON) && !icon.glow() && icon.itemModel() == null
            && icon.customModelData().isEmpty()) {
            return;
        }
        text.append("icon:\n  material: ").append(icon.material()).append('\n');
        if (icon.glow()) {
            text.append("  glow: true\n");
        }
        if (icon.itemModel() != null) {
            text.append("  item-model: ").append(LangEdit.quoted(icon.itemModel())).append('\n');
        }
        if (!icon.customModelData().isEmpty()) {
            text.append("  custom-model-data: ").append(numbers(icon.customModelData())).append('\n');
        }
    }

    private static void items(StringBuilder text, String key, List<KitItem> items) {
        if (items.isEmpty()) {
            return;
        }
        text.append(key).append(":\n");
        for (KitItem item : items) {
            if (item.item() != null) {
                text.append(ITEM).append("item: ").append(LangEdit.quoted(item.item())).append('\n');
            } else {
                text.append(ITEM).append("material: ").append(item.material()).append('\n');
            }
            if (item.amount() != 1) {
                text.append(KEY).append("amount: ").append(item.amount()).append('\n');
            }
            if (item.name() != null) {
                text.append(KEY).append("name: ").append(LangEdit.quoted(item.name())).append('\n');
            }
            if (!item.lore().isEmpty()) {
                text.append(KEY).append("lore:\n");
                item.lore().forEach(line -> text.append(LINE).append(LangEdit.quoted(line)).append('\n'));
            }
            if (!item.enchantments().isEmpty()) {
                text.append(KEY).append("enchantments:\n");
                for (KitEnchant enchant : item.enchantments()) {
                    text.append(KEY).append("  ").append(enchant.key()).append(": ").append(enchant.min()
                        == enchant.max() ? String.valueOf(enchant.min())
                        : "{min: " + enchant.min() + ", max: " + enchant.max() + "}").append('\n');
                }
            }
            rest(text, item);
        }
    }

    /** The keys of {@code item} from {@code flags} on. */
    private static void rest(StringBuilder text, KitItem item) {
        if (!item.flags().isEmpty()) {
            text.append(KEY).append("flags: [").append(String.join(", ", item.flags())).append("]\n");
        }
        KitItem.Trim trim = item.trim();
        if (trim != null) {
            text.append(KEY).append("trim: {material: ").append(trim.material()).append(", pattern: ")
                .append(trim.pattern()).append("}\n");
        }
        if (item.itemModel() != null) {
            text.append(KEY).append("item-model: ").append(LangEdit.quoted(item.itemModel())).append('\n');
        }
        if (!item.customModelData().isEmpty()) {
            text.append(KEY).append("custom-model-data: ").append(numbers(item.customModelData())).append('\n');
        }
        KitItem.Head head = item.head();
        if (head != null) {
            text.append(KEY).append("head:\n");
            if (head.texture() != null) {
                text.append(KEY).append("  texture: ").append(LangEdit.quoted(head.texture())).append('\n');
            }
            if (head.url() != null) {
                text.append(KEY).append("  url: ").append(LangEdit.quoted(head.url())).append('\n');
            }
        }
        if (item.unbreakable()) {
            text.append(KEY).append("unbreakable: true\n");
        }
        if (item.damage() != 0) {
            text.append(KEY).append("damage: ").append(item.damage()).append('\n');
        }
        if (item.bypassPolicy()) {
            text.append(KEY).append("bypass-policy: true\n");
        }
    }

    /** {@code numbers} as a flow list, a whole number without a fraction. */
    private static String numbers(List<Float> numbers) {
        StringBuilder text = new StringBuilder("[");
        for (float number : numbers) {
            if (text.length() > 1) {
                text.append(", ");
            }
            text.append(number == Math.rint(number) && Math.abs(number) < 1.0e7f ? String.valueOf((long) number)
                : String.valueOf(number));
        }
        return text.append(']').toString();
    }

    /** {@code text} with each character that would end or break a comment line as a space. */
    private static String oneLine(String text) {
        StringBuilder line = new StringBuilder();
        text.codePoints().forEach(point -> line.appendCodePoint(printable(point) ? point : ' '));
        return line.toString();
    }

    /** Whether YAML takes {@code point} inside a comment line. */
    private static boolean printable(int point) {
        if (point == 0x2028 || point == 0x2029 || point == 0xFEFF) {
            return false;
        }
        return point >= 0x20 && point <= 0x7E || point >= 0xA0 && point <= 0xD7FF
            || point >= 0xE000 && point <= 0xFFFD || point >= 0x10000 && point <= 0x10FFFF;
    }
}
