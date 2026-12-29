package so.alaz.glintwork.editor;

import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * What one entry of {@code triggers} holds for its chance, and whether the editor sets it.
 *
 * @param index the place of the entry in {@code triggers}, counting from 0
 * @param trigger the trigger the entry names, or {@code null} when it names none as a text
 * @param effects the type of each effect of the entry, in its order
 * @param chance the chance the entry holds, or {@code null} when it holds none, which works as
 *     {@link DefinitionChance#ALWAYS}, or one a load would not read
 * @param state whether the editor sets the chance of the entry
 */
public record TriggerChance(int index, @Nullable String trigger, List<String> effects,
                            @Nullable DefinitionChance chance, State state) {

    /** Whether the editor sets the chance of an entry. */
    public enum State {
        /** The editor sets the chance. */
        EDITABLE,
        /** The file writes the chance, or the entry, in a form the editor does not change. */
        FIXED,
        /** The entry takes no chance: an effect of it runs at each activation of its trigger. */
        NONE
    }

    /** Copies the effects. */
    public TriggerChance {
        effects = List.copyOf(effects);
    }

    /** The chance the editor starts from: the one the entry holds, or {@link DefinitionChance#ALWAYS}. */
    public DefinitionChance shown() {
        return chance == null ? DefinitionChance.ALWAYS : chance;
    }

    /** The same entry in the state {@code state}. */
    public TriggerChance in(State state) {
        return new TriggerChance(index, trigger, effects, chance, state);
    }
}
