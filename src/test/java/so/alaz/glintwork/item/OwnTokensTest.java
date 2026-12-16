package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class OwnTokensTest {

    @Test
    void eachTokenKeyOfGlintworkMakesAnOwnToken() {
        for (NamespacedKey key : OwnTokens.KEYS) {
            MemoryData data = new MemoryData();
            data.set(key, PersistentDataType.INTEGER, 1);

            assertThat(OwnTokens.carries(data)).as(key.asString()).isTrue();
        }
        assertThat(OwnTokens.KEYS).containsExactlyInAnyOrder(BookData.BOOK, LostBookData.LOST_BOOK, DustData.DUST,
            ScrollData.SCROLL, ScramblerData.SCRAMBLER, SlotCrystalData.SLOT_CRYSTAL,
            ProtectionCrystalData.PROTECTION_CRYSTAL, XpBottleData.EXPERIENCE);
    }

    @Test
    void anItemWithOnlyForeignOrOtherGlintworkDataIsNoOwnToken() {
        MemoryData foreign = new MemoryData();
        foreign.set(new NamespacedKey("crazyenchantments", "experience"), PersistentDataType.INTEGER, 500);
        foreign.set(new NamespacedKey("crazyenchantments", "is_protections_crystal"), PersistentDataType.INTEGER, 1);
        foreign.set(new NamespacedKey(ItemData.NAMESPACE, "lore"), PersistentDataType.STRING, "lines");

        assertThat(OwnTokens.carries(foreign)).isFalse();
        assertThat(OwnTokens.carries(new MemoryData())).isFalse();
    }
}
