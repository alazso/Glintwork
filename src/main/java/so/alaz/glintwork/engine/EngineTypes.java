package so.alaz.glintwork.engine;

/**
 * The five registries definition files refer to.
 *
 * @param triggers what {@code trigger} of an entry of {@code triggers} names
 * @param conditions what {@code type} of a condition names
 * @param effects what {@code type} of an effect names
 * @param targets whom an effect acts on
 * @param mechanics what {@code mechanic.type} names
 */
public record EngineTypes(
    TypeRegistry<EngineType> triggers,
    TypeRegistry<Condition> conditions,
    TypeRegistry<Effect> effects,
    TypeRegistry<Target> targets,
    TypeRegistry<Passive> passives,
    TypeRegistry<EngineType> mechanics) {

    /** Five empty registries. */
    public static EngineTypes empty() {
        return new EngineTypes(new TypeRegistry<>("a trigger"), new TypeRegistry<>("a condition"),
            new TypeRegistry<>("an effect"), new TypeRegistry<>("a target"), new TypeRegistry<>("a passive"),
            new TypeRegistry<>("a mechanic"));
    }
}
