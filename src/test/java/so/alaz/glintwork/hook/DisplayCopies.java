package so.alaz.glintwork.hook;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import so.alaz.glintwork.item.BlacksmithItems;

/**
 * Has {@link BlacksmithItems#display} give a {@link ItemStack#clone} of the stack, on the thread that opened it and
 * until it closes, so that the blacksmith draws its copies without a running server: the copy it makes on a server
 * strips data components, whose types need one. Every other method of {@link BlacksmithItems} runs as it is. As an
 * extension it is open for each test; {@link #open} opens it for code that runs outside a test, such as the source
 * of its arguments. An open on a thread where it is open already shares it, and the last close ends it.
 */
final class DisplayCopies implements BeforeEachCallback, AfterEachCallback {

    private static final ThreadLocal<MockedStatic<BlacksmithItems>> OPEN = new ThreadLocal<>();
    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    /** Opens the copies on this thread, and gives what closes them. */
    static AutoCloseable open() {
        if (DEPTH.get() == 0) {
            OPEN.set(Mockito.mockStatic(BlacksmithItems.class, call -> call.getMethod().getName().equals("display")
                ? call.<ItemStack>getArgument(0).clone() : call.callRealMethod()));
        }
        DEPTH.set(DEPTH.get() + 1);
        return DisplayCopies::close;
    }

    private static void close() {
        int depth = DEPTH.get() - 1;
        DEPTH.set(depth);
        if (depth == 0) {
            OPEN.get().close();
            OPEN.remove();
        }
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        open();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        close();
    }
}
