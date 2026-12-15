package so.alaz.glintwork.item;

import org.bukkit.event.block.Action;

/** Decides whether a click with a lost book in the hand opens it. A mystery dust opens on the same clicks. */
public final class LostBookClick {

    private LostBookClick() {
    }

    /**
     * Whether a click with a lost book opens it. A right click in the air does, and so does a right click on a
     * block unless the block gets the click: one that answers a click, whose use is not denied, clicked by a
     * player who does not sneak. No click whose item use is denied opens, and no left click does.
     *
     * @param itemDenied whether the use of the item is denied
     * @param blockDenied whether the use of the clicked block is denied
     * @param sneaking whether the player sneaks
     * @param interactable whether the clicked block answers a click
     */
    public static boolean opens(Action action, boolean itemDenied, boolean blockDenied, boolean sneaking,
                                boolean interactable) {
        if (itemDenied) {
            return false;
        }
        return action == Action.RIGHT_CLICK_AIR
            || action == Action.RIGHT_CLICK_BLOCK && (blockDenied || sneaking || !interactable);
    }
}
