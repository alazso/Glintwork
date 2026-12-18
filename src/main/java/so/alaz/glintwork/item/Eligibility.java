package so.alaz.glintwork.item;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.item.Verdict.Reason;

/**
 * The one answer to whether an enchantment at a level may go on an item. Every route that adds or raises an
 * enchantment asks here: books, commands, the blacksmith, kits and the API.
 *
 * <p>The rules, in the order they are checked: the enchantment exists, the level is 1 or more, the enchantment is
 * switched on, the item is in one of its groups, no enchantment on the item conflicts with it in either
 * direction, the level is not above its highest, the item has a free place under its limit (see {@link #slots})
 * unless it already holds the enchantment, and the applicant has the permission when the settings ask for one.
 */
public final class Eligibility {

    /** The permission that sets a rule aside for a route that offers a bypass. */
    public static final String BYPASS = "glintwork.bypass.policy";
    /** The start of the permission for one enchantment, followed by its id. */
    public static final String ENCHANT = "glintwork.enchant.";
    /** The permission that answers for every enchantment whose own permission is not set. */
    public static final String ENCHANT_ALL = ENCHANT + "*";
    /** The highest level a bypass can put on an item. */
    public static final int HIGHEST_LEVEL = 255;

    private final Supplier<EnchantmentRegistry> registry;
    private final Supplier<ItemGroups> groups;
    private final Supplier<EnchantSettings> settings;
    private final Consumer<String> log;

    /**
     * @param registry gives the enchantments in effect
     * @param groups gives the item groups in effect
     * @param settings gives the rules of {@code config.yml}
     * @param log receives one line for each bypass
     */
    public Eligibility(Supplier<EnchantmentRegistry> registry, Supplier<ItemGroups> groups,
                       Supplier<EnchantSettings> settings, Consumer<String> log) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.log = Objects.requireNonNull(log, "log");
    }

    /**
     * One question.
     *
     * @param enchantment the id of the enchantment
     * @param level the level it would have on the item
     * @param state what the item holds now
     * @param material the id of the item, such as {@code diamond_sword}
     * @param vanilla the number of vanilla enchantments on the item
     * @param applicant who asks
     */
    public record Request(String enchantment, int level, ItemState state, String material, int vanilla,
                          Applicant applicant) {
    }

    /**
     * The permissions of an applicant, where {@link #ENCHANT_ALL} answers for the permission of one enchantment
     * that is not set.
     *
     * @param set whether a permission is set for the applicant, by a grant, a denial or a declared default
     * @param has whether the applicant holds a permission
     */
    public static Predicate<String> permissions(Predicate<String> set, Predicate<String> has) {
        return permission -> permission.startsWith(ENCHANT) && !set.test(permission)
            ? has.test(ENCHANT_ALL) : has.test(permission);
    }

    /**
     * The most enchantments the item of {@code state} holds for an applicant without a limit permission, from 0 to
     * the higher of the base limit and the limit of the settings.
     */
    public int limit(ItemState state) {
        return slots(state, Applicant.SYSTEM).limit();
    }

    /**
     * The numbers that make the limit of the item of {@code state} for {@code applicant}: the base and the maximum
     * of the settings, raised by the limit permissions the applicant lists, and the slot value of the item. Books,
     * commands and slot crystals ask here for the limit.
     */
    public SlotLimit slots(ItemState state, Applicant applicant) {
        return SlotLimit.of(settings.get(), state.slots(), applicant.granted());
    }

    /** The places of the limit that the item of {@code state} with {@code vanilla} vanilla enchantments uses. */
    public int used(ItemState state, int vanilla) {
        return (int) Math.min(Integer.MAX_VALUE,
            (long) state.enchants().size() + (settings.get().countVanilla() ? Math.max(0, vanilla) : 0));
    }

    /**
     * The places of the limit the item of {@code state} with {@code vanilla} vanilla enchantments has free for
     * {@code applicant}: its limit less the places it uses, and 0 when it uses as many or more.
     */
    public int free(ItemState state, int vanilla, Applicant applicant) {
        return slots(state, applicant).free(used(state, vanilla));
    }

    /** Answers {@code request} by the rules alone. */
    public Verdict check(Request request) {
        return check(request, false);
    }

    /**
     * Answers {@code request}. With {@code bypass}, an applicant who holds {@link #BYPASS} is allowed past every
     * rule except an unknown enchantment and a level outside 1 to {@link #HIGHEST_LEVEL}; the verdict then names
     * the rule that was set aside. The caller passes that verdict to {@link #record} once the item is written.
     */
    public Verdict check(Request request, boolean bypass) {
        Verdict verdict = rules(request);
        if (verdict.reason() == Reason.NONE || !bypass || verdict.reason() == Reason.UNKNOWN
            || request.level() < 1 || request.level() > HIGHEST_LEVEL || !request.applicant().has(BYPASS)) {
            return verdict;
        }
        return new Verdict(verdict.reason(), true, verdict.details());
    }

    /** Writes the log line of a bypass. Does nothing for a verdict that set no rule aside. */
    public void record(Request request, Verdict verdict) {
        if (verdict.bypassed()) {
            log.accept(request.applicant().name() + " bypassed the enchantment policy: " + request.enchantment()
                + " " + request.level() + " on " + request.material() + ", which the rule "
                + verdict.reason().name().toLowerCase(java.util.Locale.ROOT) + " refuses.");
        }
    }

    private Verdict rules(Request request) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("enchantment", request.enchantment());
        details.put("level", Integer.toString(request.level()));
        details.put("item", request.material());
        EnchantmentDefinition definition = registry.get().find(request.enchantment()).orElse(null);
        if (definition == null) {
            return new Verdict(Reason.UNKNOWN, false, details);
        }
        details.put("max", Integer.toString(definition.maxLevel()));
        if (request.level() < 1) {
            return new Verdict(Reason.LEVEL, false, details);
        }
        if (!definition.enabled()) {
            return new Verdict(Reason.DISABLED, false, details);
        }
        if (!groups.get().matches(definition.groups(), request.material())) {
            details.put("groups", String.join(", ", definition.groups().stream().sorted().toList()));
            return new Verdict(Reason.ITEM, false, details);
        }
        for (String held : request.state().enchants().keySet().stream().sorted().toList()) {
            if (!held.equals(definition.id()) && registry.get().conflict(definition.id(), held)) {
                details.put("other", held);
                return new Verdict(Reason.CONFLICT, false, details);
            }
        }
        if (request.level() > definition.maxLevel()) {
            return new Verdict(Reason.LEVEL, false, details);
        }
        if (request.state().level(definition.id()) == 0) {
            SlotLimit slots = slots(request.state(), request.applicant());
            if (used(request.state(), request.vanilla()) >= slots.limit()) {
                details.put("limit", Integer.toString(slots.limit()));
                details.put("base_limit", Integer.toString(slots.base()));
                details.put("item_slots", Integer.toString(slots.value()));
                details.put("max_limit", Integer.toString(slots.maximum()));
                return new Verdict(Reason.LIMIT, false, details);
            }
        }
        if (settings.get().requirePermission() && !request.applicant().has(ENCHANT + definition.id())) {
            details.put("permission", ENCHANT + definition.id());
            return new Verdict(Reason.PERMISSION, false, details);
        }
        return Verdict.ALLOWED;
    }
}
