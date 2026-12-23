package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;

class ItemDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("otherplugin", "owner");
    private static final NamespacedKey CE_ENCHANTS = new NamespacedKey("crazyenchantments", "crazyenchants");
    private static final NamespacedKey CE_SLOTS = new NamespacedKey("crazyenchantments", "limit_reducer");
    private static final NamespacedKey CE_WHITE = new NamespacedKey("crazyenchantments", "white_scroll_protection");
    private static final NamespacedKey CE_CRYSTAL = new NamespacedKey("crazyenchantments", "isprotected");
    private static final NamespacedKey CE_BOOK = new NamespacedKey("crazyenchantments", "stored_enchantments");

    private final ItemData data = new ItemData(new CeItemFormat(CeAliases.load(), () -> false, CeLore.of(CeAliases.load())));
    private final MemoryData item = new MemoryData();

    private ItemState state() {
        return data.read(item).state();
    }

    @Test
    void anItemWithoutDataHoldsNothing() {
        item.set(OTHER, PersistentDataType.STRING, "someone");

        assertThat(data.read(item)).isEqualTo(ItemView.NONE);
        assertThat(data.read(item).writable()).isTrue();
    }

    @Test
    void anAddedEnchantmentReadsBack() {
        assertThat(data.write(item, ItemState.EMPTY.with("lifesteal", 2))).isTrue();

        ItemView view = data.read(item);
        assertThat(view.source()).isEqualTo(ItemView.Source.GLINTWORK);
        assertThat(view.state().enchants()).containsExactly(Map.entry("lifesteal", 2));
        assertThat(view.notes()).isEmpty();
        assertThat(item.get(ItemData.SCHEMA_KEY, PersistentDataType.INTEGER)).isEqualTo(ItemData.SCHEMA);
    }

    @Test
    void anEmptyStateTakesTheKeysOfTheCountSuffixAlong() {
        data.write(item, ItemState.EMPTY.with("lifesteal", 2));
        item.set(ItemData.SUFFIX, PersistentDataType.STRING, " [1]");
        item.set(ItemData.SUFFIX_OWN, PersistentDataType.BYTE, (byte) 1);
        item.set(OTHER, PersistentDataType.STRING, "someone");

        assertThat(data.write(item, ItemState.EMPTY.withWhiteScroll(true))).isTrue();
        assertThat(item.has(ItemData.SUFFIX)).isTrue();
        assertThat(data.write(item, ItemState.EMPTY)).isTrue();

        assertThat(item.snapshot()).containsOnlyKeys(OTHER);
    }

    @Test
    void anUpgradeReplacesTheLevel() {
        data.write(item, ItemState.EMPTY.with("lifesteal", 2).with("viper", 1));
        data.write(item, state().with("lifesteal", 5));

        assertThat(state().enchants()).containsOnly(Map.entry("lifesteal", 5), Map.entry("viper", 1));
    }

    @Test
    void aLevelAboveTheMaximumOfItsDefinitionIsKept() {
        data.write(item, ItemState.EMPTY.with("lifesteal", 1000));

        assertThat(state().level("lifesteal")).isEqualTo(1000);
    }

    @Test
    void aRemovalLeavesTheOthers() {
        data.write(item, ItemState.EMPTY.with("lifesteal", 2).with("viper", 1));
        data.write(item, state().without("lifesteal"));

        assertThat(state().enchants()).containsExactly(Map.entry("viper", 1));
        assertThat(state().level("lifesteal")).isZero();
    }

    @Test
    void removingTheLastEnchantmentLeavesNoGlintworkData() {
        item.set(OTHER, PersistentDataType.STRING, "someone");
        data.write(item, ItemState.EMPTY.with("lifesteal", 2));
        data.write(item, state().without("lifesteal"));

        assertThat(item.snapshot()).containsExactly(Map.entry(OTHER, "someone"));
        assertThat(data.read(item)).isEqualTo(ItemView.NONE);
    }

    @Test
    void anItemEmptiedOfEverythingHoldsNoDataAtAll() {
        data.write(item, ItemState.EMPTY.with("lifesteal", 2).withSlots(-1).withWhiteScroll(true).withCrystal(true));
        data.write(item, ItemState.EMPTY);

        assertThat(item.isEmpty()).isTrue();
    }

    @Test
    void slotsAndProtectionReadBackWithoutAnyEnchantment() {
        data.write(item, ItemState.EMPTY.withSlots(2).withCrystal(true));

        assertThat(state()).isEqualTo(new ItemState(Map.of(), 2, false, true));
        assertThat(item.has(ItemData.ENCHANTS)).isFalse();

        data.write(item, state().withCrystal(false).withWhiteScroll(true).withSlots(-3));
        assertThat(state()).isEqualTo(new ItemState(Map.of(), -3, true, false));

        data.write(item, state().withSlots(0));
        assertThat(item.has(ItemData.SLOTS)).isFalse();
        assertThat(state().whiteScroll()).isTrue();
    }

    @Test
    void anItemOfANewerSchemaIsUnchangedByEveryOperation() {
        MemoryData stored = new MemoryData();
        stored.set(new NamespacedKey("glintwork", "lifesteal"), PersistentDataType.INTEGER, 2);
        item.set(ItemData.SCHEMA_KEY, PersistentDataType.INTEGER, 2);
        item.set(ItemData.ENCHANTS, PersistentDataType.TAG_CONTAINER, stored);
        item.set(new NamespacedKey("glintwork", "something_new"), PersistentDataType.STRING, "x");
        item.set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"LifeSteal\":2}}");
        Map<NamespacedKey, Object> before = item.snapshot();

        ItemView view = data.read(item);
        assertThat(view.source()).isEqualTo(ItemView.Source.NEWER);
        assertThat(view.writable()).isFalse();
        assertThat(view.state()).isEqualTo(ItemState.EMPTY);
        assertThat(view.notes()).singleElement().asString().contains("schema 2");
        assertThat(data.write(item, ItemState.EMPTY.with("viper", 1))).isFalse();
        assertThat(data.write(item, ItemState.EMPTY.with("lifesteal", 3))).isFalse();
        assertThat(data.write(item, ItemState.EMPTY)).isFalse();
        assertThat(item.snapshot()).isEqualTo(before);
    }

    @Test
    void aSchemaThatIsNotANumberCountsAsNewer() {
        item.set(ItemData.SCHEMA_KEY, PersistentDataType.STRING, "two");

        assertThat(data.read(item).source()).isEqualTo(ItemView.Source.NEWER);
        assertThat(data.write(item, ItemState.EMPTY)).isFalse();
        assertThat(item.has(ItemData.SCHEMA_KEY)).isTrue();
    }

    @Test
    void anEmptiedItemThatCameFromCrazyEnchantmentsIsEmptyInBothFormats() {
        item.set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"LifeSteal\":2}}");
        item.set(CE_SLOTS, PersistentDataType.INTEGER, 1);
        item.set(CE_WHITE, PersistentDataType.BYTE, (byte) 1);
        item.set(CE_CRYSTAL, PersistentDataType.BYTE, (byte) 1);
        data.write(item, ItemState.EMPTY.with("lifesteal", 2));

        data.write(item, state().without("lifesteal"));

        assertThat(item.isEmpty()).isTrue();
        assertThat(data.read(item)).isEqualTo(ItemView.NONE);
    }

    @Test
    void emptyingAnItemLeavesCrazyEnchantmentsDataThatIsNotItemState() {
        item.set(CE_BOOK, PersistentDataType.STRING, "{\"name\":\"LifeSteal\"}");
        data.write(item, ItemState.EMPTY.withCrystal(true));
        data.write(item, ItemState.EMPTY);

        assertThat(item.snapshot()).containsOnlyKeys(CE_BOOK);
    }

    @Test
    void aReadChangesNothing() {
        item.set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"LifeSteal\":2}}");
        data.write(item, ItemState.EMPTY.with("lifesteal", 2).withSlots(1));
        Map<NamespacedKey, Object> before = item.snapshot();

        data.read(item);
        data.read(item);

        assertThat(item.snapshot()).isEqualTo(before);
    }

    @Test
    void entriesThatAreNotEnchantmentsAreSkippedAndNoted() {
        MemoryData stored = new MemoryData();
        stored.set(new NamespacedKey("glintwork", "viper"), PersistentDataType.INTEGER, 3);
        stored.set(new NamespacedKey("glintwork", "zero"), PersistentDataType.INTEGER, 0);
        stored.set(new NamespacedKey("glintwork", "text"), PersistentDataType.STRING, "3");
        stored.set(new NamespacedKey("elsewhere", "viper"), PersistentDataType.INTEGER, 3);
        stored.set(new NamespacedKey("glintwork", "bad-id"), PersistentDataType.INTEGER, 3);
        item.set(ItemData.ENCHANTS, PersistentDataType.TAG_CONTAINER, stored);

        ItemView view = data.read(item);

        assertThat(view.state().enchants()).containsExactly(Map.entry("viper", 3));
        assertThat(view.notes()).hasSize(4).allMatch(note -> note.contains("is not read"));
    }

    @Test
    void storedEnchantmentsOfTheWrongFormAreNoted() {
        item.set(ItemData.ENCHANTS, PersistentDataType.STRING, "viper");

        ItemView view = data.read(item);

        assertThat(view.source()).isEqualTo(ItemView.Source.GLINTWORK);
        assertThat(view.state()).isEqualTo(ItemState.EMPTY);
        assertThat(view.notes()).containsExactly("The stored enchantments are not a container, so they are not read.");
    }

    @Test
    void enchantmentsReadInTheOrderOfTheirIds() {
        data.write(item, ItemState.EMPTY.with("viper", 1).with("cactus", 1).with("lifesteal", 1));

        assertThat(state().enchants().keySet()).containsExactly("cactus", "lifesteal", "viper");
    }

    @Test
    void aStateRefusesALevelBelowOne() {
        assertThatThrownBy(() -> ItemState.EMPTY.with("viper", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ItemState.EMPTY.isEmpty()).isTrue();
        assertThat(ItemState.EMPTY.withSlots(1).isEmpty()).isFalse();
        assertThat(ItemState.EMPTY.withWhiteScroll(true).isEmpty()).isFalse();
        assertThat(ItemState.EMPTY.withCrystal(true).isEmpty()).isFalse();
    }

    @Test
    void anItemWithOnlyCrazyEnchantmentsStateSettles() {
        item.set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":3}}");
        item.set(CE_SLOTS, PersistentDataType.INTEGER, 1);

        assertThat(data.settles(item)).isTrue();
        ItemState held = state();
        data.write(item, held);

        assertThat(data.settles(item)).isFalse();
        assertThat(state()).isEqualTo(held).isEqualTo(ItemState.EMPTY.with("viper", 3).withSlots(-1));
        assertThat(item.has(CE_ENCHANTS)).isFalse();
        assertThat(item.has(CE_SLOTS)).isFalse();
    }

    @Test
    void anItemWrittenWhileMirroringSettlesOnceMirroringEnded() {
        AtomicBoolean mirrored = new AtomicBoolean(true);
        ItemData mirroring = new ItemData(new CeItemFormat(CeAliases.load(), mirrored::get,
            CeLore.of(CeAliases.load())));
        ItemState sword = ItemState.EMPTY.with("viper", 3).with("my_custom", 2).withCrystal(true);
        mirroring.write(item, sword);
        assertThat(item.has(ItemData.FOREIGN_KEY)).isTrue();
        assertThat(item.has(CE_CRYSTAL)).isTrue();

        mirrored.set(false);
        assertThat(mirroring.settles(item)).isTrue();
        mirroring.write(item, mirroring.read(item).state());

        assertThat(mirroring.settles(item)).isFalse();
        assertThat(mirroring.read(item).state()).isEqualTo(sword);
        assertThat(item.has(ItemData.FOREIGN_KEY)).isFalse();
        assertThat(item.has(CE_ENCHANTS)).isFalse();
        assertThat(item.has(CE_CRYSTAL)).isFalse();
    }

    @Test
    void aStampWhoseCrazyEnchantmentsDataIsGoneSettles() {
        data.write(item, ItemState.EMPTY.with("my_custom", 2));
        item.set(ItemData.FOREIGN_KEY, PersistentDataType.LONG, 42L);

        assertThat(data.settles(item)).isTrue();
        ItemState held = state();
        data.write(item, held);

        assertThat(data.settles(item)).isFalse();
        assertThat(state()).isEqualTo(held).isEqualTo(ItemState.EMPTY.with("my_custom", 2));
    }

    @Test
    void anItemWithoutCrazyEnchantmentsDataDoesNotSettle() {
        assertThat(data.settles(item)).isFalse();
        item.set(OTHER, PersistentDataType.STRING, "someone");
        item.set(CE_BOOK, PersistentDataType.STRING, "{\"name\":\"Viper\",\"success\":90,\"destroy\":10,\"level\":3}");
        assertThat(data.settles(item)).isFalse();

        data.write(item, ItemState.EMPTY.with("lifesteal", 2).withWhiteScroll(true));

        assertThat(data.settles(item)).isFalse();
    }

    @Test
    void anItemOfANewerSchemaNeverSettles() {
        item.set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":3}}");
        item.set(ItemData.SCHEMA_KEY, PersistentDataType.INTEGER, ItemData.SCHEMA + 1);

        assertThat(data.settles(item)).isFalse();
    }

    @Test
    void aFormatThatReadsNothingNeverSettlesWithoutAStamp() {
        ItemData plain = new ItemData(ForeignFormat.NONE);
        item.set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":3}}");

        assertThat(ForeignFormat.NONE.redundant(item)).isFalse();
        assertThat(plain.settles(item)).isFalse();
    }
}
