package so.alaz.glintwork.config;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** An item the shop sells besides the books of the categories, in the order the shop shows them. */
public enum ShopItem {
    /** A lost book of one category. Its price is in {@code categories.yml}. */
    LOST_BOOK("lost-book", "lost-books", 0),
    /** Success dust. */
    SUCCESS_DUST("success-dust", "dust", 10),
    /** Destroy dust. */
    DESTROY_DUST("destroy-dust", "dust", 10),
    /** Mystery dust. */
    MYSTERY_DUST("mystery-dust", "dust", 25),
    /** A white scroll. */
    WHITE_SCROLL("white-scroll", "scrolls", 0),
    /** A black scroll. */
    BLACK_SCROLL("black-scroll", "scrolls", 0),
    /** A transmog scroll. */
    TRANSMOG_SCROLL("transmog-scroll", "scrolls", 0),
    /** A slot crystal. */
    SLOT_CRYSTAL("slot-crystal", "crystals", 0),
    /** A protection crystal. */
    PROTECTION_CRYSTAL("protection-crystal", "crystals", 0),
    /** A scrambler. */
    SCRAMBLER("scrambler", "scrambler", 0);

    /** The items whose prices are under {@code shop.items} of {@code config.yml}: every item but the lost book. */
    public static final List<ShopItem> CONFIGURED =
        Arrays.stream(values()).filter(item -> item != LOST_BOOK).toList();

    private final String id;
    private final String group;
    private final int percent;

    ShopItem(String id, String group, int percent) {
        this.id = id;
        this.group = group;
        this.percent = percent;
    }

    /** The name of the item in {@code config.yml} and the language file. */
    public String id() {
        return id;
    }

    /** The shop button that sells the item: the action of {@code menus/shop.yml}. */
    public String group() {
        return group;
    }

    /** The percent of the shipped dust, or 0 for an item that holds no percent. */
    public int percent() {
        return percent;
    }

    /** Whether the item holds a percent, so that {@code config.yml} sets one. */
    public boolean hasPercent() {
        return percent > 0;
    }

    /**
     * Whether the item only acts on the percents of a book, so that it has no use while books have none: the
     * three dusts and the scrambler.
     */
    public boolean needsChances() {
        return this == SUCCESS_DUST || this == DESTROY_DUST || this == MYSTERY_DUST || this == SCRAMBLER;
    }

    /** The item with the id {@code id}, or empty. */
    public static Optional<ShopItem> of(String id) {
        return Arrays.stream(values()).filter(item -> item.id.equals(id)).findFirst();
    }
}
