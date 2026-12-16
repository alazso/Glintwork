package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Verdict;

class CommandHelpersTest {

    private static LiteralArgumentBuilder<String> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static RequiredArgumentBuilder<String, ?> word(String name) {
        return RequiredArgumentBuilder.argument(name, StringArgumentType.word());
    }

    private static CommandNode<String> tree() {
        return literal("glintwork").executes(context -> 1)
            .then(literal("reload").requires("admin"::equals).executes(context -> 1))
            .then(literal("help").executes(context -> 1))
            .then(literal("add").requires("admin"::equals).then(word("enchantment").executes(context -> 1)
                .then(RequiredArgumentBuilder.<String, Integer>argument("level", IntegerArgumentType.integer(1))
                    .executes(context -> 1).then(word("player").executes(context -> 1)))))
            .then(literal("give").requires("admin"::equals).then(word("item").then(word("enchantment")
                .executes(context -> 1).then(word("player").executes(context -> 1)))))
            .build();
    }

    @Test
    void usageListsEachSubcommandWithRequiredAndOptionalArguments() {
        assertThat(Usage.of(tree(), "admin")).extracting(Usage.Line::text).containsExactly(
            "add <enchantment> [level] [player]", "give <item> <enchantment> [player]", "help", "reload");
    }

    @Test
    void usageLeavesOutWhatTheSourceMayNotUse() {
        assertThat(Usage.of(tree(), "player")).extracting(Usage.Line::name).containsExactly("help");
    }

    @Test
    void usageFollowsOnlyArgumentsTheSourceMayUse() {
        CommandNode<String> root = literal("glintwork")
            .then(literal("limit").executes(context -> 1)
                .then(word("player").requires("admin"::equals).executes(context -> 1)))
            .then(literal("pick").then(word("secret").requires("admin"::equals).executes(context -> 1))
                .then(word("open").executes(context -> 1)))
            .build();

        assertThat(Usage.of(root, "player")).extracting(Usage.Line::text).containsExactly("limit", "pick <open>");
        assertThat(Usage.of(root, "admin")).extracting(Usage.Line::text)
            .containsExactly("limit [player]", "pick <secret>");
    }

    @Test
    void aRefusedWriteOfAnAllowedChangeIsBlamedOnTheItemAndNotOnThePolicy() {
        Map<String, String> details = Map.of("enchantment", "lifesteal", "level", "9", "max", "5");

        assertThat(GlintworkCommand.refusalKey(Verdict.ALLOWED)).isEqualTo("command.newer-item");
        assertThat(GlintworkCommand.refusalKey(new Verdict(Verdict.Reason.LEVEL, true, details)))
            .isEqualTo("command.newer-item");
        assertThat(GlintworkCommand.refusalKey(new Verdict(Verdict.Reason.LEVEL, false, details)))
            .isEqualTo("policy.level");
    }

    private static Categories categories() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (var in = CommandHelpersTest.class.getResourceAsStream("/categories.yml")) {
            yaml.loadFromString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        return Categories.read(yaml, "categories.yml");
    }

    private static EnchantmentDefinition definition(String... categories) {
        return new EnchantmentDefinition("viper", true, 3, Set.of("sword"), Set.of(), Set.of(categories), Set.of(),
            List.of(), List.of(), null);
    }

    private static RandomGenerator fixed(long value) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                return value;
            }

            @Override
            public int nextInt(int bound) {
                return value == 0 ? 0 : bound - 1;
            }
        };
    }

    @Test
    void aBookDrawsItsPercentsFromTheRarestCategoryOfTheEnchantment() throws Exception {
        Categories categories = categories();
        var common = categories.find("common").orElseThrow();
        var legendary = categories.find("legendary").orElseThrow();
        assertThat(legendary.rarity()).isGreaterThan(common.rarity());

        Book low = BookRates.draw(definition("common", "legendary"), 2, categories, null, null, fixed(0));
        Book high = BookRates.draw(definition("common", "legendary"), 2, categories, null, null, fixed(1));

        assertThat(low).isEqualTo(new Book("viper", 2, legendary.success().min(), legendary.destroy().min()));
        assertThat(high).isEqualTo(new Book("viper", 2, legendary.success().max(), legendary.destroy().max()));
    }

    @Test
    void givenPercentsAreKeptAndAnEnchantmentInNoCategoryGetsAFullSuccess() throws Exception {
        Categories categories = categories();

        assertThat(BookRates.draw(definition("common"), 1, categories, 7, 9, fixed(1)))
            .isEqualTo(new Book("viper", 1, 7, 9));
        assertThat(BookRates.draw(definition(), 1, categories, null, null, fixed(1)))
            .isEqualTo(new Book("viper", 1, 100, 0));
        assertThat(BookRates.draw(definition("gone"), 3, categories, null, 40, fixed(1)))
            .isEqualTo(new Book("viper", 3, 100, 40));
    }
}
