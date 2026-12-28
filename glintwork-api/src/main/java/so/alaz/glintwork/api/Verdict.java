package so.alaz.glintwork.api;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/** What the rules of Glintwork say about one enchantment at one level on one item. Implemented by Glintwork. */
public interface Verdict {

    /** Whether the change may go ahead: no rule refuses it, or {@link #bypassed()} set the rule aside. */
    boolean allowed();

    /** The rule that refuses the change, also when {@link #bypassed()} set it aside, or {@code null} when none does. */
    @Nullable Refusal refusal();

    /** Whether {@link #refusal()} was set aside for an applicant who holds {@code glintwork.bypass.policy}. */
    boolean bypassed();

    /**
     * The values the rule names, by the placeholders of Glintwork's own messages: {@code enchantment}, {@code level}
     * and {@code item}, the id of the item such as {@code diamond_sword}; {@code max} for a known enchantment;
     * {@code groups} for {@link Refusal#ITEM}; {@code other} for {@link Refusal#CONFLICT}; {@code limit},
     * {@code base_limit}, {@code item_slots} and {@code max_limit} for {@link Refusal#LIMIT}; {@code permission} for
     * {@link Refusal#PERMISSION}. Empty when no rule refuses.
     */
    Map<String, String> details();
}
