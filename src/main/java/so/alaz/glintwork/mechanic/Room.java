package so.alaz.glintwork.mechanic;

/** Where an item taken off a player goes in their inventory. */
final class Room {

    /** What {@link #slot} gives when the inventory has no room. */
    static final int NONE = -1;

    private Room() {
    }

    /**
     * The first empty slot of the main inventory, 9 to 35, then the first empty hotbar slot, 0 to 8, other than the
     * one the player holds; {@link #NONE} when there is none.
     */
    static int slot(PvpServer.Storage storage) {
        int size = Math.min(storage.empty().size(), PvpServer.STORAGE);
        for (int slot = PvpServer.HOTBAR; slot < size; slot++) {
            if (storage.empty().get(slot)) {
                return slot;
            }
        }
        for (int slot = 0; slot < Math.min(size, PvpServer.HOTBAR); slot++) {
            if (slot != storage.selected() && storage.empty().get(slot)) {
                return slot;
            }
        }
        return NONE;
    }
}
