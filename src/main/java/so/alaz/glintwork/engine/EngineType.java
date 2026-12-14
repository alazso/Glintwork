package so.alaz.glintwork.engine;

/**
 * A trigger, condition, effect, target or mechanic that definition files name by id. Every type is registered in
 * a {@link TypeRegistry}, the built-in ones through the same call as any other.
 */
public interface EngineType {

    /** The id definition files use, in the form {@link Ids} accepts. */
    String id();

    /** One sentence for the generated reference. */
    String description();

    /** The options a definition sets beside the id. */
    OptionSchema options();
}
