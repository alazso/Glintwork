package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.taffy.platform.Messages;

/** Makes enchantment books and applies one to an item. Call it on a thread that may touch the items. */
public final class BookItems {

    /** The key of the mark of a book item whose lore shows no percent. */
    public static final NamespacedKey PLAIN = new NamespacedKey(ItemData.NAMESPACE, "book_plain");

    private final ItemAccess items;
    private final BookData bookData;
    private final Eligibility eligibility;
    private final Messages messages;
    private final Supplier<BookSettings> settings;
    private final DoubleSupplier roll;
    private final java.util.concurrent.atomic.LongAdder applied = new java.util.concurrent.atomic.LongAdder();
    private volatile EnchantGate gate = EnchantGate.OPEN;

    /** The number of books used up since the plugin started. */
    public long applied() {
        return applied.sum();
    }

    /**
     * Whether books have no percents, as {@code books.chances} says: every book that is not refused goes on the
     * item, and no book shows a percent.
     */
    public boolean sure() {
        return !settings.get().chances();
    }

    /**
     * @param items reads and writes the stored enchantments
     * @param bookData reads and writes the book an item is
     * @param eligibility decides whether an enchantment may go on an item
     * @param messages gives the name and lore of a book
     * @param settings gives the book rules in effect
     * @param roll gives a number from 0 inclusive to 100 exclusive for each application that is not refused
     */
    public BookItems(ItemAccess items, BookData bookData, Eligibility eligibility, Messages messages,
                     Supplier<BookSettings> settings, DoubleSupplier roll) {
        this.items = Objects.requireNonNull(items, "items");
        this.bookData = Objects.requireNonNull(bookData, "bookData");
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.roll = Objects.requireNonNull(roll, "roll");
    }

    /** Sets what {@link #apply} asks before a book changes an item; until it is set, every change goes ahead. */
    public void gate(EnchantGate gate) {
        this.gate = Objects.requireNonNull(gate, "gate");
    }

    /**
     * What an application did.
     *
     * @param plan the decision
     * @param item what belongs in the slot of the item now; {@code null} when the item is gone
     */
    public record Applied(BookApply.Plan plan, @Nullable ItemStack item) {
    }

    /** A new book item. Its lore names the percents of the book only while books have percents. */
    public ItemStack create(Book book) {
        ItemStack item = new ItemStack(Material.BOOK);
        dress(item, book);
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    /**
     * A copy of the book item {@code item} that is the book {@code book}, with the name and the lore of that
     * book. The foreign book data of the copy is brought in line with it. The lore names the percents of the book
     * only while books have percents.
     */
    public ItemStack rewrite(ItemStack item, Book book) {
        ItemStack changed = item.clone();
        dress(changed, book);
        return changed;
    }

    private void dress(ItemStack item, Book book) {
        boolean sure = sure();
        item.editPersistentDataContainer(data -> {
            bookData.write(data, book);
            mark(data, sure);
        });
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "book.name", tags(book, sure)));
        item.lore(lore(book, sure));
    }

    /** The values the name and the lore of {@code book} name: its two percents only while books have percents. */
    private TagResolver[] tags(Book book, boolean sure) {
        if (sure) {
            return new TagResolver[] {
                Placeholder.component("name", name(book.enchantment())),
                Placeholder.unparsed("level", Roman.of(book.level())),
                Placeholder.component("description", description(book.enchantment())),
            };
        }
        return new TagResolver[] {
            Placeholder.component("name", name(book.enchantment())),
            Placeholder.unparsed("level", Roman.of(book.level())),
            Placeholder.unparsed("success", Integer.toString(book.success())),
            Placeholder.unparsed("destroy", Integer.toString(book.destroy())),
            Placeholder.component("description", description(book.enchantment())),
        };
    }

    private List<Component> lore(Book book, boolean sure) {
        return messages.lines(null, sure ? "book.lore-no-chances" : "book.lore", tags(book, sure));
    }

    private static void mark(PersistentDataContainer data, boolean sure) {
        if (sure) {
            data.set(PLAIN, PersistentDataType.BYTE, (byte) 1);
        } else if (data.has(PLAIN)) {
            data.remove(PLAIN);
        }
    }

    /** The lore of the item of {@code book}, as the book chances in effect have it. */
    List<Component> lore(Book book) {
        return lore(book, sure());
    }

    /**
     * A copy of the book item {@code item} with the lore the book chances in effect give it, or {@code null} when
     * the item is no book or shows that lore already. Only the lore and {@link #PLAIN} differ on the copy: the
     * book it is, its percents and its foreign book data stay as they are.
     */
    public @Nullable ItemStack refreshed(@Nullable ItemStack item) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        PersistentDataContainerView held = item.getPersistentDataContainer();
        boolean sure = sure();
        if (held.has(PLAIN) == sure) {
            return null;
        }
        Optional<Book> book = bookData.read(held);
        if (book.isEmpty()) {
            return null;
        }
        ItemStack changed = item.clone();
        changed.lore(lore(book.get(), sure));
        changed.editPersistentDataContainer(data -> mark(data, sure));
        return changed;
    }

    /** The book {@code item} is, or empty. */
    public Optional<Book> read(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? Optional.empty() : bookData.read(item.getPersistentDataContainer());
    }

    /** The name of the enchantment {@code id} as the language file gives it, or the id. */
    public Component name(String id) {
        String key = "enchant." + id + ".name";
        return messages.has(null, key) ? messages.render((Locale) null, key) : Component.text(id);
    }

    /** What the enchantment {@code id} does, as the language file tells it, or nothing. */
    public Component description(String id) {
        String key = "enchant." + id + ".description";
        return messages.has(null, key) ? messages.render((Locale) null, key) : Component.empty();
    }

    /**
     * Applies {@code book} to {@code target}. Neither stack is changed: the result holds what belongs in the slot
     * of the item, and the caller removes the book when the plan uses it up. When the new state cannot be written
     * to the item, the plan is {@link BookApply.Kind#PASS} and the book is not used up. Before a plan that changes
     * the item stands, the gate is asked about it; a cancel keeps the book for an add or a raise, and turns a loss
     * into a plain failure that uses the book up and keeps the item.
     *
     * @param bookAmount the size of the stack of the book
     * @param creative whether the applicant is in creative mode
     */
    public Applied apply(Book book, int bookAmount, ItemStack target, Applicant applicant, boolean creative) {
        ItemView view = items.view(target);
        if (!view.writable() || bookData.read(target.getPersistentDataContainer()).isPresent()) {
            return pass(view, target);
        }
        int vanilla = target.getEnchantments().size();
        Verdict verdict = eligibility.check(new Eligibility.Request(book.enchantment(), book.level(), view.state(),
            ServerMaterials.id(target.getType()), vanilla, applicant));
        BookSettings rules = settings.get();
        BookApply.Plan plan = BookApply.plan(book, bookAmount, view.state(), target.getAmount(), verdict, creative,
            rules, roll, after -> eligibility.free(after, vanilla, applicant));
        if (!plan.consumesBook()) {
            return new Applied(plan, target);
        }
        EnchantGate.Origin origin = EnchantGate.Origin.of(EnchantGate.Route.BOOK, applicant);
        ItemState held = view.state();
        int from = held.level(book.enchantment());
        EnchantGate.Loss shielded = from > 0 && rules.upgradeBreaksEnchantment()
            ? EnchantGate.Loss.ENCHANTMENT : EnchantGate.Loss.ITEM;
        plan = BookApply.heard(plan, held, asked -> switch (asked.kind()) {
            case ADDED -> gate.apply(origin, applicant, target, book.enchantment(), book.level(), false);
            case UPGRADED -> gate.upgrade(origin, applicant, target, book.enchantment(), from, book.level(), false);
            case DESTROYED -> gate.destroy(origin, applicant, target, book.enchantment(), book.level(),
                EnchantGate.Loss.ITEM, null);
            case ENCHANT_LOST -> gate.destroy(origin, applicant, target, book.enchantment(), book.level(),
                EnchantGate.Loss.ENCHANTMENT, null);
            case FAILED -> gate.destroy(origin, applicant, target, book.enchantment(), book.level(),
                EnchantGate.Loss.SLOT, null);
            case PROTECTED -> gate.destroy(origin, applicant, target, book.enchantment(), book.level(),
                EnchantGate.Loss.WHITE_SCROLL, shielded);
            case PASS, REFUSED, CANCELLED -> true;
        });
        if (!plan.consumesBook()) {
            return new Applied(plan, target);
        }
        ItemState next = plan.next();
        ItemStack changed = next == null ? null : target.clone();
        if (next != null && !next.equals(view.state())
            && items.edit(changed, state -> next) != ItemAccess.Edit.CHANGED) {
            return pass(view, target);
        }
        applied.increment();
        return new Applied(plan, changed);
    }

    private static Applied pass(ItemView view, ItemStack target) {
        return new Applied(new BookApply.Plan(BookApply.Kind.PASS, view.state(), null, java.util.Map.of()), target);
    }
}
