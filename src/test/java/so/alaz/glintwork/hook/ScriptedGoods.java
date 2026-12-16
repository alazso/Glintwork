package so.alaz.glintwork.hook;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Goods that answer from what a test set and write down what they were asked. The queue holds the answers of the
 * next checks: a {@link Refusal} is given, a {@link RuntimeException} is thrown and {@link #ALLOW} allows. An
 * empty queue allows.
 */
final class ScriptedGoods implements Goods {

    static final Object ALLOW = new Object();

    final List<String> calls;
    final Deque<Object> checks = new ArrayDeque<>();
    @Nullable RuntimeException commitFailure;
    @Nullable RuntimeException rollbackFailure;
    @Nullable RuntimeException describeFailure;
    boolean rollbackAnswer = true;
    @Nullable RuntimeException undoFailure;
    boolean undoAnswer = true;

    ScriptedGoods() {
        this(new ArrayList<>());
    }

    ScriptedGoods(List<String> calls) {
        this.calls = calls;
    }

    @Override
    public Optional<Refusal> check() {
        calls.add("check");
        Object next = checks.poll();
        if (next instanceof RuntimeException failure) {
            throw failure;
        }
        return next instanceof Refusal refusal ? Optional.of(refusal) : Optional.empty();
    }

    @Override
    public void commit() {
        calls.add("commit");
        if (commitFailure != null) {
            throw commitFailure;
        }
    }

    @Override
    public boolean rollback() {
        calls.add("rollback");
        if (rollbackFailure != null) {
            throw rollbackFailure;
        }
        return rollbackAnswer;
    }

    @Override
    public boolean undo() {
        calls.add("undo");
        if (undoFailure != null) {
            throw undoFailure;
        }
        return undoAnswer;
    }

    @Override
    public String describe() {
        if (describeFailure != null) {
            throw describeFailure;
        }
        return "give 1x book";
    }
}
