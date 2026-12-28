package so.alaz.glintwork.api;

import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.EquipmentSlot;

/**
 * One enchantment as the files in effect define it, read at one moment. Its name and description are the exception:
 * they come from the language file in effect when they are called. Implemented by Glintwork.
 */
public interface EnchantmentInfo {

    /** The id, such as {@code lifesteal}. */
    String id();

    /** Whether its file has {@code enabled: true}. */
    boolean enabled();

    /** The highest level of its file. */
    int maxLevel();

    /**
     * Its name in the language file of the server as it is now, or its id when the file has none. Rendered on each
     * call; any thread.
     */
    Component name();

    /**
     * What it does, from the language file of the server as it is now, or an empty component when the file says
     * nothing. Rendered on each call; any thread.
     */
    Component description();

    /** The item groups of {@code groups.yml} whose items it goes on. */
    Set<String> groups();

    /**
     * The slots it counts in. Empty means the slot the item is worn or held in by itself, such as HEAD for a helmet
     * and HAND for a sword.
     */
    Set<EquipmentSlot> slots();

    /** Its categories, such as {@code legendary}. */
    Set<String> categories();

    /** The ids it cannot share an item with, whichever of the two files lists the conflict. */
    Set<String> conflicts();
}
