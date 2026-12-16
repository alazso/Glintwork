package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;

class TokensTest {

    private final CeItemFormat format = new CeItemFormat(CeAliases.load(), () -> false, CeLore.of(CeAliases.load()));
    private final Tokens tokens = new Tokens(format);

    @Test
    void aGlintworkBookAndLostBookAreTokens() {
        assertThat(tokens.test(stack(Material.BOOK, data -> new BookData(format).write(data,
            new Book("viper", 3, 90, 10))))).isTrue();
        assertThat(tokens.test(stack(Material.BOOK, data -> new LostBookData(format).write(data, "legendary"))))
            .isTrue();
    }

    @Test
    void eachGlintworkDustIsAToken() {
        for (Dust dust : new Dust[] {new Dust(Dust.Kind.SUCCESS, 25), new Dust(Dust.Kind.DESTROY, 5),
            new Dust(Dust.Kind.MYSTERY, 30), Dust.FAILED}) {
            assertThat(tokens.test(stack(DustItems.material(dust.kind()),
                data -> new DustData(format).write(data, dust)))).as(dust.toString()).isTrue();
        }
    }

    @Test
    void eachGlintworkScrollIsAToken() {
        for (Scroll scroll : Scroll.values()) {
            assertThat(tokens.test(stack(ScrollItems.material(scroll),
                data -> new ScrollData(format).write(data, scroll)))).as(scroll.id()).isTrue();
        }
    }

    @Test
    void aGlintworkScramblerCrystalAndBottleAreTokens() {
        assertThat(tokens.test(stack(ScramblerItems.MATERIAL, data -> new ScramblerData(format).write(data))))
            .isTrue();
        assertThat(tokens.test(stack(SlotCrystalItems.MATERIAL, data -> new SlotCrystalData(format).write(data))))
            .isTrue();
        assertThat(tokens.test(stack(ProtectionCrystalItems.MATERIAL,
            data -> new ProtectionCrystalData(format).write(data)))).isTrue();
        assertThat(tokens.test(stack(XpBottleItems.MATERIAL, data -> new XpBottleData(format).write(data, 500))))
            .isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "book, BOOK",
        "lost-book-common, BOOK",
        "lost-book-legendary, BOOK",
        "dust-success, GLOWSTONE_DUST",
        "dust-destroy, REDSTONE",
        "dust-mystery, BLAZE_POWDER",
        "scroll-white, PAPER",
        "scroll-black, BLACK_DYE",
        "scroll-transmog, AMETHYST_SHARD",
        "scrambler, SUNFLOWER",
        "slot-crystal, PRISMARINE_CRYSTALS",
        "protection-crystal, ECHO_SHARD",
        "xp-bottle, EXPERIENCE_BOTTLE"})
    void eachCrazyEnchantmentsTokenIsAToken(String name, Material material) throws IOException {
        assertThat(tokens.test(stack(material, fixture(name)))).isTrue();
    }

    @Test
    void aCrazyEnchantmentsBookOfAnUnknownEnchantmentIsAToken() {
        ItemStack book = stack(Material.BOOK, data -> data.set(new NamespacedKey(CeItemFormat.NAMESPACE,
            "stored_enchantments"), PersistentDataType.STRING,
            "{\"name\":\"NoSuchEnchantment\",\"success\":90,\"destroy\":10,\"level\":3}"));

        assertThat(new BookData(format).read(book.getPersistentDataContainer())).isEmpty();
        assertThat(tokens.test(book)).isTrue();
    }

    @Test
    void vanillaItemsAreNoTokens() throws IOException {
        assertThat(tokens.test(stack(Material.DIRT, data -> { }))).isFalse();
        assertThat(tokens.test(stack(Material.EXPERIENCE_BOTTLE, data -> { }))).isFalse();
        assertThat(tokens.test(stack(Material.ECHO_SHARD, data -> { }))).isFalse();
        assertThat(tokens.test(stack(Material.BLACK_DYE, data -> { }))).isFalse();
        assertThat(tokens.test(stack(Material.ENCHANTED_BOOK, data -> { }))).isFalse();
        assertThat(tokens.test(stack(Material.DIAMOND_SWORD, fixture("enchanted-item")))).isFalse();
        assertThat(tokens.test(stack(Material.GUNPOWDER, fixture("dust-failed")))).isFalse();
    }

    @Test
    void anAbsentOrEmptyItemIsNoToken() {
        ItemStack empty = mock(ItemStack.class);
        when(empty.isEmpty()).thenReturn(true);

        assertThat(tokens.test(null)).isFalse();
        assertThat(tokens.test(empty)).isFalse();
    }

    private static ItemStack stack(Material material, Consumer<MemoryData> write) {
        MemoryData data = new MemoryData();
        write.accept(data);
        return stack(material, data);
    }

    private static ItemStack stack(Material material, MemoryData data) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(material);
        when(stack.getPersistentDataContainer()).thenReturn(data);
        return stack;
    }

    private static MemoryData fixture(String name) throws IOException {
        MemoryData item = new MemoryData();
        try (InputStream in = TokensTest.class.getResourceAsStream("/ce/2.9.0/items/" + name + ".json");
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement element : json.getAsJsonArray("persistent-data")) {
                JsonObject entry = element.getAsJsonObject();
                NamespacedKey key = NamespacedKey.fromString(entry.get("key").getAsString());
                switch (entry.get("type").getAsString()) {
                    case "string" -> item.set(key, PersistentDataType.STRING, entry.get("value").getAsString());
                    case "byte" -> item.set(key, PersistentDataType.BYTE, entry.get("value").getAsByte());
                    case "integer" -> item.set(key, PersistentDataType.INTEGER, entry.get("value").getAsInt());
                    default -> throw new IllegalStateException(entry.toString());
                }
            }
        }
        return item;
    }
}
