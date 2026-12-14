package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListMap;

/**
 * The engine types of one kind, by id. Types are registered while the plugin enables, before the first definition
 * file is read. Thread-safe.
 *
 * @param <T> the kind of type
 */
public final class TypeRegistry<T extends EngineType> {

    private final String noun;
    private final Map<String, T> types = new ConcurrentSkipListMap<>();

    /**
     * @param noun what one type is called in an error, with its article, such as {@code an effect}
     */
    public TypeRegistry(String noun) {
        this.noun = noun;
    }

    /** What one type is called in an error, with its article. */
    public String noun() {
        return noun;
    }

    /**
     * Adds {@code type}.
     *
     * @return {@code type}
     * @throws IllegalArgumentException when its id is not in the form {@link Ids} accepts or is already registered
     */
    public <S extends T> S register(S type) {
        if (!Ids.valid(type.id())) {
            throw new IllegalArgumentException("the id " + type.id() + " is not " + Ids.EXPECTED);
        }
        if (types.putIfAbsent(type.id(), type) != null) {
            throw new IllegalArgumentException(noun + " with the id " + type.id() + " is already registered");
        }
        return type;
    }

    /** The type registered as {@code id}. */
    public Optional<T> find(String id) {
        return Optional.ofNullable(types.get(id));
    }

    /** The registered ids in alphabetical order, as a view that follows later registrations. */
    public Set<String> ids() {
        return Collections.unmodifiableSet(types.keySet());
    }

    /** The registered types in the order of their ids, as a view that follows later registrations. */
    public Collection<T> all() {
        return Collections.unmodifiableCollection(types.values());
    }
}
