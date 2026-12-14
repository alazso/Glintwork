package so.alaz.glintwork.engine;

import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

/** Picks the entity an effect acts on. */
public interface Target extends EngineType {

    /** The entity for {@code activation}, or {@code null} when this activation has none of this kind. */
    @Nullable LivingEntity resolve(Activation activation);
}
