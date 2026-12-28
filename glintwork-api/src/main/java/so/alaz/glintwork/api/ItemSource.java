package so.alaz.glintwork.api;

/** Where the enchantments of an item were read from. */
public enum ItemSource {
    /** The item holds nothing Glintwork reads. */
    NONE,
    /** Glintwork's own data. */
    GLINTWORK,
    /**
     * The data of another enchantment plugin, CrazyEnchantments, which Glintwork reads in place. The first change
     * Glintwork makes to the item writes it as Glintwork data.
     */
    FOREIGN,
    /** Glintwork data of a newer version, which this version does not read and never changes; nothing is listed. */
    NEWER
}
