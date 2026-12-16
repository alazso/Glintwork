package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class TinkererFileTest {

    private static final String VALID = """
        config-version: 1
        currency: money
        mystery-dust-percent: 30
        books:
          reward: mystery-dust
          base: 1
          per-level: 2
          enchantments:
            viper: 5
        items:
          reward: currency
          base: 0
          per-level: 10
          enchantments:
            minecraft:mending: 40
        """;

    private static TinkererFile read(String text) throws ConfigLoadException {
        return TinkererFile.read(StrictYaml.parse(text, TinkererFile.NAME), TinkererFile.NAME);
    }

    private static ConfigLoadException failure(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text));
    }

    @Test
    void theShippedFileHoldsTheDefaults() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/" + TinkererFile.NAME)) {
            TinkererFile shipped = read(new String(stream.readAllBytes(), StandardCharsets.UTF_8));

            assertThat(shipped).isEqualTo(new TinkererFile("money", 30,
                new TinkererFile.Rates(TinkererFile.Reward.XP_BOTTLE, 25, 25, Map.of()),
                new TinkererFile.Rates(TinkererFile.Reward.XP_BOTTLE, 0, 10, Map.of("minecraft:mending", 40,
                    "minecraft:binding_curse", 0, "minecraft:vanishing_curse", 0))));
        }
    }

    @Test
    void everyKeyIsRead() throws Exception {
        TinkererFile file = read(VALID);

        assertThat(file.currency()).isEqualTo("money");
        assertThat(file.dustPercent()).isEqualTo(30);
        assertThat(file.books()).isEqualTo(new TinkererFile.Rates(TinkererFile.Reward.MYSTERY_DUST, 1, 2,
            Map.of("viper", 5)));
        assertThat(file.items().reward()).isEqualTo(TinkererFile.Reward.CURRENCY);
        assertThat(file.items().perLevel("minecraft:mending")).isEqualTo(40);
        assertThat(file.items().perLevel("minecraft:sharpness")).isEqualTo(10);
        assertThat(read(VALID.replace("  enchantments:\n    minecraft:mending: 40\n", "")).items().enchantments())
            .isEmpty();
    }

    @Test
    void aNegativeAmountIsAnErrorNamingItsPath() {
        assertThat(failure(VALID.replace("base: 1", "base: -1").replace("viper: 5", "viper: -5")).problems())
            .extracting(ConfigProblem::path)
            .containsExactlyInAnyOrder("books.base", "books.enchantments.viper");
        assertThat(failure(VALID.replace("per-level: 10", "per-level: 1000000001")).problems())
            .extracting(ConfigProblem::path).containsExactly("items.per-level");
    }

    @Test
    void anUnknownRewardOrCurrencyIsAnError() {
        assertThat(failure(VALID.replace("reward: currency", "reward: diamonds")).problems())
            .extracting(ConfigProblem::path).containsExactly("items.reward");
        assertThat(failure(VALID.replace("currency: money", "currency: gems")).problems())
            .extracting(ConfigProblem::path).containsExactly("currency");
        assertThat(failure(VALID.replace("mystery-dust-percent: 30", "mystery-dust-percent: 0")).problems())
            .extracting(ConfigProblem::path).containsExactly("mystery-dust-percent");
    }

    @Test
    void mysteryDustIsForBooksOnly() {
        ConfigLoadException failure = failure(VALID.replace("reward: currency", "reward: mystery-dust"));

        assertThat(failure.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("items.reward");
            assertThat(problem.message()).contains("only books");
        });
        assertThat(failure.getMessage()).startsWith(TinkererFile.NAME);
    }

    @Test
    void aScalarWhereAGroupBelongsIsAnError() {
        assertThat(failure(VALID.replace("  enchantments:\n    viper: 5\n", "  enchantments: 5\n"))
            .problems()).extracting(ConfigProblem::path).containsExactly("books.enchantments");
        assertThat(failure("config-version: 1\ncurrency: money\nmystery-dust-percent: 30\nbooks: 5\n").problems())
            .extracting(ConfigProblem::path).containsExactlyInAnyOrder("books", "items");
    }

    @Test
    void aKeyThatIsNoEnchantmentOrUnknownIsAnError() {
        assertThat(failure(VALID.replace("viper: 5", "Not An Id: 5")).problems())
            .extracting(ConfigProblem::path).containsExactly("books.enchantments.Not An Id");
        assertThat(failure(VALID.replace("  base: 0", "  base: 0\n  bonus: 3")).problems())
            .extracting(ConfigProblem::path).containsExactly("items.bonus");
        assertThat(failure(VALID.replace("  base: 1\n", "")).problems())
            .extracting(ConfigProblem::path).containsExactly("books.base");
    }

    @Test
    void aKeyThatIsNeitherAGlintworkNorAServerEnchantmentIsWarnedAboutWithAFixWhereOneIsKnown() throws Exception {
        TinkererFile file = read(VALID.replace("    viper: 5\n", "    viper: 5\n    vipr: 3\n    sharpness: 0\n")
            .replace("    minecraft:mending: 40\n", "    minecraft:mending: 40\n    minecraft:mendng: 40\n"
                + "    minecraft:sweeping: 1\n    sweeping_edge: 2\n"));
        Set<String> catalog = Set.of("viper", "lifesteal");
        Set<String> server = Set.of("minecraft:sharpness", "minecraft:mending", "minecraft:sweeping_edge",
            "pack:sweeping_edge");

        assertThat(file.unknownEnchantments(catalog, server)).containsExactly(
            "books.enchantments.vipr is neither a Glintwork enchantment nor an enchantment of the server, so it"
                + " matches nothing.",
            "books.enchantments.sharpness is neither a Glintwork enchantment nor an enchantment of the server, so"
                + " it matches nothing; did you mean minecraft:sharpness?",
            "items.enchantments.minecraft:mendng is neither a Glintwork enchantment nor an enchantment of the"
                + " server, so it matches nothing.",
            "items.enchantments.minecraft:sweeping is neither a Glintwork enchantment nor an enchantment of the"
                + " server, so it matches nothing.",
            "items.enchantments.sweeping_edge is neither a Glintwork enchantment nor an enchantment of the server,"
                + " so it matches nothing; did you mean minecraft:sweeping_edge?");
        assertThat(read(VALID).unknownEnchantments(catalog, server)).isEmpty();
        assertThat(read(VALID.replace("    viper: 5\n", "    edge: 5\n"))
            .unknownEnchantments(catalog, Set.of("pack:edge", "other:edge", "minecraft:mending"))).singleElement()
            .satisfies(warning -> assertThat(warning).endsWith("did you mean other:edge?"));
    }

    @Test
    void eachRewardHasTheNameTheFileUses() {
        assertThat(TinkererFile.Reward.of("xp-bottle")).contains(TinkererFile.Reward.XP_BOTTLE);
        assertThat(TinkererFile.Reward.of("mystery-dust")).contains(TinkererFile.Reward.MYSTERY_DUST);
        assertThat(TinkererFile.Reward.of("currency")).contains(TinkererFile.Reward.CURRENCY);
        assertThat(TinkererFile.Reward.of("XP_BOTTLE")).isEmpty();
    }
}
