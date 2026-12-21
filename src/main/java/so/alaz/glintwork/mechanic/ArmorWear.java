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
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@value #ID}: takes {@code amount} durability, before Unbreaking, from one piece the player a hit struck
 * wears, picked at random among those it may wear, through the server's own wear of armor. It wears only a piece of an
 * item group {@code pieces} names that has durability and is not unbreakable, never the item the player glides with.
 * A piece it wears out breaks, as from any wear. The item groups are resolved at each hit, so a reload is seen at the
 * next one. It follows the rules of {@link PvpEffect} for an effect that moves no item, so it also wears a player with
 * a container open and on a hit that would kill.
 */
public final class ArmorWear extends PvpEffect {

    /** The id definition files use. */
    public static final String ID = "armor_wear";

    private final Option<Scaled> amount;
    private final Option<List<String>> pieces;
    private final PvpEffects.Context context;

    private ArmorWear(Option<Scaled> amount, Option<List<String>> pieces, PvpEffects.Context context) {
        super(ID, "Takes durability from one piece the player a hit struck wears, before Unbreaking, as the server"
            + " wears armor; a piece it wears out breaks.", OptionSchema.of(amount, pieces), context.server(), false);
        this.amount = amount;
        this.pieces = pieces;
        this.context = context;
    }

    /** The effect, with the item groups of {@code names} for its option {@code pieces}. */
    static ArmorWear create(Names names, PvpEffects.Context context) {
        return new ArmorWear(Option.optional("amount", OptionTypes.scaled(1, 1000), Scaled.constant(5),
            "The durability it takes, before Unbreaking, rounded to a whole number."),
            Option.optional("pieces", OptionTypes.choices("an item group", names.groups()), List.of(Disarm.ARMOR),
                "The item groups of the pieces it may wear. The item a gliding player glides with is never worn."),
            context);
    }

    @Override
    protected void leftAlone() {
        context.stats().wearLeftAlone();
    }

    @Override
    protected void run(Hit hit) {
        Activation activation = hit.activation();
        LivingEntity victim = hit.victim();
        ItemGroups groups = context.groups().get();
        List<String> named = hit.options().get(pieces);
        if (gone(activation, groups, named)) {
            return;
        }
        PvpServer.Snapshot before = server.snapshot(victim);
        List<PvpServer.Piece> wearable = new ArrayList<>();
        int outside = 0;
        int glided = 0;
        int lasting = 0;
        for (PvpServer.Piece piece : server.pieces(victim)) {
            if (!groups.matches(named, piece.type())) {
                outside++;
            } else if (piece.gliding()) {
                glided++;
            } else if (!piece.wears()) {
                lasting++;
            } else {
                wearable.add(piece);
            }
        }
        if (wearable.isEmpty()) {
            activation.note(nothing(named, outside, glided, lasting));
            context.stats().nothingToWear();
            return;
        }
        PvpServer.Piece piece = wearable.get(context.random().nextInt(wearable.size()));
        int points = (int) Math.round(hit.options().get(amount).at(activation.level()));
        switch (server.wear(victim, piece.slot(), points, before)) {
            case WORN -> context.stats().worn();
            case BROKE -> context.stats().broke();
            case SPARED -> {
                activation.note("Unbreaking or a plugin kept the piece from wearing down.");
                context.stats().spared();
            }
            case CHANGED -> activation.note("The piece changed before it was worn, so it was not.");
        }
    }

    /** The note for a victim who wears no piece it may wear, with the count of each reason that holds. */
    private static String nothing(List<String> named, int outside, int glided, int lasting) {
        List<String> reasons = new ArrayList<>();
        if (outside > 0) {
            reasons.add(outside + " not in the item group" + (named.size() == 1 ? " " : "s ") + String.join(", ",
                named));
        }
        if (glided > 0) {
            reasons.add(glided + " they glide with");
        }
        if (lasting > 0) {
            reasons.add(lasting + " unbreakable or without durability");
        }
        return "The victim wears no piece " + ID + " may wear" + (reasons.isEmpty() ? "" : ": "
            + String.join(", ", reasons)) + ".";
    }
}
