package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;

class CeKitWriterTest {

    private static KitItem item(String material, int stackSize, List<KitEnchant> enchantments) {
        return new KitItem(material, null, stackSize, 1, null, List.of(), enchantments, List.of(), null, null,
            List.of(), null, false, 0, false);
    }

    private static Kit kit(boolean enabled, int order, Duration cooldown, boolean autoEquip, Kit.Icon icon,
                           List<KitItem> items, List<KitItem> previews, List<String> commands) {
        return new Kit("scout", enabled, order, cooldown, autoEquip, icon, items, previews, commands, List.of());
    }

    @Test
    void aKitWithOnlyDefaultsHoldsTheVersionAndItsItems() {
        Kit kit = kit(true, 0, Duration.ZERO, false, new Kit.Icon("chest", false, null, List.of()),
            List.of(item("bread", 64, List.of())), List.of(), List.of());

        assertThat(CeKitWriter.write("Scout", kit)).isEqualTo("""
            # The kit Scout of the GKitz.yml of CrazyEnchantments, as the import wrote it.
            # The import never replaces this file.
            config-version: 1
            items:
              - material: bread
            """);
    }

    @Test
    void everyKeyThatDiffersFromItsDefaultIsWrittenInTheOrderOfAKitFile() {
        KitItem helmet = new KitItem("iron_helmet", null, 1, 1, "<aqua>Scout \"Cap\"", List.of("<gray>Light.", ""),
            List.of(new KitEnchant("minecraft:protection", true, 3, 3), new KitEnchant("hulk", false, 1, 2)),
            List.of("hide_enchants"), null, "myserver:cap", List.of(3f, 4.5f), null, true, 12, true);
        KitItem potion = new KitItem("potion", "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]",
            1, 3, null, List.of(), List.of(), List.of(), null, null, List.of(), null, false, 0, false);
        KitItem head = new KitItem("player_head", null, 64, 1, null, List.of(), List.of(), List.of(), null, null,
            List.of(), new KitItem.Head(null, "https://textures.minecraft.net/texture/5e1a"), false, 0, false);
        KitItem book = item("book", 64, List.of(new KitEnchant("gears", false, 0, 2)));
        Kit kit = kit(false, 12, Duration.ofHours(36), true,
            new Kit.Icon("red_stained_glass_pane", true, "myserver:hero", List.of(5f)),
            List.of(helmet, potion, head), List.of(book), List.of("ce book hulk 2 1 <player>", "say \\ hi"));

        String text = CeKitWriter.write("Scout", kit);

        assertThat(text).isEqualTo("""
            # The kit Scout of the GKitz.yml of CrazyEnchantments, as the import wrote it.
            # The import never replaces this file.
            # An item with bypass-policy: true gives its enchantments as written, past the rules of Glintwork such as
            # the highest level of an enchantment. To make an item follow those rules, delete its bypass-policy line:
            # /glintwork validate then names each enchantment that breaks one.
            config-version: 1
            enabled: false
            order: 12
            cooldown: 36h
            auto-equip: true
            icon:
              material: red_stained_glass_pane
              glow: true
              item-model: "myserver:hero"
              custom-model-data: [5]
            items:
              - material: iron_helmet
                name: "<aqua>Scout \\"Cap\\""
                lore:
                  - "<gray>Light."
                  - ""
                enchantments:
                  minecraft:protection: 3
                  hulk: {min: 1, max: 2}
                flags: [hide_enchants]
                item-model: "myserver:cap"
                custom-model-data: [3, 4.5]
                unbreakable: true
                damage: 12
                bypass-policy: true
              - item: "minecraft:potion[potion_contents={potion:\\"minecraft:swiftness\\"}]"
                amount: 3
              - material: player_head
                head:
                  url: "https://textures.minecraft.net/texture/5e1a"
            preview-items:
              - material: book
                enchantments:
                  gears: {min: 0, max: 2}
            commands:
              - "ce book hulk 2 1 <player>"
              - "say \\\\ hi"
            """);
    }

    @Test
    void theWrittenTextParsesToAnEqualKit() throws Exception {
        KitItem helmet = new KitItem("iron_helmet", null, 1, 1, "<aqua>Scout \"Cap\" \\<b>", List.of("<gray>Light.",
            "", "50% off: \u00e9t\u00e9"), List.of(new KitEnchant("minecraft:protection", true, 3, 3),
            new KitEnchant("hulk", false, 1, 2), new KitEnchant("glowing", false, 0, 1)), List.of("hide_enchants",
            "hide_attributes"), null, "myserver:cap", List.of(3f, 4.5f), null, true, 12, true);
        KitItem potion = new KitItem("potion", "minecraft:potion[potion_contents={potion:\"minecraft:swiftness\"}]",
            1, 3, "Tonic: #1", List.of(), List.of(), List.of(), null, null, List.of(), null, false, 0, false);
        KitItem head = new KitItem("player_head", null, 64, 1, null, List.of(), List.of(), List.of(), null, null,
            List.of(), new KitItem.Head(null, "https://textures.minecraft.net/texture/5e1a"), false, 0, false);
        KitItem bread = new KitItem("bread", null, 64, 640, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, false, 0, false);
        KitItem book = item("book", 64, List.of(new KitEnchant("gears", false, 0, 2)));
        for (Kit kit : List.of(
            kit(true, 0, Duration.ZERO, false, new Kit.Icon("chest", false, null, List.of()), List.of(bread),
                List.of(), List.of()),
            kit(false, 10000, Duration.ofDays(36500), true, new Kit.Icon("iron_helmet", true, "a:b", List.of(1f, 2f)),
                List.of(helmet, potion, head, bread), List.of(book), List.of("say <player> 'hi'", "a: b # c")),
            kit(true, 3, Duration.ofSeconds(90), false, new Kit.Icon("chest", false, null, List.of()), List.of(),
                List.of(), List.of("give <player> bread 1")),
            kit(true, 3, Duration.ofMinutes(61), false, new Kit.Icon("chest", false, null, List.of()), List.of(),
                List.of(), List.of("x")))) {
            String text = CeKitWriter.write("Scout: \"one\"\nsecond line", kit);

            assertThat(CeKitFixture.parse("scout", text, CeKitFixture.anything(List.of("hulk", "glowing", "gears"))))
                .as(text).usingRecursiveComparison().ignoringFields("setAside").isEqualTo(kit);
        }
    }

    @Test
    void aCooldownIsWrittenInItsLargestWholeUnit() {
        assertThat(CeKitWriter.cooldown(Duration.ofDays(2))).isEqualTo("2d");
        assertThat(CeKitWriter.cooldown(Duration.ofHours(36))).isEqualTo("36h");
        assertThat(CeKitWriter.cooldown(Duration.ofMinutes(90))).isEqualTo("90m");
        assertThat(CeKitWriter.cooldown(Duration.ofSeconds(3601))).isEqualTo("3601s");
        assertThat(CeKitWriter.cooldown(Duration.ZERO)).isNull();
    }
}
