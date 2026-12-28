package so.alaz.glintwork.service;

import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.relation.Relation;
import so.alaz.glintwork.api.relation.RelationSource;
import so.alaz.glintwork.api.relation.SourceState;
import so.alaz.glintwork.engine.Relations;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/**
 * A relation source of the API as the relation provider asks it. A failure of the source reaches the provider as a
 * {@link RuntimeException} or a {@link LinkageError}, which it counts: any other throwable but a
 * {@link VirtualMachineError} is wrapped in an {@link IllegalStateException}. Thread-safe as the source is.
 */
final class ApiRelationSource implements so.alaz.glintwork.hook.RelationSource {

    private final RelationSource source;
    private final String name;
    private final HookStatus on;
    private final HookStatus off;
    private final HookStatus failed;

    /**
     * @param owner the plugin that registered the source; its name and version are read here only
     * @param source the source
     * @param name the name of the source, read at its registration
     */
    ApiRelationSource(Plugin owner, RelationSource source, String name) {
        this.source = source;
        this.name = name;
        String version = owner.getPluginMeta().getVersion();
        String reason = "Registered by " + owner.getName() + ".";
        on = new HookStatus(name, HookState.ON, version, reason);
        off = new HookStatus(name, HookState.SWITCHED_OFF, version, reason);
        failed = new HookStatus(name, HookState.FAILED, version, reason);
    }

    @Override
    public String name() {
        return name;
    }

    /** One of three statuses built once, by the state of the source; a {@code null} state is FAILED. */
    @Override
    public HookStatus status() {
        @Nullable SourceState state;
        try {
            state = source.state();
        } catch (RuntimeException | LinkageError | VirtualMachineError failure) {
            throw failure;
        } catch (Throwable failure) {
            throw wrapped(failure);
        }
        if (state == SourceState.ON) {
            return on;
        }
        return state == SourceState.OFF ? off : failed;
    }

    /** The answer of the source as the relation of the same name, or {@code null} when the source answers null. */
    @Override
    public Relations.@Nullable Relation between(LivingEntity actor, LivingEntity other) {
        @Nullable Relation answer;
        try {
            answer = source.relation(actor, other);
        } catch (RuntimeException | LinkageError | VirtualMachineError failure) {
            throw failure;
        } catch (Throwable failure) {
            throw wrapped(failure);
        }
        if (answer == null) {
            return null;
        }
        return switch (answer) {
            case FRIENDLY -> Relations.Relation.FRIENDLY;
            case NEUTRAL -> Relations.Relation.NEUTRAL;
            case HOSTILE -> Relations.Relation.HOSTILE;
        };
    }

    @Override
    public @Nullable String friendless(LivingEntity actor) {
        try {
            return source.friendlessReason(actor);
        } catch (RuntimeException | LinkageError | VirtualMachineError failure) {
            throw failure;
        } catch (Throwable failure) {
            throw wrapped(failure);
        }
    }

    private IllegalStateException wrapped(Throwable failure) {
        return new IllegalStateException(name + " threw " + failure, failure);
    }
}
