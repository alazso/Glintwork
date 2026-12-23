package so.alaz.glintwork.ce;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustData;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.LostBookData;
import so.alaz.glintwork.item.ProtectionCrystalData;
import so.alaz.glintwork.item.ScramblerData;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.ScrollData;
import so.alaz.glintwork.item.SlotCrystalData;
import so.alaz.glintwork.item.XpBottleData;

/**
 * Moves the CrazyEnchantments data of one item into Glintwork's own data. Only data Glintwork reads is moved, and
 * only when the item reads the same afterwards: every other key of the CrazyEnchantments namespace, an enchantment
 * entry with an unknown key and a value that cannot be read stay as they are. Stateless.
 */
public final class CeConversion {

    /** The source of the error a conversion that did not keep the data of an item is reported under. */
    public static final String SOURCE = "ce:finalize";

    private final CeItemFormat format;
    private final ItemData data;
    private final ItemAccess access;
    private final BooleanSupplier finalized;
    private final BiConsumer<String, Throwable> errors;
    private final BookData books;
    private final LostBookData lostBooks;
    private final DustData dusts;
    private final ScrollData scrolls;
    private final ScramblerData scramblers;
    private final SlotCrystalData slotCrystals;
    private final ProtectionCrystalData protectionCrystals;
    private final XpBottleData bottles;

    /**
     * @param format the CrazyEnchantments format, which no longer mirrors once {@code finalized} holds
     * @param data the reader of item state
     * @param access writes the state of an item and its lore
     * @param finalized whether the import is finalized, asked at each call
     * @param errors gets a conversion that did not keep the data of its item
     */
    public CeConversion(CeItemFormat format, ItemData data, ItemAccess access, BooleanSupplier finalized,
                        BiConsumer<String, Throwable> errors) {
        this.format = format;
        this.data = data;
        this.access = access;
        this.finalized = finalized;
        this.errors = errors;
        books = new BookData(format);
        lostBooks = new LostBookData(format);
        dusts = new DustData(format);
        scrolls = new ScrollData(format);
        scramblers = new ScramblerData(format);
        slotCrystals = new SlotCrystalData(format);
        protectionCrystals = new ProtectionCrystalData(format);
        bottles = new XpBottleData(format);
    }

    /** Whether {@link #tokens} would change {@code data}. */
    public boolean tokenPending(PersistentDataContainerView data) {
        return book(data) || lostBook(data) || dust(data) || scroll(data) || scrambler(data) || slotCrystal(data)
            || protectionCrystal(data) || bottle(data);
    }

    /**
     * Writes each CrazyEnchantments token the item is as Glintwork's own and removes its key. A token Glintwork
     * does not read as one of its own is left as it is.
     *
     * @return whether {@code data} changed
     */
    public boolean tokens(PersistentDataContainer data) {
        boolean changed = false;
        if (book(data)) {
            books.write(data, books.read(data).orElseThrow());
            data.remove(CeItemFormat.BOOK);
            changed = true;
        }
        if (lostBook(data)) {
            lostBooks.write(data, lostBooks.read(data).orElseThrow());
            data.remove(CeItemFormat.LOST_BOOK);
            changed = true;
        }
        if (dust(data)) {
            dusts.write(data, dusts.read(data).orElseThrow());
            data.remove(CeItemFormat.DUST);
            changed = true;
        }
        if (scroll(data)) {
            scrolls.write(data, scrolls.read(data).orElseThrow());
            data.remove(CeItemFormat.SCROLL);
            changed = true;
        }
        if (scrambler(data)) {
            scramblers.write(data);
            data.remove(CeItemFormat.SCRAMBLER);
            changed = true;
        }
        if (slotCrystal(data)) {
            slotCrystals.write(data);
            data.remove(CeItemFormat.SLOT_CRYSTAL);
            changed = true;
        }
        if (protectionCrystal(data)) {
            protectionCrystals.write(data);
            data.remove(CeItemFormat.PROTECTION_CRYSTAL);
            changed = true;
        }
        if (bottle(data)) {
            bottles.write(data, bottles.read(data).orElseThrow());
            data.remove(CeItemFormat.EXPERIENCE);
            changed = true;
        }
        return changed;
    }

    /** Whether {@link #convert} would give a copy. False for an empty item and before the finalize. */
    public boolean pending(@Nullable ItemStack item) {
        if (item == null || item.isEmpty() || !finalized.getAsBoolean()) {
            return false;
        }
        PersistentDataContainerView held = item.getPersistentDataContainer();
        return tokenPending(held) || data.settles(held);
    }

    /**
     * A converted copy of {@code item}, or {@code null} when it is left as it is. The item is not changed. The
     * copy holds the same state, is the same token, and has the amount and the material of {@code item}; a copy
     * that does not is reported and not given.
     */
    public @Nullable ItemStack convert(ItemStack item) {
        if (!pending(item)) {
            return null;
        }
        ItemState state = access.view(item).state();
        Reads reads = reads(item.getPersistentDataContainer());
        ItemStack copy = item.clone();
        boolean written = true;
        if (tokenPending(copy.getPersistentDataContainer())) {
            copy.editPersistentDataContainer(this::tokens);
        }
        if (data.settles(copy.getPersistentDataContainer())) {
            written = access.settle(copy) == ItemAccess.Edit.CHANGED;
        }
        if (written && access.view(copy).state().equals(state)
            && reads(copy.getPersistentDataContainer()).equals(reads) && copy.getAmount() == item.getAmount()
            && copy.getType() == item.getType() && !pending(copy)) {
            return copy;
        }
        errors.accept(SOURCE,
            new IllegalStateException("conversion of " + item.getType() + " did not keep its data"));
        return null;
    }

    private boolean book(PersistentDataContainerView data) {
        return format.book(data).isPresent() && books.read(data).isPresent();
    }

    private boolean lostBook(PersistentDataContainerView data) {
        return data.has(CeItemFormat.LOST_BOOK) && !data.has(LostBookData.LOST_BOOK)
            && lostBooks.read(data).filter(Ids::valid).isPresent();
    }

    private boolean dust(PersistentDataContainerView data) {
        return data.has(CeItemFormat.DUST) && !data.has(DustData.DUST) && dusts.read(data).isPresent();
    }

    private boolean scroll(PersistentDataContainerView data) {
        return data.has(CeItemFormat.SCROLL) && !data.has(ScrollData.SCROLL) && scrolls.read(data).isPresent();
    }

    private boolean scrambler(PersistentDataContainerView data) {
        return data.has(CeItemFormat.SCRAMBLER) && !data.has(ScramblerData.SCRAMBLER) && scramblers.read(data);
    }

    private boolean slotCrystal(PersistentDataContainerView data) {
        return data.has(CeItemFormat.SLOT_CRYSTAL) && !data.has(SlotCrystalData.SLOT_CRYSTAL)
            && slotCrystals.read(data);
    }

    private boolean protectionCrystal(PersistentDataContainerView data) {
        return data.has(CeItemFormat.PROTECTION_CRYSTAL) && !data.has(ProtectionCrystalData.PROTECTION_CRYSTAL)
            && protectionCrystals.read(data);
    }

    private boolean bottle(PersistentDataContainerView data) {
        return data.has(CeItemFormat.EXPERIENCE) && !data.has(XpBottleData.EXPERIENCE)
            && bottles.read(data).isPresent();
    }

    private Reads reads(PersistentDataContainerView data) {
        return new Reads(books.read(data), lostBooks.read(data), dusts.read(data), scrolls.read(data),
            scramblers.read(data), slotCrystals.read(data), protectionCrystals.read(data), bottles.read(data));
    }

    /** The token an item is to each of the eight readers. */
    private record Reads(Optional<Book> book, Optional<String> lostBook, Optional<Dust> dust,
                         Optional<Scroll> scroll, boolean scrambler, boolean slotCrystal,
                         boolean protectionCrystal, OptionalInt bottle) {
    }
}
