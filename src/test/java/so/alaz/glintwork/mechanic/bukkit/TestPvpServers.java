package so.alaz.glintwork.mechanic.bukkit;

import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Builds the server of the effects on the player a hit struck over registries a test decides, and the stacks it
 * reads, for tests of any package.
 */
public final class TestPvpServers {

    private TestPvpServers() {
    }

    /**
     * A server that asks {@code owned} whether the current thread owns an entity and {@code own} whether a screen is
     * a player's own inventory. A stack of {@link #bound} carries Curse of Binding, an elytra is a glider, and wear
     * takes durability from every stack but those of {@link #unbreakable} and {@link #withoutDurability}.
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

            @Override
            public boolean wears(ItemStack stack) {
                return stack instanceof Stack found && found.damage != null && !found.unbreakable;
            }

            @Override
            public int lost(ItemStack stack) {
                return stack instanceof Stack found && found.damage != null ? found.damage : 0;
            }
        });
    }

    /**
     * One item of {@code type} with durability, none of it lost, equal to another such stack of the same type, as
     * the server's stacks are.
     */
    public static ItemStack stack(Material type) {
        return new Stack(type, false, 0, false);
    }

    /** One item of {@code type} that carries Curse of Binding. */
    public static ItemStack bound(Material type) {
        return new Stack(type, true, 0, false);
    }

    /** One item of {@code type} that has lost {@code damage} durability. */
    public static ItemStack worn(Material type, int damage) {
        return new Stack(type, false, damage, false);
    }

    /** One item of {@code type} that is unbreakable. */
    public static ItemStack unbreakable(Material type) {
        return new Stack(type, false, 0, true);
    }

    /** One item of {@code type} that has no durability, as a carved pumpkin. */
    public static ItemStack withoutDurability(Material type) {
        return new Stack(type, false, null, false);
    }

    /** A stack that needs no server, equal to another of the same type, binding, durability and unbreakability. */
    private static final class Stack extends ItemStack {

        private final Material type;
        private final boolean bound;
        /** The durability lost, {@code null} for a stack without durability. */
        private final @Nullable Integer damage;
        private final boolean unbreakable;

        Stack(Material type, boolean bound, @Nullable Integer damage, boolean unbreakable) {
            this.type = type;
            this.bound = bound;
            this.damage = damage;
            this.unbreakable = unbreakable;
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
            return new Stack(type, bound, damage, unbreakable);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Stack stack && stack.type == type && stack.bound == bound
                && Objects.equals(stack.damage, damage) && stack.unbreakable == unbreakable;
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, bound, damage, unbreakable);
        }

        @Override
        public String toString() {
            return type + (bound ? " with Curse of Binding" : "") + (damage == null ? " without durability"
                : damage > 0 ? " with " + damage + " durability lost" : "") + (unbreakable ? ", unbreakable" : "");
        }
    }
}
