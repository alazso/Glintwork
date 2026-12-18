package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.enchanter.ShopButtonView;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.taffy.platform.Messages;

class ShopTextTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @TempDir
    Path folder;

    private Messages messages() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return Messages.load(folder, () -> ShopTextTest.class.getResourceAsStream("/lang/en.yml"), logger, "en", true);
    }

    private static Map<String, String> plain(Map<String, Component> values) {
        Map<String, String> texts = new java.util.TreeMap<>();
        values.forEach((tag, value) -> texts.put(tag, PLAIN.serialize(value)));
        return texts;
    }

    @Test
    void aNamedValueIsTheTextOfItsKeyAndAPlainValueIsItself() {
        Map<String, Component> values = ShopText.values(messages(), null, Map.of("amount", "40", "category", "rare"),
            Map.of("category", "category.rare.name", "currency", "exchange.currency.money"));

        assertThat(plain(values))
            .isEqualTo(Map.of("amount", "40", "category", "Rare", "currency", "money"));
        assertThat(ShopText.resolvers(values)).hasSize(3);
    }

    @Test
    void aKeyTheLanguageFileLacksShowsThePlainValueOfThePlaceholder() {
        Map<String, Component> values = ShopText.values(messages(), null, Map.of("enchantment", "stormguard"),
            Map.of("enchantment", "enchant.stormguard.name", "currency", "exchange.currency.shells"));

        assertThat(PLAIN.serialize(values.get("enchantment"))).isEqualTo("stormguard");
        assertThat(PLAIN.serialize(values.get("currency"))).contains("exchange.currency.shells");
    }

    @Test
    void aPlainValueIsNeverReadAsMarkup() {
        Messages messages = messages();
        String name = "<red>loud</red>";

        Component rendered = messages.render((Locale) null, "exchange.payment-failed", ShopText.resolvers(
            ShopText.values(messages, null, Map.of("amount", "40", "reason", name),
                Map.of("currency", "exchange.currency.money"))));

        assertThat(PLAIN.serialize(rendered))
            .isEqualTo("The payment of 40 money did not go through: " + name + ". Nothing was taken.");
    }

    @Test
    void theButtonOfACategoryShowsTheNumbersOfTheCategory() {
        Messages messages = messages();
        ShopButtonView view = ShopButtonView.of(ShopFixtures.shipped().find("mythical").orElseThrow(), 1);

        var lore = messages.lines(Locale.ENGLISH, ShopKind.CATEGORY_TEXT + ".lore",
            ShopText.resolvers(ShopText.values(messages, Locale.ENGLISH, view.tags(), view.named())));
        Component name = messages.render(Locale.ENGLISH, ShopKind.CATEGORY_TEXT + ".name",
            ShopText.resolvers(ShopText.values(messages, Locale.ENGLISH, view.tags(), view.named())));

        assertThat(PLAIN.serialize(name)).isEqualTo("Mythical");
        assertThat(lore).extracting(PLAIN::serialize).containsExactly("One random book of this category.", "",
            "Price: 120 levels", "Success: 1% to 15%", "Destroy if it fails: 20% to 95%", "Level: 1 to 10", "",
            "Click to buy one book.");
    }

    @Test
    void theButtonOfACategoryWarnsOfALostPlace() {
        Messages messages = messages();
        ShopButtonView view = ShopButtonView.of(ShopFixtures.shipped().find("mythical").orElseThrow(), 1);

        var lore = messages.lines(Locale.ENGLISH, ShopKind.CATEGORY_FAIL_SLOT_LORE,
            ShopText.resolvers(ShopText.values(messages, Locale.ENGLISH, view.tags(), view.named())));

        assertThat(lore).extracting(PLAIN::serialize).containsExactly("One random book of this category.", "",
            "Price: 120 levels", "Success: 1% to 15%", "Destroy if it fails: 20% to 95%", "Level: 1 to 10", "",
            "A book that fails without destroying", "takes one place for an enchantment",
            "from the item, unless it raises a level.", "", "Click to buy one book.");
    }

    @Test
    void theScramblerButtonSaysItBuysOne() {
        Messages messages = messages();
        ShopButtonView view = ShopButtonView.of(new ShopOffer(ShopItem.SCRAMBLER, "", ShopItem.SCRAMBLER.percent(),
            new Price(true, 5, "xp_levels")), true);

        var lore = messages.lines(Locale.ENGLISH, ShopKind.SCRAMBLER_TEXT + ".lore",
            ShopText.resolvers(ShopText.values(messages, Locale.ENGLISH, view.tags(), view.named())));

        assertThat(lore).extracting(PLAIN::serialize).endsWith("Price: 5 levels", "", "Click to buy one scrambler.");
    }

    @Test
    void theButtonOfAnUnavailableCategoryIsWrittenInTheLangFile() throws Exception {
        Messages messages = messages();
        ShopButtonView view = ShopButtonView.of(ShopFixtures.shipped().find("rare").orElseThrow(), 0);

        var lore = messages.lines(null, ShopKind.UNAVAILABLE_TEXT + ".lore",
            ShopText.resolvers(ShopText.values(messages, null, view.tags(), view.named())));

        assertThat(view.available()).isFalse();
        assertThat(lore).extracting(PLAIN::serialize)
            .containsExactly("Not for sale.", "No enchantment of this category is enabled.");
        assertThat(Files.exists(folder.resolve("lang/en.yml"))).isTrue();
    }
}
