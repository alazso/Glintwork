package so.alaz.glintwork.definition;

import java.time.Duration;
import java.util.List;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;

/**
 * One entry of {@code triggers} in a definition.
 *
 * @param trigger the id of the trigger
 * @param chance the chance to activate in percent, from 0 to 100
 * @param cooldown the time before the same player can activate it again, zero for none
 * @param onGenerated whether an event Glintwork caused activates it
 * @param defends whether damage Glintwork caused activates it without {@code onGenerated}; the parser sets it for a
 *     {@code damage_taken} entry whose every effect changes the hit or heals the wearer
 * @param options the options of the trigger type
 * @param conditions what must hold, in file order
 * @param effects what happens, in file order
 */
public record TriggerBinding(
    String trigger,
    Scaled chance,
    Duration cooldown,
    boolean onGenerated,
    boolean defends,
    Options options,
    List<TypeUse> conditions,
    List<TypeUse> effects) {

    /** Copies both lists. */
    public TriggerBinding {
        conditions = List.copyOf(conditions);
        effects = List.copyOf(effects);
    }
}
