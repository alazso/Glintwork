package so.alaz.glintwork.hook;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.Scroll;
import so.alaz.taffy.test.FakeItems;

/**
 * The names of the items on a {@link Board}, what each name stands for, and the stand-in {@link ItemStack} of each.
 * A book is {@code book_<enchantment>_<level>_<success>_<destroy>}, a dust {@code dust_<kind>_<percent>} or
 * {@code dust_failed}, a scroll {@code scroll_<id>}, a scrambler {@code scrambler}, a lost book
 * {@code lost_<category>}, a slot crystal {@code slot_crystal}, a protection crystal {@code protection_crystal} and a
 * bottle of experience {@code bottle_<points>}. The same name with the prefix {@code ce_}, such as
 * {@code ce_slot_crystal}, is the crystal or bottle CrazyEnchantments made, whose data is in its own format. Any other
 * name is a plain item, such as {@code dirt}, or a gear item whose state follows its material after a {@code +}
 * each: an enchantment as {@code id:level}, {@code slots=<n>} for a slot adjustment, {@code white} for a white
 * scroll, {@code crystal} for a protection crystal and {@code arranged} for an item a transmog scroll put in order,
 * such as {@code sword+viper:3+white}.
 */
final class Stacks {

    private static final String AIR = "air";
    private static final String CE = "ce_";
    private static final String SLOT_CRYSTAL = "slot_crystal";
    private static final String PROTECTION_CRYSTAL = "protection_crystal";
    private static final String BOTTLE = "bottle_";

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

    /** Whether {@code stack} is a slot crystal of Glintwork or of CrazyEnchantments. */
    static boolean slotCrystal(@Nullable ItemStack stack) {
        return name(stack).map(Stacks::own).filter(SLOT_CRYSTAL::equals).isPresent();
    }

    /** Whether {@code stack} is a protection crystal of Glintwork or of CrazyEnchantments. */
    static boolean protectionCrystal(@Nullable ItemStack stack) {
        return name(stack).map(Stacks::own).filter(PROTECTION_CRYSTAL::equals).isPresent();
    }

    /** The name of a bottle of {@code points} points of experience. */
    static String bottle(int points) {
        return "bottle_" + points;
    }

    /** The points of the bottle of experience of Glintwork or of CrazyEnchantments {@code stack} is. */
    static Optional<Integer> bottle(@Nullable ItemStack stack) {
        return name(stack).map(Stacks::own).flatMap(Stacks::points);
    }

    private static Optional<Integer> points(String name) {
        return name.startsWith(BOTTLE) ? Optional.of(Integer.parseInt(name.substring(BOTTLE.length())))
            : Optional.empty();
    }

    /** The name of the Glintwork item whose CrazyEnchantments form {@code name} is, or {@code name}. */
    private static String own(String name) {
        return name.startsWith(CE) ? name.substring(CE.length()) : name;
    }

    /**
     * The persistent data of an item of the name {@code name}, or none for {@code null}: the key of Glintwork of a
     * slot crystal, a protection crystal and a bottle of experience, or the key of CrazyEnchantments of one with
     * the prefix {@code ce_}. Any other item holds no data. A new container each time.
     */
    static MemoryData data(@Nullable String name) {
        MemoryData data = new MemoryData();
        if (name == null) {
            return data;
        }
        boolean ce = name.startsWith(CE);
        String own = own(name);
        String namespace = ce ? CeItemFormat.NAMESPACE : ItemData.NAMESPACE;
        if (own.equals(SLOT_CRYSTAL)) {
            data.set(new NamespacedKey(namespace, SLOT_CRYSTAL), PersistentDataType.BYTE, (byte) 1);
        } else if (own.equals(PROTECTION_CRYSTAL)) {
            data.set(new NamespacedKey(namespace, ce ? "is_protections_crystal" : PROTECTION_CRYSTAL),
                PersistentDataType.BYTE, (byte) 1);
        } else if (points(own).isPresent()) {
            int amount = points(own).get();
            NamespacedKey key = new NamespacedKey(namespace, "experience");
            if (ce) {
                data.set(key, PersistentDataType.STRING, String.valueOf(amount));
            } else {
                data.set(key, PersistentDataType.INTEGER, amount);
            }
        }
        return data;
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
