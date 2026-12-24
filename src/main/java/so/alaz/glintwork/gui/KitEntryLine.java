package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;

/**
 * One line the preview of a kit shows below an item entry.
 *
 * @param key the lang key of the line
 * @param enchantment the key of the enchantment the line names, or empty for the line of the amount
 * @param vanilla whether {@code enchantment} names a vanilla enchantment
 * @param tags the plain values of the line, by placeholder
 */
public record KitEntryLine(String key, String enchantment, boolean vanilla, Map<String, String> tags) {

    /** Copies the tags. */
    public KitEntryLine {
        tags = Map.copyOf(tags);
    }

    /**
     * The lines of {@code item}: one for each enchantment {@code on} holds, in file order, by its levels: one
     * level, a range, or a range from 0, which may add nothing; then the amount, when it is above one stack.
     *
     * @param on whether an enchantment is switched on
     */
    public static List<KitEntryLine> of(KitItem item, Predicate<KitEnchant> on) {
        List<KitEntryLine> lines = new ArrayList<>();
        for (KitEnchant enchantment : item.enchantments()) {
            if (!on.test(enchantment)) {
                continue;
            }
            String max = Integer.toString(enchantment.max());
            if (enchantment.min() == enchantment.max()) {
                lines.add(line(KitPreviewKind.ENCHANTMENT, enchantment, Map.of("level", max)));
            } else if (enchantment.min() == 0) {
                lines.add(line(KitPreviewKind.ENCHANTMENT_MAYBE, enchantment, Map.of("max", max)));
            } else {
                lines.add(line(KitPreviewKind.ENCHANTMENT_RANGE, enchantment,
                    Map.of("min", Integer.toString(enchantment.min()), "max", max)));
            }
        }
        if (item.amount() > item.stackSize()) {
            lines.add(new KitEntryLine(KitPreviewKind.AMOUNT, "", false,
                Map.of("amount", Integer.toString(item.amount()))));
        }
        return List.copyOf(lines);
    }

    /**
     * Whether the copy of {@code item} in the preview glints for the enchantments the entry names: when {@code on}
     * holds for one of them, as a claim puts only those on. An entry whose enchantments are all switched off does
     * not glint for them.
     *
     * @param on whether an enchantment is switched on
     */
    public static boolean glints(KitItem item, Predicate<KitEnchant> on) {
        return item.enchantments().stream().anyMatch(on);
    }

    private static KitEntryLine line(String key, KitEnchant enchantment, Map<String, String> tags) {
        return new KitEntryLine(key, enchantment.key(), enchantment.vanilla(), tags);
    }
}
