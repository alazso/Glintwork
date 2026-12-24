package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.taffy.platform.Messages;

class KitPreviewTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Predicate<KitEnchant> ALL_ON = enchantment -> true;

    @TempDir
    Path folder;

    private Messages messages;

    @BeforeEach
    void load() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        messages = Messages.load(folder, () -> KitPreviewTest.class.getResourceAsStream("/lang/en.yml"), logger,
            "en", true);
    }

    private static KitItem item(int amount, int stackSize, KitEnchant... enchantments) {
        return new KitItem("iron_sword", null, stackSize, amount, null, List.of(), List.of(enchantments), List.of(),
            null, null, List.of(), null, false, 0, false);
    }

    /** The lines as plain text, each enchantment named by its key. */
    private List<String> shown(List<KitEntryLine> lines) {
        return lines.stream().map(line -> {
            TagResolver[] tags = java.util.stream.Stream.concat(
                line.tags().entrySet().stream().map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())),
                java.util.stream.Stream.of(Placeholder.component("enchantment", Component.text(line.enchantment()))))
                .toArray(TagResolver[]::new);
            return PLAIN.serialize(messages.render(Locale.ENGLISH, line.key(), tags));
        }).toList();
    }

    @Test
    void aFixedLevelARangeAndARangeFromZeroEachHaveTheirLine() {
        KitItem item = item(1, 1, new KitEnchant("gears", false, 2, 2), new KitEnchant("minecraft:sharpness", true,
            1, 3), new KitEnchant("glowing", false, 0, 1));

        List<KitEntryLine> lines = KitEntryLine.of(item, ALL_ON);

        assertThat(lines).extracting(KitEntryLine::key).containsExactly(KitPreviewKind.ENCHANTMENT,
            KitPreviewKind.ENCHANTMENT_RANGE, KitPreviewKind.ENCHANTMENT_MAYBE);
        assertThat(lines).extracting(KitEntryLine::vanilla).containsExactly(false, true, false);
        assertThat(lines.get(0).tags()).isEqualTo(Map.of("level", "2"));
        assertThat(lines.get(1).tags()).isEqualTo(Map.of("min", "1", "max", "3"));
        assertThat(lines.get(2).tags()).isEqualTo(Map.of("max", "1"));
        assertThat(shown(lines)).containsExactly("gears 2", "minecraft:sharpness 1 to 3", "glowing up to 1, or none");
    }

    @Test
    void anEnchantmentThatIsSwitchedOffHasNoLine() {
        KitItem item = item(1, 1, new KitEnchant("gears", false, 1, 1), new KitEnchant("dormant", false, 2, 2));

        List<KitEntryLine> lines = KitEntryLine.of(item, enchantment -> !enchantment.key().equals("dormant"));

        assertThat(lines).extracting(KitEntryLine::enchantment).containsExactly("gears");
    }

    @Test
    void anAmountAboveOneStackIsWrittenAndOneStackIsNot() {
        assertThat(shown(KitEntryLine.of(new KitItem("bread", null, 64, 70, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, false, 0, false), ALL_ON))).containsExactly("Amount: 70");
        assertThat(KitEntryLine.of(new KitItem("bread", null, 64, 64, null, List.of(), List.of(), List.of(), null,
            null, List.of(), null, false, 0, false), ALL_ON)).isEmpty();
        assertThat(KitEntryLine.of(item(2, 1), ALL_ON)).extracting(KitEntryLine::key)
            .containsExactly(KitPreviewKind.AMOUNT);
    }

    @Test
    void theEnchantmentLinesComeBeforeTheAmount() {
        List<KitEntryLine> lines = KitEntryLine.of(item(3, 1, new KitEnchant("gears", false, 1, 1)), ALL_ON);

        assertThat(lines).extracting(KitEntryLine::key).containsExactly(KitPreviewKind.ENCHANTMENT,
            KitPreviewKind.AMOUNT);
        assertThat(lines.get(1).tags()).isEqualTo(Map.of("amount", "3"));
    }

    @Test
    void anEntryGlintsOnlyForAnEnchantmentThatIsSwitchedOn() {
        Predicate<KitEnchant> on = enchantment -> !enchantment.key().equals("dormant");

        assertThat(KitEntryLine.glints(item(1, 1, new KitEnchant("dormant", false, 1, 1)), on)).isFalse();
        assertThat(KitEntryLine.glints(item(1, 1, new KitEnchant("dormant", false, 1, 1),
            new KitEnchant("gears", false, 0, 1)), on)).isTrue();
        assertThat(KitEntryLine.glints(item(1, 1), ALL_ON)).isFalse();
    }
}
