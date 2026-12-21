package so.alaz.glintwork.mechanic.bukkit;

import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

/**
 * Builds the server of the effects on the player a hit struck over registries a test decides, and the stacks it
 * reads, for tests of any package.
 */
public final class TestPvpServers {

    private TestPvpServers() {
    }

    /**
     * A server that asks {@code owned} whether the current thread owns an entity and {@code own} whether a screen is
     * a player's own inventory. A stack of {@link #bound} carries Curse of Binding, and an elytra is a glider.
     */
    public static BukkitPvpServer of(Predicate<Entity> owned, Predicate<InventoryView> own) {
        return new BukkitPvpServer(owned, new BukkitPvpServer.Registries() {
            @Override
            public boolean own(InventoryView view) {
                return own.test(view);
            }

            @Override
            public boolean bound(ItemStack stack) {
                return stack instanceof Stack found && found.bound;
            }

            @Override
            public boolean glider(ItemStack stack) {
                return stack.getType() == Material.ELYTRA;
            }
        });
    }

    /** One item of {@code type}, equal to another stack of the same type, as the server's stacks are. */
    public static ItemStack stack(Material type) {
        return new Stack(type, false);
    }

    /** One item of {@code type} that carries Curse of Binding. */
    public static ItemStack bound(Material type) {
        return new Stack(type, true);
    }

    /** A stack that needs no server, equal to another of the same type and binding. */
    private static final class Stack extends ItemStack {

        private final Material type;
        private final boolean bound;

        Stack(Material type, boolean bound) {
            this.type = type;
            this.bound = bound;
        }

        @Override
        public Material getType() {
            return type;
        }

        @Override
        public int getAmount() {
            return type == Material.AIR ? 0 : 1;
        }

        @Override
        public boolean isEmpty() {
            return type == Material.AIR;
        }

        @Override
        public Stack clone() {
            return new Stack(type, bound);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Stack stack && stack.type == type && stack.bound == bound;
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, bound);
        }

        @Override
        public String toString() {
            return type + (bound ? " with Curse of Binding" : "");
        }
    }
}
