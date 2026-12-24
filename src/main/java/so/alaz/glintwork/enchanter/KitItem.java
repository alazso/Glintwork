package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.Nullable;

/**
 * One item entry of a kit file. Immutable.
 *
 * @param material the id of the item type, such as {@code iron_helmet}; for an entry with {@code item}, the type
 *     the server read from that text
 * @param item the item as the give command writes it, or {@code null} for an entry with {@code material}
 * @param stackSize the most of this item one inventory slot holds, 1 or more
 * @param amount how many are given, 1 to {@link #MOST}
 * @param name the name as MiniMessage text, or {@code null}
 * @param lore the lore lines as MiniMessage text
 * @param enchantments the enchantments, in file order
 * @param flags the item flag names, in lower case
 * @param trim the armor trim, or {@code null}
 * @param itemModel the item model as {@code namespace:key}, or {@code null}
 * @param customModelData the floats of the custom model data
 * @param head the skin of a player head, or {@code null}
 * @param unbreakable whether the item never wears
 * @param damage the durability the item has lost, 0 or more
 * @param bypassPolicy whether the Glintwork enchantments are given as written, past the enchantment policy
 */
public record KitItem(String material, @Nullable String item, int stackSize, int amount, @Nullable String name,
                      List<String> lore, List<KitEnchant> enchantments, List<String> flags, @Nullable Trim trim,
                      @Nullable String itemModel, List<Float> customModelData, @Nullable Head head,
                      boolean unbreakable, int damage, boolean bypassPolicy) {

    /** The highest amount of one entry: 36 stacks of 64. */
    public static final int MOST = 2304;

    /**
     * The keys of an armor trim, each as the file writes it in lower case.
     *
     * @param material the key of the trim material, such as {@code copper}
     * @param pattern the key of the trim pattern, such as {@code coast}
     */
    public record Trim(String material, String pattern) {
    }

    /**
     * The skin of a player head. Exactly one part is set.
     *
     * @param texture the texture value of a skin, or {@code null}
     * @param url the address of a skin, or {@code null}
     */
    public record Head(@Nullable String texture, @Nullable String url) {
    }

    /** The armor pieces a claim can put on the player, by the ending of the item id. */
    public enum Armor {
        /** An item whose id ends in {@code _helmet}. */
        HELMET(39),
        /** An item whose id ends in {@code _chestplate}. */
        CHESTPLATE(38),
        /** An item whose id ends in {@code _leggings}. */
        LEGGINGS(37),
        /** An item whose id ends in {@code _boots}. */
        BOOTS(36);

        private final int slot;

        Armor(int slot) {
            this.slot = slot;
        }

        /** The slot of the inventory of a player that wears this piece. */
        public int slot() {
            return slot;
        }

        /** The piece the item type {@code material} is, or empty for any other item. */
        public static Optional<Armor> of(String material) {
            for (Armor armor : values()) {
                if (material.endsWith("_" + armor.name().toLowerCase(Locale.ROOT))) {
                    return Optional.of(armor);
                }
            }
            return Optional.empty();
        }
    }

    /** Copies the lists. */
    public KitItem {
        Objects.requireNonNull(material, "material");
        lore = List.copyOf(lore);
        enchantments = List.copyOf(enchantments);
        flags = List.copyOf(flags);
        customModelData = List.copyOf(customModelData);
    }

    /** The inventory slots the amount fills when no stack of it is there yet. */
    public int stacks() {
        return (amount + stackSize - 1) / stackSize;
    }

    /**
     * The size of each stack a claim gives for this entry, in the order they are given: stacks of
     * {@link #stackSize()}, then one of what is left. As many as {@link #stacks()}, and together {@link #amount()}.
     */
    public List<Integer> amounts() {
        List<Integer> amounts = new ArrayList<>();
        for (int left = amount; left > 0; left -= stackSize) {
            amounts.add(Math.min(left, stackSize));
        }
        return List.copyOf(amounts);
    }

    /** The armor piece this entry is when a claim may put it on: a single helmet, chestplate, leggings or boots. */
    public Optional<Armor> armor() {
        return amount == 1 ? Armor.of(material) : Optional.empty();
    }
}
