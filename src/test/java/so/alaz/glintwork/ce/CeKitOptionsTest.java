package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemFlag;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.glintwork.enchanter.KitParser;
import so.alaz.glintwork.enchanter.KitServer;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.StrictYaml;

class CeKitOptionsTest {

    private static final String AT = "Kit Scout, Items line 1: ";
    private static final CeKitLines.Entry ENTRY = new CeKitLines.Entry("Scout", "scout", "Items", 1);

    private static final Map<String, KitServer.ItemType> ITEMS = Map.ofEntries(
        type("iron_helmet", 1, 165), type("iron_chestplate", 1, 240), type("iron_leggings", 1, 225),
        type("iron_boots", 1, 195), type("iron_sword", 1, 250), type("diamond_sword", 1, 1561),
        type("bread", 64, 0), type("book", 64, 0), type("potion", 1, 0), type("splash_potion", 1, 0),
        type("lingering_potion", 1, 0), type("tipped_arrow", 64, 0), type("leather_helmet", 1, 55),
        type("leather_chestplate", 1, 80), type("leather_leggings", 1, 75), type("leather_boots", 1, 65),
        type("leather_horse_armor", 1, 0), type("player_head", 64, 0), type("white_banner", 16, 0),
        type("shield", 1, 336), type("chest", 64, 0));
    private static final Set<String> ENCHANTMENTS = Set.of("minecraft:protection", "minecraft:respiration",
        "minecraft:thorns", "minecraft:aqua_affinity", "minecraft:unbreaking", "minecraft:sharpness",
        "minecraft:mending", "minecraft:luck_of_the_sea", "minecraft:feather_falling");
    private static final Set<String> FLAGS = Arrays.stream(ItemFlag.values())
        .map(flag -> flag.name().toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    private static final Set<String> PATTERNS = Set.of("minecraft:stripe_top", "minecraft:creeper",
        "minecraft:border");
    private static final Set<String> FILES = Set.of("overload", "hulk", "gears", "glowing", "implants", "rocket",
        "antigravity", "sticky_shot", "lightweight");
    private static final Map<String, String> NAMES = names();
    private static final Set<String> REGISTERED = Set.of("OverLoad", "Hulk", "Gears", "Glowing", "Implants", "Rocket",
        "AntiGravity", "Sticky-Shot", "LightWeight", "Mermaid");

    private CeKitOptions options = options(true);

    private static Map.Entry<String, KitServer.ItemType> type(String id, int stackSize, int durability) {
        return Map.entry(id, new KitServer.ItemType(id, stackSize, durability));
    }

    private static Map<String, String> names() {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("OverLoad", "&cOverload");
        names.put("Hulk", "&aGreen Giant");
        names.put("Gears", "&eCogs");
        names.put("Glowing", "#33ccffBright Halo");
        return names;
    }

    /** A server that reads an item text as the item it names when {@code texts} is true, and refuses each else. */
    private static KitServer server(boolean texts) {
        return new KitServer(id -> Optional.ofNullable(ITEMS.get(id)), ENCHANTMENTS::contains, key -> true,
            key -> true, FLAGS, text -> {
                int bracket = text.indexOf('[');
                KitServer.ItemType type = texts && text.startsWith("minecraft:") && bracket > 0
                    ? ITEMS.get(text.substring("minecraft:".length(), bracket)) : null;
                return type == null ? KitServer.ItemText.refused("names no item of this server")
                    : KitServer.ItemText.found(type, false);
            });
    }

    private static CeKitOptions options(boolean texts) {
        return new CeKitOptions(CeAliases.load(), NAMES, REGISTERED::contains, FILES::contains, PATTERNS::contains,
            server(texts));
    }

    private CeKitOptions.Draft read(String text) {
        return options.read(CeKitOptions.Source.ITEMS, "Scout", "scout", 1, text);
    }

    /** The item of {@code text}, which gives no line. */
    private KitItem item(String text) {
        CeKitOptions.Draft draft = read(text);
        assertThat(draft.lines()).as(text).isEmpty();
        assertThat(draft.item()).as(text).isNotNull();
        return draft.item();
    }

    /** The item of {@code text}, which gives the lines {@code lines}. */
    private KitItem item(String text, String... lines) {
        CeKitOptions.Draft draft = read(text);
        assertThat(draft.lines()).as(text).containsExactly(lines);
        assertThat(draft.item()).as(text).isNotNull();
        return draft.item();
    }

    private static KitEnchant fixed(String key, int level) {
        return new KitEnchant(key, key.startsWith("minecraft:"), level, level);
    }

    private static KitEnchant range(String key, int min, int max) {
        return new KitEnchant(key, key.startsWith("minecraft:"), min, max);
    }

    @Test
    void anItemOptionNamesTheMaterialInAnyLetterCase() {
        KitItem item = item("Item:IRON_HELMET");

        assertThat(item).isEqualTo(new KitItem("iron_helmet", null, 1, 1, null, List.of(), List.of(), List.of(), null,
            null, List.of(), null, false, 0, false));
        assertThat(item("item:iron_helmet").material()).isEqualTo("iron_helmet");
        assertThat(item("ITEM:Iron_Helmet").material()).isEqualTo("iron_helmet");
        assertThat(item("Item:Iron Sword").material()).isEqualTo("iron_sword");
        assertThat(item("Item:BREAD").stackSize()).isEqualTo(64);
        assertThat(item("Item:BREAD, Item:IRON_SWORD").material()).isEqualTo("iron_sword");
    }

    @Test
    void anItemOptionThatNamesNoItemOfTheServerLeavesAnEarlierItemInPlace() {
        assertThat(item("Item:IRON_SWORD, Item:IRON_SPOON").material()).isEqualTo("iron_sword");
        assertThat(item("Item:IRON_SWORD, Name:&bEdge, Item:").material()).isEqualTo("iron_sword");
        assertThat(item("Item:IRON_SPOON, Item:BREAD, Item:IRON_FORK").material()).isEqualTo("bread");
        for (String text : List.of("Item:IRON_SPOON, Item:", "Item:, Item:IRON_SPOON")) {
            CeKitOptions.Draft draft = read(text);

            assertThat(draft.item()).as(text).isNull();
            assertThat(draft.lines()).as(text).containsExactly(CeKitLines.unknownItem(ENTRY, "Item:IRON_SPOON"));
        }
    }

    @Test
    void anItemOfNoMaterialOfTheServerIsLeftOutWithOneLine() {
        CeKitOptions.Draft draft = read("Item:IRON_SPOON, Name:&bSpoon, Sparkle:2, Protection:9-1");

        assertThat(draft.item()).isNull();
        assertThat(draft.lines()).containsExactly(CeKitLines.unknownItem(ENTRY, "Item:IRON_SPOON"));
    }

    @Test
    void aStringWithoutAnItemIsLeftOutWithOneLine() {
        for (String text : List.of("Name:&bCap, Protection:2", "Item:, Amount:2", "Item", "", "   ")) {
            CeKitOptions.Draft draft = read(text);

            assertThat(draft.item()).as(text).isNull();
            assertThat(draft.lines()).as(text).containsExactly(CeKitLines.noItem(ENTRY));
        }
    }

    @Test
    void aNumberAfterTheMaterialIsTheDamageUnlessADamageOptionComesAfterIt() {
        assertThat(item("Item:IRON_SWORD:20").damage()).isEqualTo(20);
        assertThat(item("Item:IRON_SWORD:0").damage()).isZero();
        assertThat(item("Item:IRON_SWORD:20, Damage:5").damage()).isEqualTo(5);
        assertThat(item("Damage:5, Item:IRON_SWORD:20").damage()).isEqualTo(20);
        assertThat(item("Damage:dented, Item:IRON_SWORD:20").damage()).isEqualTo(20);
        assertThat(item("Damage:5, Item:IRON_SWORD").damage()).isEqualTo(5);
        assertThat(item("Item:IRON_SWORD:250", AT + "\"Item:IRON_SWORD:250\" is no damage this item can take. The"
            + " damage is left out.").damage()).isZero();
        assertThat(item("Item:BREAD:3", CeKitLines.damage(ENTRY, "Item:BREAD:3")).damage()).isZero();
        assertThat(item("Item:IRON_SWORD:900, Damage:7").damage()).isEqualTo(7);
    }

    @Test
    void aWholeNumberAfterAHashIsTheCustomModelData() {
        assertThat(item("Item:BREAD#7").customModelData()).containsExactly(7f);
        KitItem item = item("Item:IRON_SWORD:20#3");
        assertThat(item.customModelData()).containsExactly(3f);
        assertThat(item.damage()).isEqualTo(20);
        assertThat(item("Item:POTION:SPEED#4").customModelData()).containsExactly(4f);
        assertThat(item("Item:BREAD#-2").customModelData()).containsExactly(-2f);
        assertThat(item("Item:BREAD#leaf").customModelData()).isEmpty();
        assertThat(item("Item:BREAD#leaf").material()).isEqualTo("bread");
    }

    @Test
    void eachPotionTypeOnAPotionOrASplashPotionBecomesTheItemText() {
        Map<String, String> words = Map.ofEntries(Map.entry("FIRE_RESISTANCE", "fire_resistance"),
            Map.entry("INSTANT_DAMAGE", "harming"), Map.entry("INSTANT_HEALTH", "healing"),
            Map.entry("INVISIBILITY", "invisibility"), Map.entry("JUMP_BOOST", "leaping"), Map.entry("LUCK", "luck"),
            Map.entry("NIGHT_VISION", "night_vision"), Map.entry("POISON", "poison"),
            Map.entry("REGENERATION", "regeneration"), Map.entry("SLOWNESS", "slowness"),
            Map.entry("SPEED", "swiftness"), Map.entry("STRENGTH", "strength"),
            Map.entry("WATER_BREATHING", "water_breathing"), Map.entry("WEAKNESS", "weakness"));
        assertThat(words).hasSize(14);
        for (String material : List.of("potion", "splash_potion")) {
            words.forEach((word, potion) -> {
                KitItem item = item("Item:" + material.toUpperCase(Locale.ROOT) + ":" + word + ", Name:&dTonic");

                assertThat(item.item()).isEqualTo("minecraft:" + material + "[potion_contents={potion:\"minecraft:"
                    + potion + "\"}]");
                assertThat(item.material()).isEqualTo(material);
                assertThat(item.name()).isEqualTo("<light_purple>Tonic");
            });
        }
        assertThat(item("Item:potion:speed").item()).isEqualTo(
            "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]");
    }

    @Test
    void eachColourOnAPotionOrOnLeatherArmorBecomesTheItemText() {
        Map<String, Integer> colours = Map.ofEntries(Map.entry("AQUA", 0x00FFFF), Map.entry("BLACK", 0x000000),
            Map.entry("BLUE", 0x0000FF), Map.entry("FUCHSIA", 0xFF00FF), Map.entry("GRAY", 0x808080),
            Map.entry("GREEN", 0x008000), Map.entry("LIME", 0x00FF00), Map.entry("MAROON", 0x800000),
            Map.entry("NAVY", 0x000080), Map.entry("OLIVE", 0x808000), Map.entry("ORANGE", 0xFFA500),
            Map.entry("PURPLE", 0x800080), Map.entry("RED", 0xFF0000), Map.entry("SILVER", 0xC0C0C0),
            Map.entry("TEAL", 0x008080), Map.entry("WHITE", 0xFFFFFF), Map.entry("YELLOW", 0xFFFF00));
        assertThat(colours).hasSize(17);
        colours.forEach((word, rgb) -> {
            for (String potion : List.of("potion", "splash_potion")) {
                assertThat(item("Item:" + potion + ":" + word).item()).as(word)
                    .isEqualTo("minecraft:" + potion + "[potion_contents={custom_color:" + rgb + "}]");
            }
            for (String piece : List.of("leather_helmet", "leather_chestplate", "leather_leggings", "leather_boots",
                "leather_horse_armor")) {
                KitItem item = item("Item:" + piece + ":" + word.toLowerCase(Locale.ROOT));

                assertThat(item.item()).as(word).isEqualTo("minecraft:" + piece + "[dyed_color=" + rgb + "]");
                assertThat(item.material()).isEqualTo(piece);
            }
        });
    }

    @Test
    void aWordTheItemCannotTakeKeepsThePlainMaterialWithLine4() {
        for (String text : List.of("Item:IRON_SWORD:SPEED", "Item:LEATHER_HELMET:SPEED", "Item:POTION:SPARKLY",
            "Item:TIPPED_ARROW:SPEED", "Item:LINGERING_POTION:SPEED", "Item:IRON_HELMET:RED", "Item:BREAD:WHITE")) {
            KitItem item = item(text, CeKitLines.noVariant(ENTRY, text));

            assertThat(item.item()).as(text).isNull();
            assertThat(item.material()).isEqualTo(text.split(":")[1].toLowerCase(Locale.ROOT));
        }
    }

    @Test
    void anItemTextTheServerRefusesFallsBackToThePlainMaterialWithLine4() {
        options = options(false);

        KitItem potion = item("Item:POTION:SPEED, Amount:2", AT + "\"Item:POTION:SPEED\" names no potion type and no"
            + " colour that this item can take. The item is imported without it.");
        assertThat(potion.item()).isNull();
        assertThat(potion.material()).isEqualTo("potion");
        assertThat(potion.amount()).isEqualTo(2);
        assertThat(item("Item:LEATHER_BOOTS:RED", CeKitLines.noVariant(ENTRY, "Item:LEATHER_BOOTS:RED")).item())
            .isNull();
    }

    @Test
    void anAmountIsAWholeNumberFrom1To2304() {
        assertThat(item("Item:BREAD, Amount:24").amount()).isEqualTo(24);
        assertThat(item("Item:BREAD, Amount:2304").amount()).isEqualTo(2304);
        for (String amount : List.of("Amount:0", "Amount:2305", "Amount:many", "Amount:", "Amount:-4", "Amount:2.5",
            "Amount: 3")) {
            assertThat(item("Item:BREAD, Amount:9, " + amount, CeKitLines.amount(ENTRY, amount)).amount()).as(amount)
                .isEqualTo(1);
        }
    }

    @Test
    void aNameIsTurnedIntoTags() {
        assertThat(item("Item:IRON_HELMET, Name:&3&lScout Cap").name()).isEqualTo("<dark_aqua><bold>Scout Cap");
        assertThat(item("Item:IRON_HELMET, Name:<aqua>Scout Cap").name()).isEqualTo("<aqua>Scout Cap");
        assertThat(item("Item:IRON_HELMET, Name:").name()).isNull();
        assertThat(item("Item:IRON_HELMET, Name:Cap, Name:").name()).isEqualTo("Cap");
        assertThat(item("Item:IRON_HELMET, Name:Cap, Name, Name:").name()).isEqualTo("Cap");
        assertThat(item("Item:IRON_HELMET, Name:, Name:Hood").name()).isEqualTo("Hood");
        assertThat(item("Item:IRON_HELMET, Name:Cap, Name:Hood").name()).isEqualTo("Hood");
        assertThat(item("Item:IRON_HELMET, Name: Cap").name()).isEqualTo(" Cap");
        assertThat(item("Item:IRON_HELMET, Name:&xOdd &cCap", CeKitLines.colours(ENTRY, "Name:&xOdd &cCap")).name())
            .isEqualTo("Odd Cap");
    }

    @Test
    void loreIsSplitOnCommasWithoutItsTrailingEmptyLines() {
        assertThat(item("Item:IRON_HELMET, Lore:&7Light and quick.,&7Keep it dry.,,").lore())
            .containsExactly("<gray>Light and quick.", "<gray>Keep it dry.");
        assertThat(item("Item:IRON_HELMET, Lore:,&7Below a gap").lore()).containsExactly("", "<gray>Below a gap");
        assertThat(item("Item:IRON_HELMET, Lore:").lore()).isEmpty();
        assertThat(item("Item:IRON_HELMET, Lore:one, Lore:two").lore()).containsExactly("two");
        assertThat(item("Item:IRON_HELMET, Lore:&7Fine,&xOdd,&xToo", CeKitLines.colours(ENTRY,
            "Lore:&7Fine,&xOdd,&xToo")).lore()).containsExactly("<gray>Fine", "Odd", "Too");
    }

    @Test
    void aPlaceholderInTheNameOrLoreOfAGivenItemGivesALine() {
        String name = "Name:&a%player_name%'s Blade";
        assertThat(item("Item:IRON_SWORD, " + name, CeKitLines.placeholder(ENTRY, name)).name())
            .isEqualTo("<green>%player_name%'s Blade");
        String lore = "Lore:&7Made for,&7%player_displayname%";
        assertThat(item("Item:IRON_SWORD, " + lore, CeKitLines.placeholder(ENTRY, lore)).lore())
            .containsExactly("<gray>Made for", "<gray>%player_displayname%");
        String odd = "Name:&xOdd %server_online%";
        assertThat(item("Item:IRON_SWORD, " + odd, CeKitLines.colours(ENTRY, odd), CeKitLines.placeholder(ENTRY, odd))
            .name()).isEqualTo("Odd %server_online%");
        assertThat(item("Item:IRON_SWORD, Name:&a50% off, Lore:%done% and 20%,%_x%").name())
            .isEqualTo("<green>50% off");
        CeKitOptions.Draft preview = options.read(CeKitOptions.Source.FAKE_ITEMS, "Scout", "scout", 1,
            "Item:IRON_SWORD, " + name + ", " + lore);
        assertThat(preview.lines()).isEmpty();
    }

    @Test
    void aDamageOptionIsADamageTheItemCanTake() {
        assertThat(item("Item:IRON_SWORD, Damage:40").damage()).isEqualTo(40);
        assertThat(item("Item:IRON_SWORD, Damage:249").damage()).isEqualTo(249);
        assertThat(item("Item:BREAD, Damage:0").damage()).isZero();
        for (String text : List.of("Item:IRON_SWORD, Damage:250", "Item:IRON_SWORD, Damage:-1",
            "Item:IRON_SWORD, Damage:dented", "Item:BREAD, Damage:2", "Item:IRON_SWORD, Damage:",
            "Item:IRON_SWORD, Damage: 5")) {
            assertThat(item(text, CeKitLines.damage(ENTRY, text.substring(text.indexOf(", ") + 2))).damage())
                .as(text).isZero();
        }
    }

    @Test
    void aPlayerOptionOnAPlayerHeadGivesAHeadByAddress() {
        String url = "https://textures.minecraft.net/texture/5e1a2b3c4d";

        assertThat(item("Item:PLAYER_HEAD, Player:" + url).head()).isEqualTo(new KitItem.Head(null, url));
        assertThat(item("Item:PLAYER_HEAD, Player:Steve", AT + "\"Player:Steve\" is a player name, and a kit head"
            + " takes a texture. The head is left plain.").head()).isNull();
        String texture = "Player:eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6ImEifX19";
        assertThat(item("Item:PLAYER_HEAD, " + texture, CeKitLines.texture(ENTRY, texture)).head()).isNull();
        assertThat(item("Item:PLAYER_HEAD, Player:").head()).isNull();
        assertThat(item("Item:IRON_HELMET, Player:Steve").head()).isNull();
        assertThat(item("Item:IRON_HELMET, Player:" + url).head()).isNull();
        assertThat(item("Item:PLAYER_HEAD, Player:" + url + ", Player:").head()).isEqualTo(new KitItem.Head(null, url));
    }

    @Test
    void aPlayerValueThatIsNoAbsoluteWebAddressIsATextureToAddByHand() {
        for (String player : List.of("Player:https//textures.minecraft.net/texture/5e1a",
            "Player:http:texture/5e1a2b3c", "Player:https://textures.minecraft.net/texture/5e 1a",
            "Player:httpx://textures.minecraft.net/x",
            "Player: https://textures.minecraft.net/texture/5e1a")) {
            assertThat(item("Item:PLAYER_HEAD, " + player, CeKitLines.texture(ENTRY, player)).head()).as(player)
                .isNull();
        }
        assertThat(item("Item:PLAYER_HEAD, Player:http://textures.minecraft.net/texture/5e1a").head())
            .isEqualTo(new KitItem.Head(null, "http://textures.minecraft.net/texture/5e1a"));
    }

    @Test
    void aPlayerHeadTakesNoUnbreakableItemAndNoGlintworkEnchantmentWithoutALevel() {
        assertThat(item("Item:PLAYER_HEAD, Unbreakable-Item").unbreakable()).isFalse();
        assertThat(item("Item:PLAYER_HEAD, Unbreakable-Item:maybe").unbreakable()).isFalse();
        KitItem head = item("Item:PLAYER_HEAD, Overload, Hulk:", CeKitLines.level(ENTRY, "Overload"),
            CeKitLines.level(ENTRY, "Hulk:"));
        assertThat(head.enchantments()).isEmpty();
        assertThat(head.bypassPolicy()).isFalse();
        assertThat(item("Item:PLAYER_HEAD, Overload:2, Hulk:1-2, Mending").enchantments())
            .containsExactly(fixed("overload", 2), range("hulk", 1, 2), fixed("minecraft:mending", 1));
    }

    @Test
    void unbreakableItemIsTrueWhenEmptyOrTrue() {
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item").unbreakable()).isTrue();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item:").unbreakable()).isTrue();
        assertThat(item("Item:IRON_SWORD, unbreakable-item:TRUE").unbreakable()).isTrue();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item:false").unbreakable()).isFalse();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item, Unbreakable-Item:false").unbreakable()).isTrue();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item:maybe", CeKitLines.unbreakable(ENTRY,
            "Unbreakable-Item:maybe")).unbreakable()).isFalse();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item: true", CeKitLines.unbreakable(ENTRY,
            "Unbreakable-Item: true")).unbreakable()).isFalse();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item, Unbreakable-Item:yes").unbreakable()).isTrue();
        assertThat(item("Item:IRON_SWORD, Unbreakable-Item:yes, Unbreakable-Item").unbreakable()).isTrue();
    }

    @Test
    void aTrimIsLeftOutWithLine9() {
        CeKitOptions.Draft draft = read("Item:IRON_HELMET, Trim-Pattern:coast, Trim-Material:copper");

        assertThat(draft.item().trim()).isNull();
        assertThat(draft.lines()).containsExactly(CeKitLines.trim(ENTRY, "Trim-Pattern:coast"),
            CeKitLines.trim(ENTRY, "Trim-Material:copper"));
    }

    @Test
    void anItemModelIsWrittenAsNamespaceAndKey() {
        assertThat(item("Item:BREAD, Item-Model:myserver!loaf").itemModel()).isEqualTo("myserver:loaf");
        assertThat(item("Item:BREAD, Item-Model:minecraft!item/bread_2").itemModel())
            .isEqualTo("minecraft:item/bread_2");
        for (String model : List.of("Item-Model:loaf", "Item-Model:!loaf", "Item-Model:myserver!",
            "Item-Model:My Server!Loaf", "Item-Model:a!b!c")) {
            assertThat(item("Item:BREAD, " + model, CeKitLines.model(ENTRY, model)).itemModel()).as(model).isNull();
        }
    }

    @Test
    void aSlotIsIgnoredWithoutALine() {
        assertThat(item("Slot:-9, Item:BREAD")).isEqualTo(item("Item:BREAD"));
    }

    @Test
    void aVanillaKeyIsReadFirstAndKeepsItsLevel() {
        assertThat(item("Item:IRON_HELMET, Protection:3, Aqua_Affinity:2, RESPIRATION:2-3").enchantments())
            .containsExactly(fixed("minecraft:protection", 3), fixed("minecraft:aqua_affinity", 2),
                range("minecraft:respiration", 2, 3));
        assertThat(item("Item:IRON_HELMET, Protection:12").enchantments())
            .containsExactly(fixed("minecraft:protection", 12));
        assertThat(item("Item:IRON_HELMET, Protection:2").bypassPolicy()).isFalse();
    }

    @Test
    void anOldVanillaNameIsLeftOutWithLine16() {
        KitItem item = item("Item:IRON_HELMET, OXYGEN:3", AT + "\"OXYGEN:3\" is an old name of minecraft:respiration"
            + " and is not imported. To use it, add minecraft:respiration to the item in kits/scout.yml by hand.");
        assertThat(item.enchantments()).isEmpty();
        assertThat(item("Item:IRON_HELMET, Protection_Environmental:4", CeKitLines.oldName(ENTRY,
            "Protection_Environmental:4", "minecraft:protection")).enchantments()).isEmpty();
        assertThat(item("Item:IRON_SWORD, durability", CeKitLines.oldName(ENTRY, "durability",
            "minecraft:unbreaking")).enchantments()).isEmpty();
    }

    @Test
    void anEnchantmentOfCrazyEnchantmentsBecomesItsGlintworkId() {
        KitItem item = item("Item:IRON_CHESTPLATE, Overload:2-4, HULK:2");

        assertThat(item.enchantments()).containsExactly(range("overload", 2, 4), fixed("hulk", 2));
        assertThat(item.bypassPolicy()).isTrue();
        assertThat(item("Item:IRON_SWORD, Sticky-Shot:1").enchantments())
            .containsExactly(fixed("sticky_shot", 1));
    }

    @Test
    void anEnchantmentIsFoundByItsDisplayNameOrItsKeyWithoutSpacesAndUnderscores() {
        assertThat(item("Item:IRON_CHESTPLATE, Green_Giant:2").enchantments()).containsExactly(fixed("hulk", 2));
        assertThat(item("Item:IRON_CHESTPLATE, green giant:1").enchantments()).containsExactly(fixed("hulk", 1));
        assertThat(item("Item:IRON_CHESTPLATE, Over_Load:3").enchantments()).containsExactly(fixed("overload", 3));
        assertThat(item("Item:IRON_BOOTS, COGS:2").enchantments()).containsExactly(fixed("gears", 2));
        assertThat(item("Item:IRON_CHESTPLATE, Light Weight:1").enchantments())
            .containsExactly(fixed("lightweight", 1));
        assertThat(item("Item:IRON_HELMET, Bright_Halo:1").enchantments()).containsExactly(fixed("glowing", 1));
        assertThat(item("Item:IRON_HELMET, #33ccffBrightHalo:1").enchantments()).containsExactly(fixed("glowing", 1));
    }

    @Test
    void anEnchantmentWithoutAFileIsLeftOutWithLine14() {
        KitItem item = item("Item:IRON_HELMET, Mermaid:1", AT + "\"Mermaid:1\" names mermaid, which has no file in the"
            + " enchantments folder. The option is left out.");

        assertThat(item.enchantments()).isEmpty();
        assertThat(item.bypassPolicy()).isFalse();
        assertThat(item("Item:IRON_HELMET, Mermaid:0").enchantments()).isEmpty();
    }

    @Test
    void anEnchantmentWithoutANodeInEnchantmentsYmlIsLeftOutByItsKeyAndByItsDisplayName() {
        options = new CeKitOptions(CeAliases.load(), NAMES, Set.of("Overload", "Gears")::contains, FILES::contains,
            PATTERNS::contains, server(true));

        KitItem item = item("Item:IRON_BOOTS, Rocket:1, Gears:2", AT + "\"Rocket:1\" names rocket, which the"
            + " Enchantments.yml of CrazyEnchantments does not hold. The option is left out.");
        assertThat(item.enchantments()).containsExactly(fixed("gears", 2));
        assertThat(item("Item:IRON_CHESTPLATE, Green_Giant:2", CeKitLines.unregistered(ENTRY, "Green_Giant:2",
            "hulk")).enchantments()).isEmpty();
        assertThat(item("Item:IRON_CHESTPLATE, OverLoad:3", CeKitLines.unregistered(ENTRY, "OverLoad:3",
            "overload")).bypassPolicy()).isFalse();
        assertThat(item("Item:PLAYER_HEAD, Hulk", CeKitLines.unregistered(ENTRY, "Hulk", "hulk")).enchantments())
            .isEmpty();
    }

    @Test
    void aNameAloneIsLevelOne() {
        assertThat(item("Item:IRON_SWORD, Mending, Hulk, Unbreaking:").enchantments())
            .containsExactly(fixed("minecraft:mending", 1), fixed("hulk", 1), fixed("minecraft:unbreaking", 1));
    }

    @Test
    void aFixedZeroIsLeftOutWithoutALine() {
        assertThat(item("Item:IRON_SWORD, Protection:0, Hulk:0, Gears:0-0").enchantments()).isEmpty();
        assertThat(item("Item:IRON_SWORD, Hulk:0").bypassPolicy()).isFalse();
    }

    @Test
    void aRangeFromZeroIsKept() {
        assertThat(item("Item:IRON_BOOTS, Gears:0-2, Rocket:0-1").enchantments())
            .containsExactly(range("gears", 0, 2), range("rocket", 0, 1));
        assertThat(item("Item:IRON_BOOTS, Gears:2-2").enchantments()).containsExactly(fixed("gears", 2));
    }

    @Test
    void aLevelThatIsNoLevelOrRangeFrom0To255IsLeftOutWithLine7() {
        for (String level : List.of("Protection:5-1", "Protection:1-256", "Protection:256", "Protection:-1",
            "Protection:IV", "Hulk:2-x", "Hulk:1-2-3", "Overload:-1-3", "Protection:5-0", "Hulk:3-0",
            "Protection: 3", "Hulk: 2")) {
            assertThat(item("Item:IRON_HELMET, " + level, CeKitLines.level(ENTRY, level)).enchantments()).as(level)
                .isEmpty();
        }
        assertThat(item("Item:IRON_HELMET, Protection:255").enchantments())
            .containsExactly(fixed("minecraft:protection", 255));
    }

    @Test
    void anEnchantmentWrittenTwiceKeepsItsPlaceAndItsLastLevel() {
        assertThat(item("Item:IRON_HELMET, Protection:1, Hulk:1, PROTECTION:3, hulk:2").enchantments())
            .containsExactly(fixed("minecraft:protection", 3), fixed("hulk", 2));
    }

    @Test
    void anItemFlagIsAddedOnce() {
        assertThat(item("Item:IRON_SWORD, Hide_Enchants, HIDE_ATTRIBUTES:1, hide_enchants").flags())
            .containsExactly("hide_enchants", "hide_attributes");
    }

    @Test
    void aBannerPatternIsLeftOutWithLine11() {
        KitItem item = item("Item:WHITE_BANNER, Stripe_Top:RED", AT + "the banner pattern \"Stripe_Top:RED\" is not"
            + " imported. To use it, write the banner with the item key in kits/scout.yml by hand.");

        assertThat(item.material()).isEqualTo("white_banner");
        assertThat(item("Item:WHITE_BANNER, creeper:black", CeKitLines.banner(ENTRY, "creeper:black")).item())
            .isNull();
        assertThat(item("Item:SHIELD, Border:BLUE", CeKitLines.banner(ENTRY, "Border:BLUE")).material())
            .isEqualTo("shield");
    }

    @Test
    void aBannerPatternOnAnItemThatIsNoBannerOrShieldIsLeftOutWithLine1() {
        for (String text : List.of("Item:IRON_SWORD, Creeper:RED", "Item:BREAD, stripe_top:white")) {
            String option = text.substring(text.indexOf(", ") + 2);

            assertThat(item(text, CeKitLines.unknownOption(ENTRY, option))).as(text).isNotNull();
        }
    }

    @Test
    void antiGravityIsLeftOutWithoutALine() {
        assertThat(item("Item:IRON_BOOTS, Anti-Gravity:1-2, Gears:1").enchantments())
            .containsExactly(fixed("gears", 1));
        assertThat(item("Item:IRON_BOOTS, anti-gravity").enchantments()).isEmpty();
    }

    @Test
    void aNameThatOnlyMatchesWithoutItsHyphensIsLeftOutWithLine15() {
        KitItem item = item("Item:IRON_CHESTPLATE, Over-Load:2", AT + "\"Over-Load:2\" is not the name of an"
            + " enchantment. The option is left out. To use overload, add it to the item in kits/scout.yml by hand.");

        assertThat(item.enchantments()).isEmpty();
        assertThat(item("Item:IRON_CHESTPLATE, Green-Giant:1", CeKitLines.hyphenated(ENTRY, "Green-Giant:1", "hulk"))
            .enchantments()).isEmpty();
    }

    @Test
    void enchantmentsAndCustomEnchantmentsAreRewrittenToOptionsFirst() {
        KitItem item = item("Item:IRON_HELMET, Enchantments:Protection:2,Hulk:1-2, CustomEnchantments:Glowing:1");

        assertThat(item.enchantments()).containsExactly(fixed("minecraft:protection", 2), range("hulk", 1, 2),
            fixed("glowing", 1));
        assertThat(item("Item:IRON_HELMET, ENCHANTMENTS:Respiration:2").enchantments())
            .containsExactly(fixed("minecraft:respiration", 2));
        assertThat(item("Item:IRON_HELMET, enchantments:Sparkle:1,Thorns:2", CeKitLines.unknownOption(ENTRY,
            "Sparkle:1")).enchantments()).containsExactly(fixed("minecraft:thorns", 2));
        assertThat(item("Item:IRON_HELMET, Enchantments:").enchantments()).isEmpty();
    }

    @Test
    void anythingElseIsLeftOutWithLine1() {
        for (String option : List.of("Sparkle:2", "Glint", "Hide_Everything", "Name-Tag:Scout", "Mending Plus:1")) {
            assertThat(item("Item:IRON_SWORD, " + option, AT + "\"" + option + "\" names no option, enchantment or"
                + " item flag. The option is left out.").enchantments()).as(option).isEmpty();
        }
    }

    @Test
    void theLinesOfAnItemFollowTheOrderOfItsOptions() {
        CeKitOptions.Draft draft = read("Amount:0, Item:IRON_HELMET, Sparkle, Trim-Pattern:coast, Mermaid:1");

        assertThat(draft.item()).isNotNull();
        assertThat(draft.lines()).containsExactly(CeKitLines.amount(ENTRY, "Amount:0"),
            CeKitLines.unknownOption(ENTRY, "Sparkle"), CeKitLines.trim(ENTRY, "Trim-Pattern:coast"),
            CeKitLines.noFile(ENTRY, "Mermaid:1", "mermaid"));
    }

    @Test
    void anOptionIsQuotedAsTheLinesDoAndTheLineNamesItsKitAndList() {
        String lore = "Lore:" + "a".repeat(70) + ",&xOdd";
        CeKitOptions.Draft draft = options.read(CeKitOptions.Source.FAKE_ITEMS, "Scout", "scout", 3,
            "Item:BREAD, Sparkle:1, " + lore);

        assertThat(draft.lines()).containsExactly(
            "Kit Scout, Fake-Items line 3: \"Sparkle:1\" names no option, enchantment or item flag. The option is"
                + " left out.",
            "Kit Scout, Fake-Items line 3: the text of \"" + CeKitLines.quote(lore) + "\" could not be turned into"
                + " tags. It is imported without its colours.");
    }

    @Test
    void anItemOfTheItemsListWithAGlintworkEnchantmentBypassesThePolicy() {
        assertThat(item("Item:IRON_SWORD, Hulk:2, Sharpness:3").bypassPolicy()).isTrue();
        assertThat(item("Item:IRON_SWORD, Sharpness:3").bypassPolicy()).isFalse();
        assertThat(item("Item:IRON_SWORD").bypassPolicy()).isFalse();
        CeKitOptions.Draft preview = options.read(CeKitOptions.Source.FAKE_ITEMS, "Scout", "scout", 1,
            "Item:IRON_SWORD, Hulk:2");
        assertThat(preview.item().enchantments()).containsExactly(fixed("hulk", 2));
        assertThat(preview.item().bypassPolicy()).isFalse();
    }

    @Test
    void theSourcesAreNamedAsTheirListsInGkitz() {
        assertThat(CeKitOptions.Source.ITEMS.label()).isEqualTo("Items");
        assertThat(CeKitOptions.Source.FAKE_ITEMS.label()).isEqualTo("Fake-Items");
    }

    @Test
    void eachDraftItemWrittenAsAKitFileIsReadBackAsTheSameItem() throws Exception {
        List<String> given = List.of(
            "Item:IRON_HELMET, Name:&3&lScout Cap, Lore:&7Light and quick.,&7Keep it dry., Protection:3,"
                + " Glowing:0-2, Hulk:1-2, Unbreaking:3, Hide_Enchants, Unbreakable-Item, Damage:12",
            "Item:IRON_SWORD:20#3, Name:<aqua>Edge, Overload:5, Sharpness:2-4, Item-Model:myserver!edge",
            "Item:POTION:SPEED, Amount:3, Name:I <3 tonic",
            "Item:LEATHER_BOOTS:RED, Gears:0-2, Lore:,&xOdd \\ <b>",
            "Item:PLAYER_HEAD, Player:https://textures.minecraft.net/texture/5e1a2b3c4d",
            "Item:BREAD, Amount:640");
        List<String> shown = List.of("Item:book, Name:&eRead me, Sticky-Shot:1, Implants:2");
        options = new CeKitOptions(CeAliases.load(), NAMES, REGISTERED::contains, FILES::contains, PATTERNS::contains,
            server(true));
        List<KitItem> items = new ArrayList<>();
        given.forEach(text -> items.add(options.read(CeKitOptions.Source.ITEMS, "Scout", "scout", 1, text).item()));
        List<KitItem> previews = new ArrayList<>();
        shown.forEach(text -> previews.add(options.read(CeKitOptions.Source.FAKE_ITEMS, "Scout", "scout", 1, text)
            .item()));

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set(KitParser.VERSION_KEY, KitParser.VERSION);
        yaml.set("items", items.stream().map(CeKitOptionsTest::written).toList());
        yaml.set("preview-items", previews.stream().map(CeKitOptionsTest::written).toList());
        YamlConfiguration read = StrictYaml.parse(yaml.saveToString(), "scout.yml");
        Kit kit = parser().parse("scout", "scout.yml", read).entry();

        assertThat(kit.items()).isEqualTo(items);
        assertThat(kit.previewItems()).isEqualTo(previews);
        assertThat(items).allMatch(item -> item != null);
        assertThat(items.get(0).bypassPolicy()).isTrue();
        assertThat(kit.setAside()).isNotEmpty();
    }

    /** The keys of {@code item} as a kit file writes them. */
    private static Map<String, Object> written(KitItem item) {
        Map<String, Object> keys = new LinkedHashMap<>();
        if (item.item() == null) {
            keys.put("material", item.material());
        } else {
            keys.put("item", item.item());
        }
        if (item.amount() != 1) {
            keys.put("amount", item.amount());
        }
        if (item.name() != null) {
            keys.put("name", item.name());
        }
        if (!item.lore().isEmpty()) {
            keys.put("lore", item.lore());
        }
        if (!item.enchantments().isEmpty()) {
            Map<String, Object> enchantments = new LinkedHashMap<>();
            for (KitEnchant enchant : item.enchantments()) {
                enchantments.put(enchant.key(), enchant.min() == enchant.max() ? (Object) enchant.max()
                    : Map.of("min", enchant.min(), "max", enchant.max()));
            }
            keys.put("enchantments", enchantments);
        }
        if (!item.flags().isEmpty()) {
            keys.put("flags", item.flags());
        }
        if (item.itemModel() != null) {
            keys.put("item-model", item.itemModel());
        }
        if (!item.customModelData().isEmpty()) {
            keys.put("custom-model-data", item.customModelData().stream().map(Float::doubleValue).toList());
        }
        if (item.head() != null) {
            keys.put("head", item.head().url() == null ? Map.of("texture", item.head().texture())
                : Map.of("url", item.head().url()));
        }
        if (item.unbreakable()) {
            keys.put("unbreakable", true);
        }
        if (item.damage() != 0) {
            keys.put("damage", item.damage());
        }
        if (item.bypassPolicy()) {
            keys.put("bypass-policy", true);
        }
        return keys;
    }

    private static KitParser parser() {
        List<EnchantmentDefinition> definitions = FILES.stream().map(id -> new EnchantmentDefinition(id, true, 3,
            Set.of("boots"), Set.of(), Set.of("common"), Set.of(), List.of(), List.of(), null)).toList();
        EnchantmentRegistry registry = EnchantmentRegistry.of(definitions);
        Eligibility eligibility = new Eligibility(() -> registry, () -> ItemGroups.EMPTY,
            () -> EnchantSettings.DEFAULTS, line -> { });
        return new KitParser(server(true), eligibility);
    }
}
