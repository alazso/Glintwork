package so.alaz.glintwork.drop;

import java.util.List;
import java.util.Set;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.CatchBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Types;

/**
 * Registers the catch effect. It changes the item a reel caught from the water before the server adds it to the
 * world, so it runs when the fish trigger fires. It only asks through the {@link CatchBox} of the activation; the
 * trigger grows the item after every enchantment ran. It spawns no item and does not touch the inventory, the
 * experience of the catch or the rod, so it takes nothing from the budget of the activation.
 */
public final class CatchEffects {

    /** The id of the effect that makes a caught item come up as two. */
    public static final String DOUBLE = "double_catch";

    private CatchEffects() {
    }

    /**
     * Registers {@code double_catch} in {@code types}.
     *
     * @param names gives the item ids its option {@code items} may name
     */
    public static void register(EngineTypes types, Names names) {
        Option<List<String>> items = Option.required("items", OptionTypes.choices("an item", names.items()),
            "The items that may come up as two, such as cod.");
        types.effects().register(Types.eventEffect(DOUBLE, "Makes the item a reel caught from the water come up as"
                + " two when its type is listed under items, it carries no name, enchantments or other data, and it is"
                + " not a full stack. The second item is part of the caught item, so the experience of the catch stays"
                + " as it is and a reel that a plugin cancels brings up neither.", OptionSchema.of(items),
            Set.of(BuiltInTriggers.FISH), (activation, options) -> {
                CatchBox box = activation.get(Keys.CATCH).orElse(null);
                if (box == null) {
                    activation.unchanged("Only a catch from the water comes up as two, and this reel brought up"
                        + " none.");
                    return;
                }
                String caught = "The caught " + box.type();
                if (!options.get(items).contains(box.type())) {
                    activation.unchanged(caught + " is not one of the items of " + DOUBLE + ".");
                    return;
                }
                if (!box.plain()) {
                    activation.unchanged(caught + " carries a name, enchantments or other data, so it does not come"
                        + " up as two.");
                    return;
                }
                if (box.full()) {
                    activation.unchanged(caught + " is a full stack already.");
                    return;
                }
                if (box.asked()) {
                    activation.unchanged("Another enchantment already makes this catch come up as two.");
                    return;
                }
                box.ask();
                activation.note(caught + " comes up as " + box.doubled() + ", unless a plugin cancels the reel.");
            }));
    }
}
