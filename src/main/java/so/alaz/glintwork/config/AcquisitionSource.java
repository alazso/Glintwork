package so.alaz.glintwork.config;

import java.util.Arrays;
import java.util.Optional;

/** A vanilla source of Glintwork books, as the section {@code acquisition} of {@code config.yml} names it. */
public enum AcquisitionSource {
    /** The enchanting table. */
    ENCHANTING_TABLE("enchanting-table", "Enchanting table"),
    /** Loot chests, chest minecarts and trial chamber vaults. */
    LOOT("loot", "Chests"),
    /** Fishing. */
    FISHING("fishing", "Fishing"),
    /** Librarian trades. */
    TRADES("trades", "Librarian trades");

    private final String id;
    private final String title;

    AcquisitionSource(String id, String title) {
        this.id = id;
        this.title = title;
    }

    /** The key of the source under {@code acquisition} in {@code config.yml}. */
    public String id() {
        return id;
    }

    /** {@code acquisition.<id>}, the path of the source in {@code config.yml}. */
    public String path() {
        return AcquisitionSettings.SECTION + "." + id;
    }

    /** {@code glintwork.player.acquisition.<id>}, the permission the source asks for. */
    public String permission() {
        return "glintwork.player.acquisition." + id;
    }

    /** The name of the source in {@code /glintwork diagnostics}. */
    public String title() {
        return title;
    }

    /** The source whose id is {@code id}, or empty. */
    public static Optional<AcquisitionSource> of(String id) {
        return Arrays.stream(values()).filter(source -> source.id.equals(id)).findFirst();
    }
}
