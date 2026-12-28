package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** An {@link EnchantGate} that writes down each question it is asked and answers as the test sets. */
public final class GateLog implements EnchantGate {

    /**
     * One question.
     *
     * @param kind {@code apply}, {@code upgrade} or {@code destroy}
     * @param from the level the item holds for {@code upgrade}, else 0
     * @param level the level the item is to have, or the level of the book for {@code destroy}
     * @param bypassed whether the change passes a rule only by the bypass permission, {@code false} for
     *     {@code destroy}
     * @param loss what a failed book costs, for {@code destroy}
     * @param shielded the loss a white scroll stands in for, for {@code destroy}
     */
    public record Call(String kind, Origin origin, Applicant applicant, ItemStack item, String enchantment, int from,
                       int level, boolean bypassed, @Nullable Loss loss, @Nullable Loss shielded) {
    }

    private final List<Call> calls = new ArrayList<>();
    private Predicate<Call> answer = call -> true;

    /** Every question so far, in the order asked. */
    public List<Call> calls() {
        return List.copyOf(calls);
    }

    /** Answers each later question with {@code answer}. */
    public void answer(Predicate<Call> answer) {
        this.answer = answer;
    }

    @Override
    public boolean apply(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                         boolean bypassed) {
        return ask(new Call("apply", origin, applicant, item, enchantment, 0, level, bypassed, null, null));
    }

    @Override
    public boolean upgrade(Origin origin, Applicant applicant, ItemStack item, String enchantment, int from, int to,
                           boolean bypassed) {
        return ask(new Call("upgrade", origin, applicant, item, enchantment, from, to, bypassed, null, null));
    }

    @Override
    public boolean destroy(Origin origin, Applicant applicant, ItemStack item, String enchantment, int level,
                           Loss loss, @Nullable Loss shielded) {
        return ask(new Call("destroy", origin, applicant, item, enchantment, 0, level, false, loss, shielded));
    }

    private boolean ask(Call call) {
        calls.add(call);
        return answer.test(call);
    }
}
