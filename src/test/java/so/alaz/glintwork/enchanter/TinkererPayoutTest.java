package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.Map;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.Currencies;
import so.alaz.glintwork.hook.XpMath;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.config.TinkererFile.Rates;
import so.alaz.glintwork.config.TinkererFile.Reward;
import so.alaz.glintwork.enchanter.TinkererPayout.Appraisal;
import so.alaz.glintwork.enchanter.TinkererPayout.Item;
import so.alaz.glintwork.enchanter.TinkererPayout.Kind;
import so.alaz.glintwork.enchanter.TinkererPayout.Line;
import so.alaz.glintwork.enchanter.TinkererPayout.Totals;

class TinkererPayoutTest {

    static final TinkererFile RATES = new TinkererFile("money", 25,
        new Rates(Reward.MYSTERY_DUST, 2, 3, Map.of("viper", 10)),
        new Rates(Reward.CURRENCY, 5, 4, Map.of("minecraft:mending", 50, "minecraft:vanishing_curse", 0)));

    @Test
    void aBookPaysTheBasePlusItsLevelTimesItsRateForEachBookOfTheStack() {
        assertThat(TinkererPayout.appraise(new Item(Kind.BOOK, Map.of("viper", 3), 1), RATES))
            .isEqualTo(new Appraisal(null, Reward.MYSTERY_DUST, 2 + 10 * 3));
        assertThat(TinkererPayout.appraise(new Item(Kind.BOOK, Map.of("lifesteal", 2), 4), RATES))
            .isEqualTo(new Appraisal(null, Reward.MYSTERY_DUST, 4 * (2 + 3 * 2)));
    }

    @Test
    void anItemPaysForEveryEnchantmentByIdOrVanillaKey() {
        Appraisal appraisal = TinkererPayout.appraise(new Item(Kind.ITEM,
            Map.of("minecraft:mending", 1, "minecraft:sharpness", 5, "viper", 2, "minecraft:vanishing_curse", 1), 1),
            RATES);

        assertThat(appraisal.sellable()).isTrue();
        assertThat(appraisal).isEqualTo(new Appraisal(null, Reward.CURRENCY, 5 + 50 + 4 * 5 + 4 * 2));
    }

    private static TinkererFile based(Reward reward, int base, int perLevel) {
        return new TinkererFile("money", 25, RATES.books(), new Rates(reward, 5, 4,
            Map.of("minecraft:sharpness", perLevel, "viper", 0), Map.of("minecraft:sharpness", base, "viper", 100)));
    }

    @Test
    void theBaseOfAnEntryIsPaidOnceForEachEnchantmentWhateverItsLevel() {
        TinkererFile rates = based(Reward.CURRENCY, 50, 2);

        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", 1), 1), rates).amount())
            .isEqualTo(5 + 50 + 2);
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", 5), 1), rates).amount())
            .isEqualTo(5 + 50 + 2 * 5);
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM,
            Map.of("minecraft:sharpness", 5, "viper", 3, "minecraft:looting", 2), 1), rates).amount())
            .isEqualTo(5 + 50 + 2 * 5 + 100 + 4 * 2);
    }

    @Test
    void aStackPaysTheBaseOfAnEntryForEachItem() {
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", 5), 16),
            based(Reward.CURRENCY, 50, 2)).amount()).isEqualTo(16 * (5 + 50 + 2 * 5));
    }

    @Test
    void aBaseThatOverflowsIsTooMuch() {
        TinkererFile rates = based(Reward.XP_BOTTLE, TinkererFile.MOST, 0);

        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", 1), 1), rates).refusal())
            .isEqualTo(TinkererPayout.TOO_MUCH);
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", Integer.MAX_VALUE), 64),
            based(Reward.CURRENCY, TinkererFile.MOST, TinkererFile.MOST)).refusal())
            .isEqualTo(TinkererPayout.TOO_MUCH);
    }

    @Test
    void aTokenANewerItemAnItemWithoutEnchantmentsAndAWorthlessItemAreNotSold() {
        assertThat(TinkererPayout.appraise(new Item(Kind.TOKEN, Map.of(), 1), RATES).refusal())
            .isEqualTo(TinkererPayout.TOKEN);
        assertThat(TinkererPayout.appraise(new Item(Kind.NEWER, Map.of("viper", 1), 1), RATES).refusal())
            .isEqualTo(TinkererPayout.NEWER);
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of(), 1), RATES).refusal())
            .isEqualTo(TinkererPayout.NOT_ENCHANTED);
        TinkererFile free = new TinkererFile("money", 25, RATES.books(), new Rates(Reward.CURRENCY, 0, 0, Map.of()));
        Appraisal worthless = TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:mending", 1), 1), free);
        assertThat(worthless).isEqualTo(new Appraisal(TinkererPayout.WORTHLESS, null, 0));
        assertThat(worthless.sellable()).isFalse();
    }

    @Test
    void aStackThatPaysMoreThanOneSaleCanIsNotSold() {
        assertThat(TinkererPayout.appraise(new Item(Kind.BOOK, Map.of("viper", 1_000), 64), RATES).refusal())
            .isEqualTo(TinkererPayout.TOO_MUCH);
        TinkererFile rich = new TinkererFile("money", 25, RATES.books(),
            new Rates(Reward.XP_BOTTLE, TinkererFile.MOST, TinkererFile.MOST, Map.of()));
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("viper", 5), 64), rich).refusal())
            .isEqualTo(TinkererPayout.TOO_MUCH);
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("viper", Integer.MAX_VALUE), 64),
            new TinkererFile("money", 25, RATES.books(), new Rates(Reward.CURRENCY, TinkererFile.MOST,
                TinkererFile.MOST, Map.of()))).refusal()).isEqualTo(TinkererPayout.TOO_MUCH);
    }

    @Test
    void totalsAddUpInEachRewardAndKnowWhatOneSalePays() {
        Totals totals = Totals.of(Reward.XP_BOTTLE, 5).plus(Reward.MYSTERY_DUST, 7).plus(Reward.CURRENCY, 9)
            .plus(Reward.XP_BOTTLE, 1);

        assertThat(totals).isEqualTo(new Totals(6, 7, 9));
        assertThat(totals.payable("money")).isTrue();
        assertThat(totals.empty()).isFalse();
        assertThat(Totals.NONE.empty()).isTrue();
        assertThat(new Totals(0, TinkererPayout.MOST_DUST + 1, 0).payable("money")).isFalse();
        assertThat(new Totals(TinkererPayout.MOST_POINTS + 1, 0, 0).payable("money")).isFalse();
        assertThatExceptionOfType(ArithmeticException.class)
            .isThrownBy(() -> Totals.of(Reward.CURRENCY, Long.MAX_VALUE).plus(Reward.CURRENCY, 1));
    }

    @Test
    void theCurrencyTotalStopsWhereTheCurrencyCanPay() {
        assertThat(TinkererPayout.mostMoney(Currencies.XP_LEVELS)).isEqualTo(Integer.MAX_VALUE);
        assertThat(TinkererPayout.mostMoney(Currencies.XP_POINTS)).isEqualTo(XpMath.MAX_POINTS);
        assertThat(TinkererPayout.mostMoney(Currencies.MONEY)).isEqualTo(Long.MAX_VALUE);
        assertThat(new Totals(0, 0, Integer.MAX_VALUE).payable(Currencies.XP_LEVELS)).isTrue();
        assertThat(new Totals(0, 0, Integer.MAX_VALUE + 1L).payable(Currencies.XP_LEVELS)).isFalse();
        assertThat(new Totals(0, 0, XpMath.MAX_POINTS + 1).payable(Currencies.XP_POINTS)).isFalse();
        assertThat(new Totals(0, 0, XpMath.MAX_POINTS + 1).payable(Currencies.MONEY)).isTrue();
    }

    @Test
    void aSaleInLevelsAtTheHighestRateIsRefusedPastWhatLevelsCanPay() {
        TinkererFile levels = new TinkererFile(Currencies.XP_LEVELS, 25, RATES.books(),
            new Rates(Reward.CURRENCY, 0, TinkererFile.MOST, Map.of()));
        Item sharpness = new Item(Kind.ITEM, Map.of("minecraft:sharpness", 3), 1);

        assertThat(TinkererPayout.appraise(sharpness, levels).refusal()).isEqualTo(TinkererPayout.TOO_MUCH);
        assertThat(TinkererPayout.appraise(sharpness, new TinkererFile(Currencies.MONEY, 25, RATES.books(),
            levels.items()))).isEqualTo(new Appraisal(null, Reward.CURRENCY, 3_000_000_000L));
        Item one = new Item(Kind.ITEM, Map.of("minecraft:sharpness", 1), 1);
        TinkererSelection<String> picked = TinkererSelection.<String>empty(levels)
            .toggle(0, "one", levels, stack -> one).selection().toggle(1, "one", levels, stack -> one).selection();
        TinkererSelection.Toggle<String> third = picked.toggle(2, "one", levels, stack -> one);

        assertThat(picked.totals()).isEqualTo(new Totals(0, 0, 2_000_000_000L));
        assertThat(third.refusal()).isEqualTo(TinkererPayout.TOO_MUCH);
        assertThat(third.selection()).isEqualTo(picked);
    }

    @Test
    void oneBottleHoldsAtMostAThousandMillionPoints() {
        TinkererFile bottles = new TinkererFile("money", 25, new Rates(Reward.XP_BOTTLE, 0, 0, Map.of()),
            new Rates(Reward.XP_BOTTLE, 0, TinkererFile.MOST, Map.of()));

        assertThat(TinkererPayout.MOST_POINTS).isEqualTo(1_000_000_000L);
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", 1), 1), bottles))
            .isEqualTo(new Appraisal(null, Reward.XP_BOTTLE, 1_000_000_000L));
        assertThat(TinkererPayout.appraise(new Item(Kind.ITEM, Map.of("minecraft:sharpness", 2), 1), bottles)
            .refusal()).isEqualTo(TinkererPayout.TOO_MUCH);
        assertThat(new Totals(TinkererPayout.MOST_POINTS, 0, 0).payable("money")).isTrue();
    }

    @Test
    void eachRewardAboveZeroHasALineInOrder() {
        assertThat(TinkererPayout.lines(new Totals(100, 3, 12), RATES)).containsExactly(
            new Line("tinkerer.paid.xp-bottle", Map.of("points", "100"), Map.of()),
            new Line("tinkerer.paid.mystery-dust", Map.of("amount", "3", "percent", "25"), Map.of()),
            new Line("tinkerer.paid.currency", Map.of("amount", "12", "currency", "money"),
                Map.of("currency", "exchange.currency.money")));
        assertThat(TinkererPayout.lines(new Totals(0, 0, 12), RATES)).extracting(Line::key)
            .containsExactly("tinkerer.paid.currency");
        assertThat(TinkererPayout.lines(Totals.NONE, RATES)).isEmpty();
    }
}
