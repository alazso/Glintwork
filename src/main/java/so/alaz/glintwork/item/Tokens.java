package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Whether an item is a token that no station, recipe or plain use may use up: a book, a lost book, a dust, a scroll,
 * a scrambler, a slot crystal, a protection crystal or a bottle of experience, in Glintwork's format or in the
 * foreign format, or any other item the foreign format calls one of its tokens. The material of the item plays no
 * part. Stateless and safe to call from any thread that may touch the item.
 */
public final class Tokens implements Predicate<@Nullable ItemStack> {

    private final ForeignFormat foreign;
    private final BookData books;
    private final LostBookData lostBooks;
    private final DustData dusts;
    private final ScrollData scrolls;
    private final ScramblerData scramblers;
    private final SlotCrystalData slotCrystals;
    private final ProtectionCrystalData protectionCrystals;
    private final XpBottleData bottles;

    /** @param foreign the format of another plugin to read */
    public Tokens(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
        books = new BookData(foreign);
        lostBooks = new LostBookData(foreign);
        dusts = new DustData(foreign);
        scrolls = new ScrollData(foreign);
        scramblers = new ScramblerData(foreign);
        slotCrystals = new SlotCrystalData(foreign);
        protectionCrystals = new ProtectionCrystalData(foreign);
        bottles = new XpBottleData(foreign);
    }

    /** Whether {@code item} is a token. An empty or absent item is none. */
    @Override
    public boolean test(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && holds(item.getPersistentDataContainer());
    }

    /** Whether an item with the data {@code data} is a token. */
    public boolean holds(PersistentDataContainerView data) {
        return books.read(data).isPresent() || lostBooks.read(data).isPresent() || dusts.read(data).isPresent()
            || scrolls.read(data).isPresent() || scramblers.read(data) || slotCrystals.read(data)
            || protectionCrystals.read(data) || bottles.read(data).isPresent() || foreign.token(data).isPresent();
    }
}
