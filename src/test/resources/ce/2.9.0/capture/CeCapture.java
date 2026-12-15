import com.badbones69.crazyenchantments.paper.CrazyEnchantments;
import com.badbones69.crazyenchantments.paper.api.builders.types.tinkerer.TinkererManager;
import com.badbones69.crazyenchantments.paper.api.enums.Dust;
import com.badbones69.crazyenchantments.paper.api.enums.Scrolls;
import com.badbones69.crazyenchantments.paper.api.objects.CEBook;
import com.badbones69.crazyenchantments.paper.api.objects.Category;
import com.badbones69.crazyenchantments.paper.controllers.settings.EnchantmentBookSettings;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.ryderbelserion.common.api.enums.Files;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class CeCapture extends JavaPlugin {

    private static final Map<String, PersistentDataType<?, ?>> TYPES = new LinkedHashMap<>();

    static {
        TYPES.put("string", PersistentDataType.STRING);
        TYPES.put("byte", PersistentDataType.BYTE);
        TYPES.put("short", PersistentDataType.SHORT);
        TYPES.put("integer", PersistentDataType.INTEGER);
        TYPES.put("long", PersistentDataType.LONG);
        TYPES.put("float", PersistentDataType.FLOAT);
        TYPES.put("double", PersistentDataType.DOUBLE);
        TYPES.put("byte_array", PersistentDataType.BYTE_ARRAY);
        TYPES.put("integer_array", PersistentDataType.INTEGER_ARRAY);
        TYPES.put("tag_container", PersistentDataType.TAG_CONTAINER);
    }

    private final Map<String, String> made = new TreeMap<>();
    private final Map<String, String> built = new TreeMap<>();
    private Path out;
    private int failed;

    @Override
    public void onEnable() {
        out = getDataFolder().toPath().resolve("out");
        try {
            java.nio.file.Files.createDirectories(out.resolve("items"));
            java.nio.file.Files.createDirectories(out.resolve("built"));
            capture();
        } catch (Throwable error) {
            failed++;
            getLogger().log(Level.SEVERE, "CAPTURE FAIL threw", error);
        }
        getLogger().info("CAPTURE done, items " + made.size() + ", built " + built.size() + ", failed " + failed);
    }

    private interface Maker {
        ItemStack make() throws Exception;
    }

    private void save(String name, String how, Maker maker) {
        save("items", made, name, how, maker);
    }

    private void save(String folder, Map<String, String> list, String name, String how, Maker maker) {
        try {
            ItemStack item = maker.make();
            JsonObject json = new JsonObject();
            json.addProperty("name", name);
            json.addProperty("made-by", how);
            json.addProperty("material", item.getType().getKey().toString());
            json.addProperty("amount", item.getAmount());
            JsonArray keys = new JsonArray();
            PersistentDataContainerView data = item.getPersistentDataContainer();
            for (NamespacedKey key : new java.util.TreeSet<>(data.getKeys())) {
                JsonObject entry = new JsonObject();
                entry.addProperty("key", key.toString());
                for (Map.Entry<String, PersistentDataType<?, ?>> type : TYPES.entrySet()) {
                    if (data.has(key, type.getValue())) {
                        entry.addProperty("type", type.getKey());
                        Object value = data.get(key, type.getValue());
                        if (value instanceof Number number) {
                            entry.addProperty("value", number);
                        } else {
                            entry.addProperty("value", String.valueOf(value));
                        }
                        break;
                    }
                }
                keys.add(entry);
            }
            json.add("persistent-data", keys);
            Component shown = item.getData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_NAME);
            if (shown != null) {
                json.addProperty("custom-name-plain", PlainTextComponentSerializer.plainText().serialize(shown));
                json.addProperty("custom-name-json", GsonComponentSerializer.gson().serialize(shown));
            }
            JsonArray plain = new JsonArray();
            JsonArray rich = new JsonArray();
            if (item.lore() != null) {
                for (Component line : item.lore()) {
                    plain.add(PlainTextComponentSerializer.plainText().serialize(line));
                    rich.add(GsonComponentSerializer.gson().serialize(line));
                }
            }
            json.add("lore-plain", plain);
            json.add("lore-json", rich);
            json.addProperty("components", item.hasItemMeta() ? item.getItemMeta().getAsComponentString() : "[]");
            json.addProperty("item-bytes-base64", Base64.getEncoder().encodeToString(item.serializeAsBytes()));
            java.nio.file.Files.writeString(out.resolve(folder).resolve(name + ".json"),
                new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json) + "\n",
                StandardCharsets.UTF_8);
            list.put(name, keys.toString());
            getLogger().info("CAPTURE ok   " + name + " " + keys);
        } catch (Throwable error) {
            failed++;
            getLogger().log(Level.SEVERE, "CAPTURE FAIL " + name, error);
        }
    }

    private void capture() throws Exception {
        CrazyEnchantments ce = CrazyEnchantments.getPlugin();
        EnchantmentBookSettings books = ce.getPlatform().getBookSettings();
        Audience viewer = Bukkit.getConsoleSender();

        Maker sword = () -> {
            ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
            books.addEnchantment(item, books.getEnchantmentFromName("Viper"), 3);
            books.addEnchantment(item, books.getEnchantmentFromName("LifeSteal"), 2);
            books.addEnchantment(item, books.getEnchantmentFromName("DoubleDamage"), 1);
            return item;
        };
        save("enchanted-item", "EnchantmentBookSettings.addEnchantment x3 on a diamond sword: Viper 3, LifeSteal 2,"
            + " DoubleDamage 1", sword);
        save("book", "new CEBook(Viper, level 3, amount 1, destroyRate 10, successRate 90).buildBook(console)",
            () -> new CEBook(books.getEnchantmentFromName("Viper"), 3, 1, 10, 90).buildBook(viewer));
        for (Category category : books.getCategories()) {
            save("lost-book-" + category.getName().toLowerCase(java.util.Locale.ROOT),
                "category.getLostBook().getLostBook(category, 1).build(console) for category " + category.getName(),
                () -> category.getLostBook().getLostBook(category, 1).build(viewer));
        }
        save("dust-success", "Dust.SUCCESS_DUST.getDust(console, 25, 1)", () -> Dust.SUCCESS_DUST.getDust(viewer, 25, 1));
        save("dust-destroy", "Dust.DESTROY_DUST.getDust(console, 5, 1)", () -> Dust.DESTROY_DUST.getDust(viewer, 5, 1));
        save("dust-mystery", "Dust.MYSTERY_DUST.getDust(console, 30, 1)", () -> Dust.MYSTERY_DUST.getDust(viewer, 30, 1));
        save("dust-failed", "Dust.FAILED_DUST.getDust(console, 0, 1)", () -> Dust.FAILED_DUST.getDust(viewer, 0, 1));
        save("scroll-black", "Scrolls.BLACK_SCROLL.getScroll(console, 1)", () -> Scrolls.BLACK_SCROLL.getScroll(viewer, 1));
        save("scroll-white", "Scrolls.WHITE_SCROLL.getScroll(console, 1)", () -> Scrolls.WHITE_SCROLL.getScroll(viewer, 1));
        save("scroll-transmog", "Scrolls.TRANSMOG_SCROLL.getScroll(console, 1)",
            () -> Scrolls.TRANSMOG_SCROLL.getScroll(viewer, 1));
        save("white-scroll-protected-item", "Scrolls.addWhiteScrollProtection on the enchanted sword",
            () -> Scrolls.addWhiteScrollProtection(sword.make()));
        save("protection-crystal", "ProtectionCrystalSettings.getCrystal(console, 1)",
            () -> ce.getCrazyManager().getProtectionCrystalSettings().getCrystal(viewer, 1));
        save("crystal-protected-item", "ProtectionCrystalSettings.addProtection on the enchanted sword",
            () -> ce.getCrazyManager().getProtectionCrystalSettings().addProtection(sword.make()));
        save("slot-crystal", "CrazyItems.getSlotCrystal(null player, 1)",
            () -> ce.getPlatform().getCrazyItems().getSlotCrystal((Player) null, 1));
        save("scrambler", "CrazyItems.getScramblers(null player, 1)",
            () -> ce.getPlatform().getCrazyItems().getScramblers((Player) null, 1));
        save("limit-reducer-item", "CrazyManager.changeEnchantmentLimiter(enchanted sword, 1)",
            () -> ce.getCrazyManager().changeEnchantmentLimiter(sword.make(), 1));
        save("xp-bottle", "TinkererManager.getXPBottle(console, \"100\", Tinker.yml)",
            () -> TinkererManager.getXPBottle(viewer, "100", Files.TINKER.getConfiguration()));
        save("built", built, "negative-limit-reducer-item", "Not made by 2.9.0 code: the enchanted sword with"
            + " Limit_Reducer set to -1 by hand through NamespacedKey(CrazyEnchantments, \"Limit_Reducer\"), as"
            + " CE 2.2.8 to 2.7.2 stored one slot crystal use", () -> {
                ItemStack item = sword.make();
                item.editPersistentDataContainer(data -> data.set(new NamespacedKey(ce, "Limit_Reducer"),
                    PersistentDataType.INTEGER, -1));
                return item;
            });

        JsonObject manifest = new JsonObject();
        manifest.addProperty("crazyenchantments-version", ce.getPluginMeta().getVersion());
        manifest.addProperty("server", Bukkit.getName() + " " + Bukkit.getVersion());
        manifest.addProperty("minecraft", Bukkit.getMinecraftVersion());
        manifest.addProperty("data-version", Bukkit.getUnsafe().getDataVersion());
        manifest.addProperty("java", System.getProperty("java.version"));
        manifest.addProperty("namespace-of-plugin", new NamespacedKey(ce, "x").getNamespace());
        JsonArray names = new JsonArray();
        made.keySet().forEach(names::add);
        manifest.add("items", names);
        JsonArray builtNames = new JsonArray();
        built.keySet().forEach(builtNames::add);
        manifest.add("built", builtNames);
        java.nio.file.Files.writeString(out.resolve("manifest.json"),
            new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(manifest) + "\n",
            StandardCharsets.UTF_8);
    }
}
