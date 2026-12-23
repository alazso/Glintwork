package so.alaz.glintwork.ce;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Turns a name a command of CrazyEnchantments 2.9.0 took into the name the Glintwork command takes. A name that
 * stands for nothing is given back as it was typed. Immutable.
 */
public final class CeNames {

    private static final List<Named> DUSTS = List.of(
        new Named("success", List.of("s", "success"), "SuccessDust"),
        new Named("destroy", List.of("d", "destroy"), "DestroyDust"),
        new Named("mystery", List.of("m", "mystery"), "MysteryDust"),
        new Named("failed", List.of("f", "failed"), "FailedDust"));

    private static final List<Named> SCROLLS = List.of(
        new Named("black", List.of("b", "black", "blackscroll"), ""),
        new Named("white", List.of("w", "white", "whitescroll"), ""),
        new Named("transmog", List.of("t", "transmog", "transmogscroll"), ""));

    private final CeAliases aliases;

    /** @param aliases the enchantment keys of CrazyEnchantments */
    public CeNames(CeAliases aliases) {
        this.aliases = Objects.requireNonNull(aliases, "aliases");
    }

    /**
     * One name of Glintwork.
     *
     * @param id the name Glintwork takes
     * @param known the names that stand for it without regard to letter case
     * @param config a text that stands for it wherever the typed name is a part of it, in the same letter case, or
     *     an empty text for none
     */
    private record Named(String id, List<String> known, String config) {

        boolean matches(String name) {
            return known.contains(name.toLowerCase(Locale.ROOT)) || !config.isEmpty() && config.contains(name);
        }
    }

    /** The Glintwork id of the enchantment with the CrazyEnchantments key {@code name}. */
    public String enchantment(String name) {
        return aliases.id(name).orElse(name);
    }

    /**
     * The dust kind of Glintwork for the dust name {@code name}: a letter or a word of {@code s}, {@code success},
     * {@code d}, {@code destroy}, {@code m}, {@code mystery}, {@code f} and {@code failed} in any letter case, or
     * a part of {@code SuccessDust}, {@code DestroyDust}, {@code MysteryDust} or {@code FailedDust} in that
     * letter case. Of several kinds a name stands for, the first in that order is given.
     */
    public String dust(String name) {
        return first(DUSTS, name);
    }

    /**
     * The scroll kind of Glintwork for the scroll name {@code name}: {@code b}, {@code black}, {@code blackscroll},
     * {@code w}, {@code white}, {@code whitescroll}, {@code t}, {@code transmog} or {@code transmogscroll} in any
     * letter case.
     */
    public String scroll(String name) {
        return first(SCROLLS, name);
    }

    /** The CrazyEnchantments key of the Glintwork enchantment {@code id}, or {@code id} for one it does not have. */
    public String key(String id) {
        return aliases.key(id).orElse(id);
    }

    private static String first(List<Named> names, String name) {
        return names.stream().filter(named -> named.matches(name)).map(Named::id).findFirst().orElse(name);
    }
}
