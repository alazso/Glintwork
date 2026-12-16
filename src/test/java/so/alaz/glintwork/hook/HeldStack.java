package so.alaz.glintwork.hook;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.lang.reflect.Proxy;
import java.util.Objects;
import java.util.Set;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A stand-in of a stack as an inventory of a {@link Board} holds it: a name and an amount, empty without a name or
 * with no item. It equals every stack of the same text, as two stacks of the same item and amount are equal on the
 * server, so that a stack read twice from the same place is the same stack. It holds no persistent data. Only the
 * methods below work; any other method of {@link ItemStack} needs a running server.
 */
final class HeldStack extends ItemStack {

    private final @Nullable String name;
    private int amount;

    HeldStack(@Nullable String name, int amount) {
        this.name = name;
        this.amount = amount;
    }

    /** The text of the stack, or {@code null} when it is empty. */
    @Nullable String text() {
        return isEmpty() ? null : name + "*" + amount;
    }

    @Override
    public int getAmount() {
        return amount;
    }

    @Override
    public void setAmount(int amount) {
        this.amount = amount;
    }

    @Override
    public boolean isEmpty() {
        return name == null || amount <= 0;
    }

    @Override
    public int getMaxStackSize() {
        return Board.MAX;
    }

    @Override
    public boolean isSimilar(@Nullable ItemStack stack) {
        String other = Stacks.text(stack);
        return name != null && other != null && name.equals(Ledger.name(other));
    }

    @Override
    public HeldStack clone() {
        return new HeldStack(name, amount);
    }

    @Override
    public ItemStack asQuantity(int quantity) {
        return new HeldStack(name, quantity);
    }

    @Override
    public ItemStack asOne() {
        return asQuantity(1);
    }

    @Override
    public PersistentDataContainerView getPersistentDataContainer() {
        Class<PersistentDataContainerView> type = PersistentDataContainerView.class;
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "has" -> false;
                case "isEmpty" -> true;
                case "getKeys" -> Set.of();
                default -> throw new UnsupportedOperationException("no persistent data: " + method.getName());
            }));
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof ItemStack stack && Objects.equals(text(), Stacks.text(stack));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(text());
    }

    @Override
    public String toString() {
        return String.valueOf(text());
    }
}
