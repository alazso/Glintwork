package so.alaz.glintwork.engine;

import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Picks the entity an effect acts on. */
public interface Target extends EngineType {

    /** The entity for {@code activation}, or {@code null} when this activation has none of this kind. */
    @Nullable LivingEntity resolve(Activation activation);

    /**
     * The entity type of the entity for {@code activation} as its trigger carried it, such as {@code zombie}, or
     * {@code null} when the trigger carried none. A trigger may carry the type of an entity {@link #resolve} does
     * not give or the thread of the activation does not own.
     */
    default @Nullable String type(Activation activation) {
        return null;
    }
}
