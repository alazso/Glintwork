package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.mockito.Mockito;

/**
 * A protection that writes down each question and answers what a test set, allowing by default, or what the
 * protection in {@link #through} answers. An allowed damage or fire it answers itself is written to the calls of the
 * host in the words of the host, so a test reads the same line whichever way the effect went.
 */
final class RecordingProtection implements Protection {

    final List<String> asked = new ArrayList<>();
    final Map<Action, Decision> answers = new EnumMap<>(Action.class);
    @Nullable Protection through;
    private final List<String> calls;
    private final Function<Location, String> places;

    /** @param calls the calls of the host */
    RecordingProtection(List<String> calls) {
        this.calls = calls;
        this.places = RecordingHost::coordinates;
    }

    /** @param host the host whose calls and named places are used */
    RecordingProtection(RecordingHost host) {
        this.calls = host.calls;
        this.places = host::place;
    }

    private Decision answer(Action action) {
        return answers.getOrDefault(action, Decision.allow(action));
    }

    @Override
    public Decision allows(Action action, LivingEntity actor, LivingEntity target) {
        asked.add(action.name().toLowerCase(Locale.ROOT) + " " + target.getName());
        return through == null ? answer(action) : through.allows(action, actor, target);
    }

    @Override
    public Decision damage(LivingEntity actor, LivingEntity target, double amount, @Nullable Location from) {
        asked.add("damage " + target.getName());
        if (through != null) {
            return through.damage(actor, target, amount, from);
        }
        Decision decision = answer(Action.DAMAGE_ENTITY);
        if (decision.allowed()) {
            calls.add("damage " + target.getName() + " " + amount + " by " + actor.getName()
                + (from == null ? "" : " from " + places.apply(from)));
        }
        return decision;
    }

    @Override
    public Decision ignite(LivingEntity actor, LivingEntity target, int ticks) {
        asked.add("ignite " + target.getName());
        if (through != null) {
            return through.ignite(actor, target, ticks);
        }
        Decision decision = answers.getOrDefault(Action.APPLY_EFFECT, Decision.allow(Action.APPLY_EFFECT));
        if (decision.allowed()) {
            calls.add("ignite " + target.getName() + " " + ticks);
        }
        return decision;
    }

    @Override
    public Decision aura(LivingEntity actor, LivingEntity target) {
        asked.add("aura " + target.getName());
        return through == null ? answer(Action.APPLY_EFFECT) : through.aura(actor, target);
    }

    @Override
    public Decision burn(LivingEntity actor, LivingEntity target, int ticks) {
        asked.add("burn " + target.getName());
        if (through != null) {
            return through.burn(actor, target, ticks);
        }
        Decision decision = answer(Action.APPLY_EFFECT);
        if (decision.allowed()) {
            calls.add("ignite " + target.getName() + " " + ticks);
        }
        return decision;
    }

    @Override
    public Decision allyAttack(LivingEntity owner, LivingEntity target) {
        asked.add("ally_attack " + target.getName());
        return through == null ? answer(Action.DAMAGE_ENTITY) : through.allyAttack(owner, target);
    }

    @Override
    public Decision breakBlock(LivingEntity actor, Block block) {
        throw new UnsupportedOperationException("breakBlock");
    }

    @Override
    public Decision placeBlock(LivingEntity actor, Block block, BlockData data, @Nullable Use use) {
        throw new UnsupportedOperationException("placeBlock");
    }

    @Override
    public Decision modifyBlock(LivingEntity actor, Block block, BlockData data, Change change, @Nullable Use use) {
        throw new UnsupportedOperationException("modifyBlock");
    }

    @Override
    public <T extends LivingEntity> Spawned<T> spawn(LivingEntity actor, Location place, Class<T> type,
                                                     Consumer<? super T> setup) {
        String kind = type.getSimpleName().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        asked.add("spawn " + kind);
        Decision decision = answer(Action.SPAWN_ENTITY);
        if (!decision.allowed()) {
            return new Spawned<>(decision, null);
        }
        T entity = Mockito.mock(type);
        Mockito.when(entity.getName()).thenReturn(kind);
        Mockito.when(entity.getUniqueId()).thenReturn(UUID.randomUUID());
        Mockito.when(entity.isValid()).thenReturn(true);
        setup.accept(entity);
        calls.add("spawn " + kind + " at " + places.apply(place));
        return new Spawned<>(decision, entity);
    }

    @Override
    public Decision allowsFlight(LivingEntity actor, Location place, FlightArea area) {
        asked.add("allow_flight " + actor.getName() + " at " + places.apply(place));
        return answer(Action.ALLOW_FLIGHT);
    }
}
