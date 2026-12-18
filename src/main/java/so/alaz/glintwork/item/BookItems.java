package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.taffy.platform.Messages;

/** Makes enchantment books and applies one to an item. Call it on a thread that may touch the items. */
public final class BookItems {

    private final ItemAccess items;
    private final BookData bookData;
    private final Eligibility eligibility;
    private final Messages messages;
    private final Supplier<BookSettings> settings;
    private final DoubleSupplier roll;
    private final java.util.concurrent.atomic.LongAdder applied = new java.util.concurrent.atomic.LongAdder();

    /** The number of books used up since the plugin started. */
    public long applied() {
        return applied.sum();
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

    /**
     * What an application did.
     *
     * @param plan the decision
     * @param item what belongs in the slot of the item now; {@code null} when the item is gone
     */
    public record Applied(BookApply.Plan plan, @Nullable ItemStack item) {
    }

    /** A new book item. */
    public ItemStack create(Book book) {
        ItemStack item = new ItemStack(Material.BOOK);
        dress(item, book);
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    /**
     * A copy of the book item {@code item} that is the book {@code book}, with the name and the lore of that
     * book. The foreign book data of the copy is brought in line with it.
     */
    public ItemStack rewrite(ItemStack item, Book book) {
        ItemStack changed = item.clone();
        dress(changed, book);
        return changed;
    }

    private void dress(ItemStack item, Book book) {
        item.editPersistentDataContainer(data -> bookData.write(data, book));
        TagResolver[] tags = {
            Placeholder.component("name", name(book.enchantment())),
            Placeholder.unparsed("level", Roman.of(book.level())),
            Placeholder.unparsed("success", Integer.toString(book.success())),
            Placeholder.unparsed("destroy", Integer.toString(book.destroy())),
            Placeholder.component("description", description(book.enchantment())),
        };
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "book.name", tags));
        item.lore(messages.lines(null, "book.lore", tags));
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
     * to the item, the plan is {@link BookApply.Kind#PASS} and the book is not used up.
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
        BookApply.Plan plan = BookApply.plan(book, bookAmount, view.state(), target.getAmount(), verdict, creative,
            settings.get(), roll, after -> eligibility.free(after, vanilla, applicant));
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
