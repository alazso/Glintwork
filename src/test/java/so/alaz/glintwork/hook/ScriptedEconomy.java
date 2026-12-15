package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.platform.ThreadTag;

/**
 * An economy that answers from what a test set and writes down what it was asked. A queue holds the answers of the
 * next calls: an {@link EconomyResult} is given and a {@link RuntimeException} is thrown. An empty queue moves the
 * money.
 */
final class ScriptedEconomy implements EconomyProvider {

    final List<String> calls;
    final Deque<Object> withdraws = new ArrayDeque<>();
    final Deque<Object> deposits = new ArrayDeque<>();
    BigDecimal balance = BigDecimal.ZERO;
    @Nullable RuntimeException balanceFailure;
    @Nullable RuntimeException threadFailure;
    Runnable duringWithdraw = () -> { };
    ThreadTag tag = ThreadTag.GLOBAL;
    int scale = 2;

    ScriptedEconomy() {
        this(new ArrayList<>());
    }

    ScriptedEconomy(List<String> calls) {
        this.calls = calls;
    }

    @Override
    public int scale() {
        return scale;
    }

    @Override
    public ThreadTag thread(UUID player) {
        if (threadFailure != null) {
            throw threadFailure;
        }
        return tag;
    }

    @Override
    public BigDecimal balance(UUID player) {
        calls.add("balance");
        if (balanceFailure != null) {
            throw balanceFailure;
        }
        return balance;
    }

    @Override
    public EconomyResult withdraw(UUID player, BigDecimal amount, BooleanSupplier start) {
        calls.add("withdraw " + amount.toPlainString());
        duringWithdraw.run();
        EconomyResult result = answer(withdraws);
        if (result.moved()) {
            balance = balance.subtract(amount);
        }
        return result;
    }

    @Override
    public EconomyResult deposit(UUID player, BigDecimal amount) {
        calls.add("deposit " + amount.toPlainString());
        EconomyResult result = answer(deposits);
        if (result.moved()) {
            balance = balance.add(amount);
        }
        return result;
    }

    @Override
    public String probe() {
        return "scripted";
    }

    private static EconomyResult answer(Deque<Object> script) {
        Object next = script.poll();
        if (next instanceof RuntimeException failure) {
            throw failure;
        }
        return next == null ? EconomyResult.ok() : (EconomyResult) next;
    }
}
