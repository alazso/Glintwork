package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Set;
import org.bukkit.NamespacedKey;

/**
 * Whether an item holds the data of a token in Glintwork's own format: a book, a lost book, a dust, a scroll, a
 * scrambler, a slot crystal, a protection crystal or a bottle of experience. A token that only another plugin's
 * data makes one is not.
 */
public final class OwnTokens {

    /** The keys that make an item a token in Glintwork's own format. */
    static final Set<NamespacedKey> KEYS = Set.of(BookData.BOOK, LostBookData.LOST_BOOK, DustData.DUST,
        ScrollData.SCROLL, ScramblerData.SCRAMBLER, SlotCrystalData.SLOT_CRYSTAL,
        ProtectionCrystalData.PROTECTION_CRYSTAL, XpBottleData.EXPERIENCE);

    private OwnTokens() {
    }

    /** Whether {@code data} holds one of {@link #KEYS}. */
    public static boolean carries(PersistentDataContainerView data) {
        return KEYS.stream().anyMatch(data::has);
    }
}
