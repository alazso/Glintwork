package so.alaz.glintwork.command;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.item.StoredEnchant;

/** What the inspect and explain subcommands show. */
public final class Reports {

    /** The most attempts explain shows. */
    public static final int SHOWN = 10;

    private Reports() {
    }

    /** Whether a stored enchantment takes part in anything where it is, and why not. */
    public enum Standing {
        /** It takes part. */
        ACTIVE,
        /** No file defines its id. */
        UNKNOWN,
        /** Its definition has {@code enabled: false}. */
        DISABLED,
        /** The item is in a slot the enchantment does not count in. */
        WRONG_SLOT,
        /** The holder has the deny permission of the enchantment. */
        DENIED;

        /** The end of the key of its text in the language file. */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * The standing of {@code stored} on an item in {@code slot}.
     *
     * @param natural the slot the item type is worn or held in by itself, or {@code null} when it has none
     * @param denied whether the holder has the deny permission of the enchantment
     */
    public static Standing standing(StoredEnchant stored, Slot slot, @Nullable Slot natural, boolean denied) {
        EnchantmentDefinition definition = stored.definition();
        if (definition == null) {
            return Standing.UNKNOWN;
        }
        if (!definition.enabled()) {
            return Standing.DISABLED;
        }
        if (definition.slots().isEmpty() ? slot != natural : !definition.slots().contains(slot)) {
            return Standing.WRONG_SLOT;
        }
        return denied ? Standing.DENIED : Standing.ACTIVE;
    }

    /**
     * One attempt as explain shows it.
     *
     * @param ago how long ago it was, such as {@code 12s} or {@code 3m 5s}
     * @param attempt the attempt
     */
    public record Shown(String ago, Attempt attempt) {

        /** What decided the outcome and what the effects reported, joined, or empty. */
        public String detail() {
            List<String> parts = new ArrayList<>();
            if (!attempt.detail().isEmpty()) {
                parts.add(attempt.detail());
            }
            parts.addAll(attempt.notes());
            return String.join("; ", parts);
        }
    }

    /** The latest {@link #SHOWN} attempts of {@code enchantment} among {@code attempts}, newest first. */
    public static List<Shown> explain(List<Attempt> attempts, String enchantment, long nowMillis) {
        List<Shown> shown = new ArrayList<>();
        for (int index = attempts.size() - 1; index >= 0 && shown.size() < SHOWN; index--) {
            Attempt attempt = attempts.get(index);
            if (attempt.enchantment().equals(enchantment)) {
                long seconds = Math.max(0, (nowMillis - attempt.millis()) / 1000);
                shown.add(new Shown(seconds < 60 ? seconds + "s" : seconds / 60 + "m " + seconds % 60 + "s", attempt));
            }
        }
        return shown;
    }
}
