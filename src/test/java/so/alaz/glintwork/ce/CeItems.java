package so.alaz.glintwork.ce;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.MemoryItem;

/** The captured CrazyEnchantments 2.9.0 items as in-memory item stacks. */
final class CeItems {

    /** The twelve CrazyEnchantments keys Glintwork reads. */
    static final List<NamespacedKey> READ_KEYS = List.of(CeItemFormat.ENCHANTS, CeItemFormat.SLOTS,
        CeItemFormat.WHITE_SCROLL, CeItemFormat.CRYSTAL, CeItemFormat.BOOK, CeItemFormat.DUST, CeItemFormat.SCROLL,
        CeItemFormat.LOST_BOOK, CeItemFormat.SCRAMBLER, CeItemFormat.PROTECTION_CRYSTAL, CeItemFormat.SLOT_CRYSTAL,
        CeItemFormat.EXPERIENCE);

    private CeItems() {
    }

    /** The names of the items a server with CrazyEnchantments 2.9.0 made, each with the folder it is in. */
    static List<String> captured() {
        List<String> names = new ArrayList<>();
        json("manifest.json").getAsJsonArray("items").forEach(name -> names.add("items/" + name.getAsString()));
        return names;
    }

    /** The item of the fixture {@code name}, such as {@code items/book}, with its material, amount, data and lore. */
    static MemoryItem fixture(String name) {
        JsonObject stored = json(name + ".json");
        MemoryData data = new MemoryData();
        for (JsonElement element : stored.getAsJsonArray("persistent-data")) {
            JsonObject entry = element.getAsJsonObject();
            NamespacedKey key = NamespacedKey.fromString(entry.get("key").getAsString());
            switch (entry.get("type").getAsString()) {
                case "string" -> data.set(key, PersistentDataType.STRING, entry.get("value").getAsString());
                case "byte" -> data.set(key, PersistentDataType.BYTE, entry.get("value").getAsByte());
                case "integer" -> data.set(key, PersistentDataType.INTEGER, entry.get("value").getAsInt());
                default -> throw new IllegalStateException(entry.toString());
            }
        }
        String material = stored.get("material").getAsString();
        MemoryItem item = new MemoryItem(
            Material.valueOf(material.substring(material.indexOf(':') + 1).toUpperCase(Locale.ROOT)),
            stored.get("amount").getAsInt(), data);
        if (stored.has("lore-plain")) {
            List<Component> lore = new ArrayList<>();
            stored.getAsJsonArray("lore-plain").forEach(line -> lore.add(Component.text(line.getAsString())));
            item.lore(lore);
        }
        return item;
    }

    private static JsonObject json(String path) {
        try (InputStream in = CeItems.class.getResourceAsStream("/ce/2.9.0/" + path);
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
