package so.alaz.glintwork.item;

import org.bukkit.persistence.PersistentDataContainer;

/** The item data of another plugin that Glintwork keeps in step with its own. */
public interface ForeignFormat {

    /** Removes everything of this format that describes the state of an item. */
    void clear(PersistentDataContainer data);
}
