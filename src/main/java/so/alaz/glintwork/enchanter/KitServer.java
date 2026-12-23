package so.alaz.glintwork.enchanter;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/**
 * What a kit file is checked against that only the server knows. The plugin fills it from the registries of the
 * server, and each lookup may be asked from the thread that loads files.
 *
 * @param material the item type with an id such as {@code iron_sword}, or empty when the server has no item of
 *     that id
 * @param enchantment whether the server has an enchantment with a key such as {@code minecraft:protection}
 * @param trimMaterial whether the server has a trim material with a key such as {@code copper}
 * @param trimPattern whether the server has a trim pattern with a key such as {@code coast}
 * @param flags the item flag names, in lower case
 * @param item what the server makes of an item written as the give command writes it
 */
public record KitServer(Function<String, Optional<ItemType>> material, Predicate<String> enchantment,
                        Predicate<String> trimMaterial, Predicate<String> trimPattern, Set<String> flags,
                        Function<String, ItemText> item) {

    /**
     * An item type.
     *
     * @param id the id, such as {@code iron_sword}
     * @param stackSize the most of it one inventory slot holds, 1 or more
     * @param durability the damage that breaks it, or 0 for an item that does not wear
     */
    public record ItemType(String id, int stackSize, int durability) {

        /**
         * Checks the numbers.
         *
         * @throws IllegalArgumentException when the stack size is below 1 or the durability below 0
         */
        public ItemType {
            Objects.requireNonNull(id, "id");
            if (stackSize < 1 || durability < 0) {
                throw new IllegalArgumentException(id + " has the stack size " + stackSize + " and the durability "
                    + durability);
            }
        }
    }

    /**
     * What the server made of an item text. Exactly one of {@code type} and {@code problem} is set.
     *
     * @param type the type of the item the text gives, with the stack size and the durability of that very item
     * @param problem why the text gives no item, as it reads after {@code which}, such as
     *     {@code names no item of this server}
     * @param glintwork whether the item the text gives holds Glintwork enchantment data
     */
    public record ItemText(@Nullable ItemType type, @Nullable String problem, boolean glintwork) {

        /**
         * Checks the parts.
         *
         * @throws IllegalArgumentException unless exactly one of {@code type} and {@code problem} is set
         */
        public ItemText {
            if ((type == null) == (problem == null)) {
                throw new IllegalArgumentException("an item text gives an item or a problem");
            }
        }

        /** The answer for a text that gives an item. */
        public static ItemText found(ItemType type, boolean glintwork) {
            return new ItemText(type, null, glintwork);
        }

        /** The answer for a text that gives no item. */
        public static ItemText refused(String problem) {
            return new ItemText(null, problem, false);
        }
    }

    /** Copies the flag names. */
    public KitServer {
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(enchantment, "enchantment");
        Objects.requireNonNull(trimMaterial, "trimMaterial");
        Objects.requireNonNull(trimPattern, "trimPattern");
        Objects.requireNonNull(item, "item");
        flags = Set.copyOf(flags);
    }
}
