package so.alaz.glintwork.gui;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.bukkit.event.inventory.ClickType;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.TimeLeft;
import so.alaz.glintwork.hook.Refusal;

/**
 * What the button of one kit in the list of kits shows below the description of the kit, and what a click on it
 * does. A right click shows the preview of the kit in every state. A left click claims it, which tells the player
 * why when the claim is refused, except in {@link State#PREVIEW}, where it shows the preview as well.
 *
 * @param state the state of the kit for the viewer
 * @param key the lang key of the lines of the state, a list
 * @param tags the plain values of the lines, by placeholder: the parts of the time left of a wait
 * @param glow whether the item of the kit glints: as the kit file writes it when the kit can be claimed or the
 *     menu shows previews, and never otherwise
 */
public record KitButton(State state, String key, Map<String, String> tags, boolean glow) {

    /** The lang key base of the lines of each state. */
    public static final String LINES = KitsKind.KIT_TEXT;

    /** The state of a kit for a viewer. */
    public enum State {
        /** The viewer can claim the kit now. Its lines are {@code gui.kits.kit.ready}. */
        READY,
        /**
         * The viewer waits for the kit. Its lines are {@code gui.kits.kit.cooldown.<unit>}, with the time left as
         * {@link TimeLeft#tags()} names it.
         */
        COOLDOWN,
        /** The viewer lacks the permission of the kit. Its lines are {@code gui.kits.kit.locked}. */
        LOCKED,
        /**
         * No kit can be claimed now: the waits cannot be kept, kits are switched off, or Glintwork stands by. Its
         * lines are {@code gui.kits.kit.unavailable}.
         */
        UNAVAILABLE,
        /** A left click shows the preview. Its lines are {@code gui.kits.kit.preview-mode}. */
        PREVIEW
    }

    /** Copies the tags. */
    public KitButton {
        tags = Map.copyOf(tags);
    }

    /**
     * The button of {@code kit}.
     *
     * @param previewing whether a left click shows the preview
     * @param claimable whether any kit can be claimed now: kits are switched on and Glintwork does not stand by
     * @param refusal why the {@link KitGate} refuses the kit to the viewer now, or empty
     */
    public static KitButton of(Kit kit, boolean previewing, boolean claimable, Optional<Refusal> refusal) {
        boolean glow = kit.icon().glow();
        if (previewing) {
            return new KitButton(State.PREVIEW, LINES + ".preview-mode", Map.of(), glow);
        }
        if (!claimable) {
            return unavailable();
        }
        if (refusal.isEmpty()) {
            return new KitButton(State.READY, LINES + ".ready", Map.of(), glow);
        }
        String reason = refusal.get().messageKey();
        if (reason.startsWith(KitGate.COOLDOWN)) {
            return new KitButton(State.COOLDOWN, LINES + ".cooldown." + reason.substring(KitGate.COOLDOWN.length()),
                refusal.get().tags(), false);
        }
        if (reason.equals(KitGate.NO_PERMISSION)) {
            return new KitButton(State.LOCKED, LINES + ".locked", Map.of(), false);
        }
        return unavailable();
    }

    /** The lang keys of the lines of every state and unit. */
    public static List<String> keys() {
        return Stream.concat(Stream.of(LINES + ".ready", LINES + ".locked", LINES + ".unavailable",
            LINES + ".preview-mode"), Stream.of(TimeLeft.Unit.values()).map(unit -> LINES + ".cooldown." + unit.key()))
            .toList();
    }

    /** Whether a click of {@code type} claims the kit: a left click, with or without shift, outside preview mode. */
    public boolean claims(ClickType type) {
        return state != State.PREVIEW && (type == ClickType.LEFT || type == ClickType.SHIFT_LEFT);
    }

    private static KitButton unavailable() {
        return new KitButton(State.UNAVAILABLE, LINES + ".unavailable", Map.of(), false);
    }
}
