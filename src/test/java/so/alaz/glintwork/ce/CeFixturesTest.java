package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class CeFixturesTest {

    private static final String ROOT = "/ce/2.9.0/";

    @Test
    void theManifestNamesTheCapturedBuild() throws IOException {
        JsonObject manifest = read("manifest.json");

        assertThat(manifest.get("crazyenchantments-version").getAsString()).isEqualTo("2.9.0");
        assertThat(manifest.get("minecraft").getAsString()).isEqualTo("26.3");
        assertThat(manifest.get("namespace-of-plugin").getAsString()).isEqualTo("crazyenchantments");
        assertThat(manifest.getAsJsonArray("items")).hasSize(20);
        assertThat(manifest.getAsJsonArray("built")).hasSize(1);
    }

    @Test
    void everyCapturedItemIsPresentAndCarriesItsBytes() throws IOException {
        for (JsonElement name : read("manifest.json").getAsJsonArray("items")) {
            JsonObject item = read("items/" + name.getAsString() + ".json");

            assertThat(item.get("name").getAsString()).isEqualTo(name.getAsString());
            assertThat(item.get("material").getAsString()).startsWith("minecraft:");
            assertThat(Base64.getDecoder().decode(item.get("item-bytes-base64").getAsString())).isNotEmpty();
        }
    }

    @Test
    void theStoredKeysAreLowerCaseInTheCrazyEnchantmentsNamespace() throws IOException {
        TreeSet<String> keys = new TreeSet<>();
        for (JsonElement name : read("manifest.json").getAsJsonArray("items")) {
            keys.addAll(data("items/" + name.getAsString() + ".json").keySet());
        }

        assertThat(keys).containsExactly(
            "crazyenchantments:crazy_dust",
            "crazyenchantments:crazy_scroll",
            "crazyenchantments:crazyenchants",
            "crazyenchantments:experience",
            "crazyenchantments:is_protections_crystal",
            "crazyenchantments:isprotected",
            "crazyenchantments:isscrambler",
            "crazyenchantments:limit_reducer",
            "crazyenchantments:lost_book_type",
            "crazyenchantments:slot_crystal",
            "crazyenchantments:stored_enchantments",
            "crazyenchantments:white_scroll_protection");
    }

    @Test
    void theValuesHaveTheTypesCrazyEnchantmentsStores() throws IOException {
        JsonObject enchants = JsonParser.parseString(
            data("items/enchanted-item.json").get("crazyenchantments:crazyenchants").substring("string ".length()))
            .getAsJsonObject()
            .getAsJsonObject("enchants");
        assertThat(enchants.keySet()).containsExactlyInAnyOrder("Viper", "LifeSteal", "DoubleDamage");
        assertThat(enchants.get("Viper").getAsInt()).isEqualTo(3);

        assertThat(data("items/book.json")).containsEntry("crazyenchantments:stored_enchantments",
            "string {\"name\":\"Viper\",\"success\":90,\"destroy\":10,\"level\":3}");
        assertThat(data("items/dust-success.json")).containsEntry("crazyenchantments:crazy_dust",
            "string {\"name\":\"SuccessDust\",\"min\":2,\"max\":30,\"chance\":25}");
        assertThat(data("items/dust-failed.json")).isEmpty();
        assertThat(data("items/lost-book-legendary.json"))
            .containsEntry("crazyenchantments:lost_book_type", "string Legendary");
        assertThat(data("items/scroll-transmog.json"))
            .containsEntry("crazyenchantments:crazy_scroll", "string TransmogScroll");
        assertThat(data("items/white-scroll-protected-item.json"))
            .containsEntry("crazyenchantments:white_scroll_protection", "byte 1");
        assertThat(data("items/protection-crystal.json"))
            .containsEntry("crazyenchantments:is_protections_crystal", "byte 1");
        assertThat(data("items/crystal-protected-item.json"))
            .containsEntry("crazyenchantments:isprotected", "byte 1");
        assertThat(data("items/slot-crystal.json")).containsEntry("crazyenchantments:slot_crystal", "string ");
        assertThat(data("items/scrambler.json")).containsEntry("crazyenchantments:isscrambler", "byte 1");
        assertThat(data("items/limit-reducer-item.json"))
            .containsEntry("crazyenchantments:limit_reducer", "integer 1");
        assertThat(data("items/xp-bottle.json")).containsEntry("crazyenchantments:experience", "string 100");
    }

    @Test
    void theBuiltItemHoldsANegativeLimitReducer() throws IOException {
        assertThat(data("built/negative-limit-reducer-item.json"))
            .containsEntry("crazyenchantments:limit_reducer", "integer -1")
            .containsKey("crazyenchantments:crazyenchants");
    }

    @Test
    void theBuiltDataFilesHoldBothCooldownLayouts() throws IOException {
        assertThat(text("built/data-2.8.1.yml")).startsWith("Players:\n  069a79f4");
        assertThat(text("built/data-2.9.0.yml")).contains("\n069a79f4-44e9-4726-a5be-fca90e38aaf5:\n  GKitz:\n");
        assertThat(text("built/data-2.9.0-upgraded.yml"))
            .startsWith("Players:\n  069a79f4")
            .contains("\n61699b2e-d327-4a01-9f1e-0ea8c3f06bc6:\n  GKitz:\n");
    }

    private static Map<String, String> data(String path) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        for (JsonElement element : read(path).getAsJsonArray("persistent-data")) {
            JsonObject entry = element.getAsJsonObject();
            entries.put(entry.get("key").getAsString(),
                entry.get("type").getAsString() + " " + entry.get("value").getAsString());
        }
        return entries;
    }

    private static JsonObject read(String path) throws IOException {
        try (InputStream in = CeFixturesTest.class.getResourceAsStream(ROOT + path);
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static String text(String path) throws IOException {
        try (InputStream in = CeFixturesTest.class.getResourceAsStream(ROOT + path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }
}
