package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;

/**
 * The effect {@value #ID}: moves one piece the player a hit struck wears, picked at random among those it may take,
 * into the first empty slot of their main inventory, else of their hotbar, never into the slot in their hand. It
 * takes only a piece of an item group {@code pieces} names, never one with Curse of Binding or the item the player
 * glides with. With no empty slot every piece stays on, so nothing is dropped or lost. The item groups are resolved at
 * each hit, so a reload is seen at the next one. It follows the rules of {@link PvpEffect} for an effect that moves
 * items.
 */
public final class Disarm extends PvpEffect {

    /** The id definition files use. */
    public static final String ID = "disarm";
    /** The item group whose pieces it takes unless {@code pieces} says otherwise. */
    static final String ARMOR = "armor";

    private final Option<List<String>> pieces;
    private final PvpEffects.Context context;

    private Disarm(Option<List<String>> pieces, PvpEffects.Context context) {
        super(ID, "Moves one piece the player a hit struck wears into a free slot of their inventory, never into the"
            + " hand; with no free slot every piece stays on.", OptionSchema.of(pieces), context.server(), true);
        this.pieces = pieces;
        this.context = context;
    }

    /** The effect, with the item groups of {@code names} for its option {@code pieces}. */
    static Disarm create(Names names, PvpEffects.Context context) {
        return new Disarm(Option.optional("pieces", OptionTypes.choices("an item group", names.groups()),
            List.of(ARMOR), "The item groups of the pieces it may take. A piece with Curse of Binding and the item a"
                + " gliding player glides with are never taken."), context);
    }

    @Override
    protected void leftAlone() {
        context.stats().disarmLeftAlone();
    }

    @Override
    protected void run(Hit hit) {
        Activation activation = hit.activation();
        LivingEntity victim = hit.victim();
        ItemGroups groups = context.groups().get();
        List<String> named = hit.options().get(pieces);
        for (String name : named) {
            if (!groups.ids().contains(name)) {
                activation.note("The item group " + name + " no longer exists, so nothing changed.");
                return;
            }
        }
        PvpServer.Snapshot before = server.snapshot(victim);
        List<PvpServer.Piece> takeable = new ArrayList<>();
        int outside = 0;
        int glided = 0;
        int bound = 0;
        for (PvpServer.Piece piece : server.pieces(victim)) {
            if (!groups.matches(named, piece.type())) {
                outside++;
            } else if (piece.gliding()) {
                glided++;
            } else if (piece.bound()) {
                bound++;
            } else {
                takeable.add(piece);
            }
        }
        if (takeable.isEmpty()) {
            activation.note(nothing(named, outside, glided, bound));
            context.stats().nothingToTake();
            return;
        }
        int to = Room.slot(server.storage(victim));
        if (to == Room.NONE) {
            activation.note("The victim has no free slot outside the hand, so the armor stayed on.");
            context.stats().leftOn();
            return;
        }
        PvpServer.Piece piece = takeable.get(context.random().nextInt(takeable.size()));
        if (!server.move(victim, piece.slot(), to, before)) {
            activation.note("The piece or the free slot changed before the move, so nothing moved.");
            return;
        }
        context.stats().moved();
    }

    /** The note for a victim who wears no piece it may take, with the count of each reason that holds. */
    private static String nothing(List<String> named, int outside, int glided, int bound) {
        List<String> reasons = new ArrayList<>();
        if (outside > 0) {
            reasons.add(outside + " not in the item group" + (named.size() == 1 ? " " : "s ") + String.join(", ",
                named));
        }
        if (glided > 0) {
            reasons.add(glided + " they glide with");
        }
        if (bound > 0) {
            reasons.add(bound + " with Curse of Binding");
        }
        return "The victim wears no piece " + ID + " may take" + (reasons.isEmpty() ? "" : ": "
            + String.join(", ", reasons)) + ".";
    }
}
