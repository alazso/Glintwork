package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.config.TinkererFile.Reward;
import so.alaz.glintwork.hook.Currencies;
import so.alaz.glintwork.hook.XpMath;

/** What the tinkerer pays for an item, and the totals of a sale. */
public final class TinkererPayout {

    /** The most experience points one sale pays, which one bottle holds. */
    public static final long MOST_POINTS = 1_000_000_000;
    /** The most mystery dust one sale pays: a full inventory of stacks of 64. */
    public static final long MOST_DUST = 36L * 64;

    /** The key of the message for an item that is a token other than a book. */
    public static final String TOKEN = "tinkerer.refused.token";
    /** The key of the message for an item that holds data of a newer Glintwork. */
    public static final String NEWER = "tinkerer.refused.newer";
    /** The key of the message for an item without an enchantment. */
    public static final String NOT_ENCHANTED = "tinkerer.refused.not-enchanted";
    /** The key of the message for a book that is paid in mystery dust while none is handed out. */
    public static final String NO_DUST = "tinkerer.refused.no-chances";
    /** The key of the message for an item that would pay nothing. */
    public static final String WORTHLESS = "tinkerer.refused.worthless";
    /** The key of the message for an item that would take a total above what one sale pays. */
    public static final String TOO_MUCH = "tinkerer.refused.too-much";
    /** The start of the key of the line of a payout, followed by the id of its reward. */
    public static final String PAID = "tinkerer.paid.";
    /** The start of the key of the display name of a currency, followed by its id. */
    public static final String CURRENCY = "exchange.currency.";

    private TinkererPayout() {
    }

    /** What an item is to the tinkerer. */
    public enum Kind {
        /** An enchantment book of Glintwork, or one of another plugin that Glintwork reads. */
        BOOK,
        /** An item that is no token. It may hold enchantments. */
        ITEM,
        /** A lost book, dust, scroll, scrambler, bottle or other token that is no book. */
        TOKEN,
        /** An item that holds data of a newer Glintwork, which this build neither reads nor writes. */
        NEWER
    }

    /**
     * One stack of the inventory, as the tinkerer reads it.
     *
     * @param kind what the item is
     * @param enchantments the level of each enchantment by the id of a Glintwork enchantment or the key of a
     *     vanilla one: the enchantment of a book, or every enchantment of an item
     * @param amount the size of the stack
     */
    public record Item(Kind kind, Map<String, Integer> enchantments, int amount) {

        /** Copies the map and keeps its order. */
        public Item {
            Objects.requireNonNull(kind, "kind");
            enchantments = Collections.unmodifiableMap(new LinkedHashMap<>(enchantments));
        }
    }

    /**
     * What a stack pays.
     *
     * @param refusal the key of the message that says why the stack cannot be sold, or {@code null} when it can
     * @param reward what the stack is paid in, or {@code null} when it cannot be sold
     * @param amount how much of the reward the whole stack pays, or 0 when it cannot be sold
     */
    public record Appraisal(@Nullable String refusal, @Nullable Reward reward, long amount) {

        /** Whether the stack can be sold. */
        public boolean sellable() {
            return refusal == null;
        }

        private static Appraisal refused(String refusal) {
            return new Appraisal(refusal, null, 0);
        }
    }

    /**
     * The most of {@code currency} one sale pays: {@link Integer#MAX_VALUE} levels, {@link XpMath#MAX_POINTS}
     * experience points, and {@link Long#MAX_VALUE} of any other currency.
     */
    public static long mostMoney(String currency) {
        return switch (currency) {
            case Currencies.XP_LEVELS -> Integer.MAX_VALUE;
            case Currencies.XP_POINTS -> XpMath.MAX_POINTS;
            default -> Long.MAX_VALUE;
        };
    }

    /**
     * What a sale pays in each reward.
     *
     * @param points the experience points of the bottle
     * @param dust the number of mystery dust
     * @param money the amount of the currency
     */
    public record Totals(long points, long dust, long money) {

        /** A sale that pays nothing. */
        public static final Totals NONE = new Totals(0, 0, 0);

        /** What {@code amount} of {@code reward} pays. */
        public static Totals of(Reward reward, long amount) {
            return NONE.plus(reward, amount);
        }

        /**
         * These totals with {@code amount} more of {@code reward}.
         *
         * @throws ArithmeticException when a total would overflow a long
         */
        public Totals plus(Reward reward, long amount) {
            return switch (reward) {
                case XP_BOTTLE -> new Totals(Math.addExact(points, amount), dust, money);
                case MYSTERY_DUST -> new Totals(points, Math.addExact(dust, amount), money);
                case CURRENCY -> new Totals(points, dust, Math.addExact(money, amount));
            };
        }

        /**
         * Whether one sale can pay every total: {@link #MOST_POINTS}, {@link #MOST_DUST} and the
         * {@link #mostMoney most} of {@code currency}.
         */
        public boolean payable(String currency) {
            return points <= MOST_POINTS && dust <= MOST_DUST && money <= mostMoney(currency);
        }

        /** Whether the sale pays nothing. */
        public boolean empty() {
            return points == 0 && dust == 0 && money == 0;
        }
    }

    /**
     * One line that names a payout in the language file.
     *
     * @param key the key of the line
     * @param tags the plain values the line names, by placeholder
     * @param named the keys of the language file whose text the line names, by placeholder
     */
    public record Line(String key, Map<String, String> tags, Map<String, String> named) {

        /** Copies the maps. */
        public Line {
            tags = Map.copyOf(tags);
            named = Map.copyOf(named);
        }
    }

    /**
     * What {@code item} pays under {@code rates}. A token other than a book and an item of a newer Glintwork cannot
     * be sold, nor can an item without an enchantment. A book pays by the rates of books and any other item by the
     * rates of items: the base, plus for each enchantment its own base and its amount per level times its level, all
     * times the size of the stack. A stack that pays nothing, or more than one sale pays, cannot be sold, nor can
     * a stack paid in mystery dust while the rates hand none out.
     */
    public static Appraisal appraise(Item item, TinkererFile rates) {
        switch (item.kind()) {
            case TOKEN -> {
                return Appraisal.refused(TOKEN);
            }
            case NEWER -> {
                return Appraisal.refused(NEWER);
            }
            default -> {
                if (item.enchantments().isEmpty()) {
                    return Appraisal.refused(NOT_ENCHANTED);
                }
            }
        }
        TinkererFile.Rates kind = item.kind() == Kind.BOOK ? rates.books() : rates.items();
        if (kind.reward() == Reward.MYSTERY_DUST && !rates.dust()) {
            return Appraisal.refused(NO_DUST);
        }
        long amount;
        try {
            long each = kind.base();
            for (Map.Entry<String, Integer> enchantment : item.enchantments().entrySet()) {
                String id = enchantment.getKey();
                each = Math.addExact(each, Math.addExact(kind.baseOf(id),
                    Math.multiplyExact((long) kind.perLevel(id), enchantment.getValue())));
            }
            amount = Math.multiplyExact(each, Math.max(1, item.amount()));
            if (amount > 0 && !Totals.of(kind.reward(), amount).payable(rates.currency())) {
                return Appraisal.refused(TOO_MUCH);
            }
        } catch (ArithmeticException overflow) {
            return Appraisal.refused(TOO_MUCH);
        }
        return amount <= 0 ? Appraisal.refused(WORTHLESS) : new Appraisal(null, kind.reward(), amount);
    }

    /**
     * The lines that name what {@code totals} pay, one for each reward above zero, in the order bottle, dust,
     * currency. The line of a bottle names its {@code points}, that of dust its {@code amount} and
     * {@code percent}, that of the currency its {@code amount} and {@code currency}, the name of the currency.
     */
    public static List<Line> lines(Totals totals, TinkererFile rates) {
        List<Line> lines = new ArrayList<>();
        if (totals.points() > 0) {
            lines.add(new Line(PAID + Reward.XP_BOTTLE.id(), Map.of("points", Long.toString(totals.points())),
                Map.of()));
        }
        if (totals.dust() > 0) {
            lines.add(new Line(PAID + Reward.MYSTERY_DUST.id(), Map.of("amount", Long.toString(totals.dust()),
                "percent", Integer.toString(rates.dustPercent())), Map.of()));
        }
        if (totals.money() > 0) {
            lines.add(new Line(PAID + Reward.CURRENCY.id(), Map.of("amount", Long.toString(totals.money()),
                "currency", rates.currency()), Map.of("currency", CURRENCY + rates.currency())));
        }
        return lines;
    }
}
