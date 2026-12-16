package so.alaz.glintwork.hook;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Scroll;
import so.alaz.taffy.test.FakeItems;

/**
 * The names of the items on a {@link Board}, what each name stands for, and the stand-in {@link ItemStack} of each.
 * A book is {@code book_<enchantment>_<level>_<success>_<destroy>}, a dust {@code dust_<kind>_<percent>} or
 * {@code dust_failed}, a scroll {@code scroll_<id>}, a scrambler {@code scrambler}, a lost book
 * {@code lost_<category>}, a slot crystal {@code slot_crystal}, a protection crystal {@code protection_crystal} and a
 * bottle of experience {@code bottle_<points>}. Any other name is a plain item, such as {@code dirt}, or a gear item
 * whose state follows its material after a {@code +} each: an enchantment as {@code id:level}, {@code slots=<n>} for
 * a slot adjustment, {@code white} for a white scroll, {@code crystal} for a protection crystal and {@code arranged}
 * for an item a transmog scroll put in order, such as {@code sword+viper:3+white}.
 */
final class Stacks {

    private static final String AIR = "air";

    private Stacks() {
    }

    /** A stand-in of {@code item}, or an empty stack for {@code null}. */
    static ItemStack stack(@Nullable String item) {
        return item == null ? FakeItems.item(AIR, 0) : FakeItems.item(Ledger.name(item), Ledger.amount(item));
    }

    /**
     * A stand-in of {@code item} as an inventory holds it, or an empty stack for {@code null}: it equals every
     * stack of the same text.
     */
    static ItemStack held(@Nullable String item) {
        return item == null ? new HeldStack(null, 0) : new HeldStack(Ledger.name(item), Ledger.amount(item));
    }

    /** The text of {@code stack}, or {@code null} for an empty one. */
    static @Nullable String text(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack instanceof HeldStack held) {
            return held.text();
        }
        String type = FakeItems.type(stack);
        if (type == null) {
            throw new IllegalArgumentException("not a stand-in: " + stack);
        }
        return type + "*" + stack.getAmount();
    }

    private static Optional<String> name(@Nullable ItemStack stack) {
        return Optional.ofNullable(text(stack)).map(Ledger::name);
    }

    /** The name of {@code book}. */
    static String book(Book book) {
        return "book_" + book.enchantment() + "_" + book.level() + "_" + book.success() + "_" + book.destroy();
    }

    /** The name of {@code dust}. */
    static String dust(Dust dust) {
        return dust.equals(Dust.FAILED) ? "dust_failed" : "dust_" + dust.kind().id() + "_" + dust.percent();
    }

    /** The book {@code stack} is. */
    static Optional<Book> book(@Nullable ItemStack stack) {
        return name(stack).filter(name -> name.startsWith("book_")).map(name -> {
            String[] parts = name.split("_");
            return new Book(parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                Integer.parseInt(parts[4]));
        });
    }

    /** The dust {@code stack} is. */
    static Optional<Dust> dust(@Nullable ItemStack stack) {
        return name(stack).filter(name -> name.startsWith("dust_")).map(name -> {
            String[] parts = name.split("_");
            Dust.Kind kind = Dust.Kind.of(parts[1]).orElseThrow();
            return kind == Dust.Kind.FAILED ? Dust.FAILED : new Dust(kind, Integer.parseInt(parts[2]));
        });
    }

    /** The scroll {@code stack} is. */
    static Optional<Scroll> scroll(@Nullable ItemStack stack) {
        return name(stack).filter(name -> name.startsWith("scroll_"))
            .flatMap(name -> Scroll.of(name.substring("scroll_".length())));
    }

    /** Whether {@code stack} is a scrambler. */
    static boolean scrambler(@Nullable ItemStack stack) {
        return name(stack).filter("scrambler"::equals).isPresent();
    }

    /** The category of the lost book {@code stack} is. */
    static Optional<String> lostBook(@Nullable ItemStack stack) {
        return name(stack).filter(name -> name.startsWith("lost_")).map(name -> name.substring("lost_".length()));
    }

    /** Whether {@code stack} is a slot crystal. */
    static boolean slotCrystal(@Nullable ItemStack stack) {
        return name(stack).filter("slot_crystal"::equals).isPresent();
    }

    /** Whether {@code stack} is a protection crystal. */
    static boolean protectionCrystal(@Nullable ItemStack stack) {
        return name(stack).filter("protection_crystal"::equals).isPresent();
    }

    /** The name of a bottle of {@code points} points of experience. */
    static String bottle(int points) {
        return "bottle_" + points;
    }

    /** The points of the bottle of experience {@code stack} is. */
    static Optional<Integer> bottle(@Nullable ItemStack stack) {
        return name(stack).filter(name -> name.startsWith("bottle_"))
            .map(name -> Integer.parseInt(name.substring("bottle_".length())));
    }

    /**
     * Whether {@code stack} is a book, a dust, a scroll, a scrambler, a lost book, a slot crystal, a protection
     * crystal or a bottle of experience.
     */
    static boolean token(@Nullable ItemStack stack) {
        return book(stack).isPresent() || dust(stack).isPresent() || scroll(stack).isPresent() || scrambler(stack)
            || lostBook(stack).isPresent() || slotCrystal(stack) || protectionCrystal(stack)
            || bottle(stack).isPresent();
    }

    /** The state of the gear item {@code stack}, empty for a plain item. */
    static ItemState state(ItemStack stack) {
        String[] parts = Ledger.name(java.util.Objects.requireNonNull(text(stack))).split("\\+");
        ItemState state = ItemState.EMPTY;
        for (String part : Arrays.asList(parts).subList(1, parts.length)) {
            if (part.equals("white")) {
                state = state.withWhiteScroll(true);
            } else if (part.equals("crystal")) {
                state = state.withCrystal(true);
            } else if (part.startsWith("slots=")) {
                state = state.withSlots(Integer.parseInt(part.substring("slots=".length())));
            } else if (part.contains(":")) {
                String[] level = part.split(":");
                state = state.with(level[0], Integer.parseInt(level[1]));
            }
        }
        return state;
    }

    /** Whether a transmog scroll put the gear item {@code stack} in order. */
    static boolean arranged(ItemStack stack) {
        return Ledger.name(java.util.Objects.requireNonNull(text(stack))).endsWith("+arranged");
    }

    /** The name of the gear item of {@code material} that holds {@code state}, its enchantments ordered by id. */
    static String gear(String material, ItemState state, boolean arranged) {
        StringBuilder name = new StringBuilder(material);
        Map<String, Integer> enchants = new TreeMap<>(state.enchants());
        enchants.forEach((id, level) -> name.append('+').append(id).append(':').append(level));
        if (state.slots() != 0) {
            name.append("+slots=").append(state.slots());
        }
        if (state.whiteScroll()) {
            name.append("+white");
        }
        if (state.crystal()) {
            name.append("+crystal");
        }
        if (arranged) {
            name.append("+arranged");
        }
        return name.toString();
    }

    /** The material of the gear item {@code stack}. */
    static String material(ItemStack stack) {
        return Ledger.name(java.util.Objects.requireNonNull(text(stack))).split("\\+")[0];
    }
}
