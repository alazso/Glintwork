package so.alaz.glintwork.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.relation.Relation;
import so.alaz.glintwork.api.relation.RelationSource;
import so.alaz.glintwork.api.relation.SourceState;

/**
 * A relation source of the API, as another plugin writes one, that answers what a test sets. It counts the reads of
 * its name and writes down each pair it is asked about.
 */
final class ScriptedSource implements RelationSource {

    private final String name;
    /** How often {@link #name()} was read. */
    final AtomicInteger names = new AtomicInteger();
    /** Each pair {@link #relation} was asked about, as the names of the two. */
    final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    volatile Supplier<@Nullable SourceState> state = () -> SourceState.ON;
    volatile Supplier<@Nullable Relation> answer;
    volatile Supplier<@Nullable String> reason = () -> null;

    ScriptedSource(String name, @Nullable Relation answer) {
        this.name = name;
        this.answer = () -> answer;
    }

    /** Throws {@code failure} as it is, checked or not, from a method that declares none. */
    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneaky(Throwable failure) throws T {
        throw (T) failure;
    }

    @Override
    public String name() {
        names.incrementAndGet();
        return name;
    }

    @Override
    public SourceState state() {
        return state.get();
    }

    @Override
    public Relation relation(LivingEntity actor, LivingEntity other) {
        asked.add(actor.getName() + " " + other.getName());
        return answer.get();
    }

    @Override
    public @Nullable String friendlessReason(LivingEntity actor) {
        return reason.get();
    }
}
