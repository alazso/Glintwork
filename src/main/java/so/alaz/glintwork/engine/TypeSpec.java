package so.alaz.glintwork.engine;

import java.util.Objects;

/**
 * An engine type that is described but has no behaviour of its own.
 *
 * @param id the id definition files use
 * @param description one sentence for the generated reference
 * @param options the options a definition sets beside the id
 */
public record TypeSpec(String id, String description, OptionSchema options) implements EngineType {

    /** @throws NullPointerException when a component is {@code null} */
    public TypeSpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(options, "options");
    }

    /** A type without options. */
    public static TypeSpec of(String id, String description) {
        return new TypeSpec(id, description, OptionSchema.NONE);
    }
}
