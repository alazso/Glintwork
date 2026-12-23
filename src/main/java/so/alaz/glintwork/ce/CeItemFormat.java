package so.alaz.glintwork.ce;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.ForeignFormat;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Scroll;

/**
 * The data CrazyEnchantments 2.x keeps on an item, read as item state and written as its mirror.
 *
 * <p>Enchanted items hold {@code crazyenchants}, a string of JSON {@code {"enchants":{"<key>":<level>}}}; the
 * signed whole number {@code limit_reducer}, the number of slots lost; and the flags
 * {@code white_scroll_protection} and {@code isprotected}, where presence is the test. Books hold
 * {@code stored_enchantments}, a string of JSON {@code {"name","success","destroy","level"}}. Lost books hold
 * {@code lost_book_type}, the name of a category, which is read in lower case as a category id. Dust holds
 * {@code crazy_dust}, a string of JSON whose {@code name} is {@code SuccessDust}, {@code DestroyDust} or
 * {@code MysteryDust} and whose {@code chance} is the percent of the dust. Failed dust holds no data. Scrolls
 * hold {@code crazy_scroll}, the text {@code WhiteScroll}, {@code BlackScroll} or {@code TransmogScroll}.
 * Scramblers hold {@code isscrambler}, slot crystals {@code slot_crystal} and protection crystals
 * {@code is_protections_crystal}, where presence is the test. Bottles of experience hold {@code experience}, the
 * points as text.
 *
 * <p>An enchantment key the alias table does not hold is never read as state and never removed. A
 * {@code crazyenchants} value that cannot be read is kept as it is. A success or destroy percent of a book outside
 * 0 to 100 is read as the nearest of 0 and 100, and the stored text keeps it.
 *
 * <p>{@link CeConversion} removes the key of a book, a lost book, a dust, a scroll, a scrambler, a slot crystal,
 * a protection crystal and a bottle of experience once the item holds the same token as Glintwork data.
 */
public final class CeItemFormat implements ForeignFormat {

    /** The namespace of every CrazyEnchantments key. */
    public static final String NAMESPACE = "crazyenchantments";

    static final NamespacedKey ENCHANTS = new NamespacedKey(NAMESPACE, "crazyenchants");
    static final NamespacedKey SLOTS = new NamespacedKey(NAMESPACE, "limit_reducer");
    static final NamespacedKey WHITE_SCROLL = new NamespacedKey(NAMESPACE, "white_scroll_protection");
    static final NamespacedKey CRYSTAL = new NamespacedKey(NAMESPACE, "isprotected");
    static final NamespacedKey BOOK = new NamespacedKey(NAMESPACE, "stored_enchantments");
    static final NamespacedKey DUST = new NamespacedKey(NAMESPACE, "crazy_dust");
    static final NamespacedKey SCROLL = new NamespacedKey(NAMESPACE, "crazy_scroll");
    static final NamespacedKey LOST_BOOK = new NamespacedKey(NAMESPACE, "lost_book_type");
    static final NamespacedKey SCRAMBLER = new NamespacedKey(NAMESPACE, "isscrambler");
    static final NamespacedKey PROTECTION_CRYSTAL = new NamespacedKey(NAMESPACE, "is_protections_crystal");
    static final NamespacedKey SLOT_CRYSTAL = new NamespacedKey(NAMESPACE, "slot_crystal");
    static final NamespacedKey EXPERIENCE = new NamespacedKey(NAMESPACE, "experience");

    private final CeAliases aliases;
    private final BooleanSupplier mirrored;
    private final CeLore lore;

    /**
     * @param aliases maps the enchantment keys of CrazyEnchantments to Glintwork ids
     * @param mirrored whether a write keeps the CrazyEnchantments data in step, asked at each write
     * @param lore recognises the lore lines CrazyEnchantments wrote
     */
    public CeItemFormat(CeAliases aliases, BooleanSupplier mirrored, CeLore lore) {
        this.aliases = aliases;
        this.mirrored = mirrored;
        this.lore = lore;
    }

    @Override
    public boolean present(PersistentDataContainerView data) {
        return data.has(ENCHANTS) || data.has(SLOTS) || data.has(WHITE_SCROLL) || data.has(CRYSTAL);
    }

    @Override
    public Held read(PersistentDataContainerView data) {
        List<String> notes = new ArrayList<>();
        Map<String, Integer> enchants = new LinkedHashMap<>();
        Map<String, JsonElement> entries = entries(data, notes);
        boolean readable = entries != null;
        for (Map.Entry<String, JsonElement> entry : (readable ? entries : Map.<String, JsonElement>of()).entrySet()) {
            Optional<String> id = aliases.id(entry.getKey());
            Integer level = whole(entry.getValue());
            if (id.isEmpty()) {
                notes.add("The CrazyEnchantments enchantment " + entry.getKey() + " (level " + entry.getValue()
                    + ") is unknown to Glintwork. It stays on the item and does nothing.");
            } else if (level == null || level < 1) {
                notes.add("The CrazyEnchantments enchantment " + entry.getKey() + " has the level "
                    + entry.getValue() + ", which is not a level of 1 or more, so it is not read.");
            } else {
                enchants.merge(id.get(), level, Math::max);
            }
        }
        Integer lost = data.has(SLOTS, PersistentDataType.INTEGER) ? data.get(SLOTS, PersistentDataType.INTEGER)
            : null;
        int slots = lost == null ? 0 : lost == Integer.MIN_VALUE ? Integer.MAX_VALUE : -lost;
        return new Held(new ItemState(enchants, slots, data.has(WHITE_SCROLL), data.has(CRYSTAL)), readable, notes);
    }

    @Override
    public boolean redundant(PersistentDataContainerView data) {
        Map<String, JsonElement> entries = entries(data, new ArrayList<>());
        if (entries == null || data.has(SLOTS) && !data.has(SLOTS, PersistentDataType.INTEGER)) {
            return false;
        }
        boolean known = false;
        for (Map.Entry<String, JsonElement> entry : entries.entrySet()) {
            if (aliases.id(entry.getKey()).isPresent()) {
                Integer level = whole(entry.getValue());
                if (level == null || level < 1) {
                    return false;
                }
                known = true;
            }
        }
        return known || data.has(ENCHANTS) && entries.isEmpty() || data.has(SLOTS) || data.has(WHITE_SCROLL)
            || data.has(CRYSTAL);
    }

    @Override
    public long stamp(PersistentDataContainerView data) {
        String raw = data.has(ENCHANTS, PersistentDataType.STRING) ? data.get(ENCHANTS, PersistentDataType.STRING)
            : data.has(ENCHANTS) ? "?" : "";
        String lost = data.has(SLOTS, PersistentDataType.INTEGER)
            ? String.valueOf(data.get(SLOTS, PersistentDataType.INTEGER)) : data.has(SLOTS) ? "?" : "";
        return hash(raw + '\n' + lost + '\n' + (data.has(WHITE_SCROLL) ? 'w' : '-')
            + (data.has(CRYSTAL) ? 'c' : '-'));
    }

    @Override
    public ItemState merge(ItemState own, ItemState foreign, boolean mirrored) {
        Map<String, Integer> enchants = new LinkedHashMap<>();
        if (!mirrored) {
            enchants.putAll(own.enchants());
            enchants.putAll(foreign.enchants());
            return new ItemState(enchants, sum(own.slots(), foreign.slots()),
                own.whiteScroll() || foreign.whiteScroll(), own.crystal() || foreign.crystal());
        }
        own.enchants().forEach((id, level) -> {
            if (aliases.key(id).isEmpty()) {
                enchants.put(id, level);
            } else if (foreign.level(id) > 0) {
                enchants.put(id, foreign.level(id));
            }
        });
        foreign.enchants().forEach(enchants::putIfAbsent);
        int slots = own.slots() > 0 ? sum(own.slots(), foreign.slots()) : foreign.slots();
        return new ItemState(enchants, slots, foreign.whiteScroll(), foreign.crystal());
    }

    @Override
    public boolean mirror(PersistentDataContainer data, ItemState state) {
        boolean write = mirrored.getAsBoolean() && !state.isEmpty();
        JsonObject enchants = new JsonObject();
        if (write) {
            state.enchants().forEach((id, level) ->
                aliases.key(id).ifPresent(key -> enchants.addProperty(key, level)));
        }
        Map<String, JsonElement> stored = entries(data, new ArrayList<>());
        if (stored != null) {
            stored.forEach((key, level) -> {
                if (aliases.id(key).isEmpty()) {
                    enchants.add(key, level);
                }
            });
        }
        boolean unreadable = stored == null && data.has(ENCHANTS);
        if (!unreadable && enchants.size() == 0) {
            data.remove(ENCHANTS);
        } else if (!unreadable) {
            JsonObject root = new JsonObject();
            root.add("enchants", enchants);
            data.set(ENCHANTS, PersistentDataType.STRING, root.toString());
        }
        if (write && state.slots() < 0) {
            data.set(SLOTS, PersistentDataType.INTEGER,
                state.slots() == Integer.MIN_VALUE ? Integer.MAX_VALUE : -state.slots());
        } else {
            data.remove(SLOTS);
        }
        flag(data, WHITE_SCROLL, write && state.whiteScroll());
        flag(data, CRYSTAL, write && state.crystal());
        return write;
    }

    @Override
    public Optional<Book> book(PersistentDataContainerView data) {
        JsonObject stored = object(data, BOOK);
        if (stored == null || !(stored.get("name") instanceof JsonPrimitive name)) {
            return Optional.empty();
        }
        Optional<String> id = aliases.id(name.getAsString());
        Integer level = whole(stored.get("level"));
        Integer success = whole(stored.get("success"));
        Integer destroy = whole(stored.get("destroy"));
        if (id.isEmpty() || level == null || success == null || destroy == null || level < 1) {
            return Optional.empty();
        }
        return Optional.of(new Book(id.get(), level, percent(success), percent(destroy)));
    }

    @Override
    public long bookStamp(PersistentDataContainerView data) {
        return hash(data.has(BOOK, PersistentDataType.STRING) ? data.get(BOOK, PersistentDataType.STRING)
            : data.has(BOOK) ? "?" : "");
    }

    @Override
    public boolean mirrorBook(PersistentDataContainer data, Book book) {
        Optional<String> key = mirrored.getAsBoolean() ? aliases.key(book.enchantment()) : Optional.empty();
        if (key.isEmpty()) {
            data.remove(BOOK);
            return false;
        }
        JsonObject stored = new JsonObject();
        stored.addProperty("name", key.get());
        stored.addProperty("success", book.success());
        stored.addProperty("destroy", book.destroy());
        stored.addProperty("level", book.level());
        data.set(BOOK, PersistentDataType.STRING, stored.toString());
        return true;
    }

    @Override
    public Optional<String> lostBook(PersistentDataContainerView data) {
        return data.has(LOST_BOOK, PersistentDataType.STRING)
            ? Optional.of(data.get(LOST_BOOK, PersistentDataType.STRING).toLowerCase(Locale.ROOT)) : Optional.empty();
    }

    @Override
    public Optional<Dust> dust(PersistentDataContainerView data) {
        JsonObject stored = object(data, DUST);
        Integer percent = stored == null ? null : whole(stored.get("chance"));
        if (percent == null) {
            return Optional.empty();
        }
        return switch (text(stored.get("name"))) {
            case "SuccessDust" -> Dust.of(Dust.Kind.SUCCESS, percent);
            case "DestroyDust" -> Dust.of(Dust.Kind.DESTROY, percent);
            case "MysteryDust" -> Dust.of(Dust.Kind.MYSTERY, percent);
            default -> Optional.empty();
        };
    }

    @Override
    public Optional<Scroll> scroll(PersistentDataContainerView data) {
        if (!data.has(SCROLL, PersistentDataType.STRING)) {
            return Optional.empty();
        }
        return switch (data.get(SCROLL, PersistentDataType.STRING)) {
            case "WhiteScroll" -> Optional.of(Scroll.WHITE);
            case "BlackScroll" -> Optional.of(Scroll.BLACK);
            case "TransmogScroll" -> Optional.of(Scroll.TRANSMOG);
            default -> Optional.empty();
        };
    }

    @Override
    public boolean scrambler(PersistentDataContainerView data) {
        return data.has(SCRAMBLER);
    }

    @Override
    public boolean slotCrystal(PersistentDataContainerView data) {
        return data.has(SLOT_CRYSTAL);
    }

    @Override
    public boolean protectionCrystal(PersistentDataContainerView data) {
        return data.has(PROTECTION_CRYSTAL);
    }

    @Override
    public OptionalInt experience(PersistentDataContainerView data) {
        if (!data.has(EXPERIENCE, PersistentDataType.STRING)) {
            return OptionalInt.empty();
        }
        try {
            int points = Integer.parseInt(data.get(EXPERIENCE, PersistentDataType.STRING).strip());
            return points > 0 ? OptionalInt.of(points) : OptionalInt.empty();
        } catch (NumberFormatException notANumber) {
            return OptionalInt.empty();
        }
    }

    /** The CrazyEnchantments token the item is. */
    public Optional<CeToken> ceToken(PersistentDataContainerView data) {
        JsonObject book = object(data, BOOK);
        if (book != null) {
            return Optional.of(new CeToken(CeToken.Kind.BOOK, text(book.get("name")), orZero(book.get("level")),
                orZero(book.get("success")), orZero(book.get("destroy"))));
        }
        JsonObject dust = object(data, DUST);
        if (dust != null) {
            return Optional.of(new CeToken(CeToken.Kind.DUST, text(dust.get("name")), orZero(dust.get("chance")),
                orZero(dust.get("min")), orZero(dust.get("max"))));
        }
        if (data.has(SCROLL, PersistentDataType.STRING)) {
            return Optional.of(CeToken.of(CeToken.Kind.SCROLL, data.get(SCROLL, PersistentDataType.STRING)));
        }
        if (data.has(LOST_BOOK, PersistentDataType.STRING)) {
            return Optional.of(CeToken.of(CeToken.Kind.LOST_BOOK, data.get(LOST_BOOK, PersistentDataType.STRING)));
        }
        if (data.has(SCRAMBLER)) {
            return Optional.of(CeToken.of(CeToken.Kind.SCRAMBLER, ""));
        }
        if (data.has(PROTECTION_CRYSTAL)) {
            return Optional.of(CeToken.of(CeToken.Kind.PROTECTION_CRYSTAL, ""));
        }
        if (data.has(SLOT_CRYSTAL)) {
            return Optional.of(CeToken.of(CeToken.Kind.SLOT_CRYSTAL, ""));
        }
        if (data.has(EXPERIENCE, PersistentDataType.STRING)) {
            String amount = data.get(EXPERIENCE, PersistentDataType.STRING);
            int points;
            try {
                points = Integer.parseInt(amount);
            } catch (NumberFormatException notANumber) {
                points = 0;
            }
            return Optional.of(new CeToken(CeToken.Kind.EXPERIENCE_BOTTLE, amount, points, 0, 0));
        }
        return Optional.empty();
    }

    @Override
    public Optional<String> token(PersistentDataContainerView data) {
        return ceToken(data).map(token -> token.describe(book(data).orElse(null)));
    }

    @Override
    public List<Component> withoutLore(List<Component> existing, ItemState previous, ItemState next,
                                       @Nullable ItemState held) {
        boolean white = previous.whiteScroll() || next.whiteScroll();
        boolean crystal = previous.crystal() || next.crystal();
        List<Component> kept = new ArrayList<>(existing.size());
        for (Component line : existing) {
            String text = PlainTextComponentSerializer.plainText().serialize(line);
            boolean stale = white && lore.whiteScrollLine(text) || crystal && lore.crystalLine(text)
                || held != null && enchantLine(text, held);
            if (!stale) {
                kept.add(line);
            }
        }
        return kept;
    }

    private boolean enchantLine(String text, ItemState held) {
        for (Map.Entry<String, Integer> enchant : held.enchants().entrySet()) {
            Optional<String> key = aliases.key(enchant.getKey());
            if (key.isPresent() && lore.enchantLine(text, key.get(), enchant.getValue())) {
                return true;
            }
        }
        return false;
    }

    /** The stored enchantment entries, empty when the item holds none, or {@code null} when they are damaged. */
    private static @Nullable Map<String, JsonElement> entries(PersistentDataContainerView data,
                                                             List<String> notes) {
        Map<String, JsonElement> entries = new LinkedHashMap<>();
        if (!data.has(ENCHANTS)) {
            return entries;
        }
        JsonObject stored = object(data, ENCHANTS);
        if (stored == null || !(stored.get("enchants") instanceof JsonObject map)) {
            notes.add("The CrazyEnchantments enchantments of the item are not in the form CrazyEnchantments"
                + " writes, so they are not read.");
            return null;
        }
        map.entrySet().forEach(entry -> entries.put(entry.getKey(), entry.getValue()));
        return entries;
    }

    private static @Nullable JsonObject object(PersistentDataContainerView data, NamespacedKey key) {
        String raw = data.has(key, PersistentDataType.STRING) ? data.get(key, PersistentDataType.STRING) : null;
        if (raw == null) {
            return null;
        }
        try {
            return JsonParser.parseString(raw) instanceof JsonObject object ? object : null;
        } catch (JsonParseException malformed) {
            return null;
        }
    }

    private static @Nullable Integer whole(@Nullable JsonElement value) {
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            return null;
        }
        double number = primitive.getAsDouble();
        return number == Math.rint(number) && Math.abs(number) <= Integer.MAX_VALUE ? (int) number : null;
    }

    /** {@code value} moved into 0 to 100, the range of the percents of a {@link Book}. */
    private static int percent(int value) {
        return Math.clamp(value, 0, 100);
    }

    private static int orZero(@Nullable JsonElement value) {
        Integer whole = whole(value);
        return whole == null ? 0 : whole;
    }

    private static String text(@Nullable JsonElement value) {
        return value instanceof JsonPrimitive primitive ? primitive.getAsString() : "";
    }

    private static void flag(PersistentDataContainer data, NamespacedKey key, boolean set) {
        if (set) {
            data.set(key, PersistentDataType.BOOLEAN, true);
        } else {
            data.remove(key);
        }
    }

    private static int sum(int first, int second) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, (long) first + second));
    }

    private static long hash(String text) {
        long hash = 0xcbf29ce484222325L;
        for (int index = 0; index < text.length(); index++) {
            hash = (hash ^ text.charAt(index)) * 0x100000001b3L;
        }
        return hash;
    }
}
