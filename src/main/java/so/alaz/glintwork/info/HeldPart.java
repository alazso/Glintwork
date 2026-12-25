package so.alaz.glintwork.info;

/** A part of the list of the held item, in the order the list shows the parts. */
public enum HeldPart {
    /** The enchantments the item holds. */
    ON_ITEM("on-item"),
    /** The enchantments the item does not hold that fit it and that nothing on it is in the way of. */
    FITS("fits"),
    /** The enchantments the item does not hold that fit it but cannot share it with one it holds. */
    CONFLICTS("conflicts"),
    /** The enchantments the item does not hold that do not fit it. */
    NO_FIT("no-fit");

    private final String id;

    HeldPart(String id) {
        this.id = id;
    }

    /** The id of the part in the menu file and the language file, such as {@code on-item}. */
    public String id() {
        return id;
    }
}
