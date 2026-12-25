package so.alaz.glintwork.info;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.Verdict;

/**
 * What the enchantments in effect are to the item in a hand, by the rules books and the blacksmith follow: every
 * mark is read from {@link Eligibility#check(Eligibility.Request)} without a bypass. Changes nothing. Immutable.
 *
 * @param status what the hand holds
 * @param slots the numbers of the limit of the item, or {@code null} for a status before {@link Status#NOTHING}
 * @param used the places of the limit the item uses, as {@link Eligibility#used} counts them
 * @param vanilla the places of {@code used} that vanilla enchantments take
 * @param entries one entry for each enchantment the item holds, in the order of the item, then one for each enabled
 *     enchantment it does not hold; empty for a status before {@link Status#NOTHING}
 */
public record HeldPlan(Status status, @Nullable SlotLimit slots, int used, int vanilla, List<HeldEntry> entries) {

    /** What a hand holds, in the order the gates are passed. */
    public enum Status {
        /** Nothing. */
        EMPTY,
        /** A book or another token, which goes on other items. */
        TOKEN,
        /** An item with data of a newer Glintwork. */
        NEWER,
        /** More than one item. */
        STACK,
        /** An item that holds no enchantment and that no enabled enchantment fits. */
        NOTHING,
        /** An item that holds an enchantment or that an enabled enchantment fits. */
        READY
    }

    /** Checks the status and copies the entries. */
    public HeldPlan {
        Objects.requireNonNull(status, "status");
        entries = List.copyOf(entries);
    }

    /**
     * The status alone: the gates of the hand, then {@link Status#READY} at the first enchantment the item holds or
     * the first of {@code enabled} that fits it. Equal to the status {@link #of} gives for the same arguments.
     *
     * @param piece the item as the blacksmith reads it, or {@code null} for an empty hand
     * @param enabled the enabled enchantments
     * @param eligibility the rules books follow
     * @param applicant the viewer, whose granted permissions are read at most once
     */
    public static Status status(BlacksmithPlan.@Nullable Piece piece, Collection<EnchantmentDefinition> enabled,
                                Eligibility eligibility, Applicant applicant) {
        Status gate = gate(piece);
        if (piece == null || gate != Status.READY) {
            return gate;
        }
        if (!piece.state().enchants().isEmpty()) {
            return Status.READY;
        }
        Applicant viewer = once(applicant);
        for (EnchantmentDefinition definition : enabled) {
            if (notOnItem(check(eligibility, piece, definition.id(), 1, viewer).reason()) != HeldMark.NO_FIT) {
                return Status.READY;
            }
        }
        return Status.NOTHING;
    }

    /**
     * The plan of {@code piece}. Each enchantment the item holds at level {@code L} is marked by the verdict for
     * {@code L + 1}, and each of {@code enabled} it does not hold by the verdict for level 1.
     *
     * @param piece the item as the blacksmith reads it, or {@code null} for an empty hand
     * @param enabled the enabled enchantments
     * @param registry the enchantments in effect, which give the definitions of those the item holds
     * @param eligibility the rules books follow
     * @param applicant the viewer, whose granted permissions are read at most once
     * @param upgrade whether books raise an enchantment the item holds, as {@code books.upgrade} says
     */
    public static HeldPlan of(BlacksmithPlan.@Nullable Piece piece, Collection<EnchantmentDefinition> enabled,
                              EnchantmentRegistry registry, Eligibility eligibility, Applicant applicant,
                              boolean upgrade) {
        Status gate = gate(piece);
        if (piece == null || gate != Status.READY) {
            return new HeldPlan(gate, null, 0, 0, List.of());
        }
        Applicant viewer = once(applicant);
        ItemState state = piece.state();
        List<HeldEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> held : state.enchants().entrySet()) {
            String id = held.getKey();
            int level = held.getValue();
            EnchantmentDefinition definition = registry.find(id).orElse(null);
            Verdict verdict = check(eligibility, piece, id, (int) Math.min(Integer.MAX_VALUE, level + 1L), viewer);
            HeldMark mark = onItem(verdict.reason(), upgrade, definition != null && level >= definition.maxLevel());
            entries.add(new HeldEntry(id, definition, mark, level,
                mark == HeldMark.STUCK_CONFLICT ? verdict.details().get("other") : null));
        }
        for (EnchantmentDefinition definition : enabled) {
            if (state.level(definition.id()) == 0) {
                Verdict verdict = check(eligibility, piece, definition.id(), 1, viewer);
                HeldMark mark = notOnItem(verdict.reason());
                entries.add(new HeldEntry(definition.id(), definition, mark, 0,
                    mark == HeldMark.CONFLICT ? verdict.details().get("other") : null));
            }
        }
        Status status = state.enchants().isEmpty()
            && entries.stream().allMatch(entry -> entry.mark() == HeldMark.NO_FIT) ? Status.NOTHING : Status.READY;
        int used = eligibility.used(state, piece.vanilla());
        return new HeldPlan(status, eligibility.slots(state, viewer), used, used - eligibility.used(state, 0),
            entries);
    }

    /**
     * The mark of an enchantment the item holds, from the reason of the verdict one level above it, in the order
     * {@link so.alaz.glintwork.item.BookApply#plan} follows: the reasons a book passes as an ordinary click first,
     * then the upgrade setting, then the highest level, then the other refusals.
     *
     * @param upgrade whether books raise an enchantment the item holds
     * @param highest whether the item holds it at its highest level or above
     */
    static HeldMark onItem(Verdict.Reason reason, boolean upgrade, boolean highest) {
        HeldMark mark = switch (reason) {
            case UNKNOWN -> HeldMark.UNKNOWN;
            case DISABLED -> HeldMark.DISABLED;
            case ITEM -> HeldMark.STUCK_ITEM;
            case NONE -> HeldMark.RAISE;
            case CONFLICT -> HeldMark.STUCK_CONFLICT;
            case PERMISSION -> HeldMark.STUCK_PERMISSION;
            case LEVEL, LIMIT -> HeldMark.HIGHEST;
        };
        if (mark == HeldMark.UNKNOWN || mark == HeldMark.DISABLED || mark == HeldMark.STUCK_ITEM) {
            return mark;
        }
        return !upgrade ? HeldMark.NO_RAISE : highest ? HeldMark.HIGHEST : mark;
    }

    /** The mark of an enabled enchantment the item does not hold, from the reason of the verdict for level 1. */
    static HeldMark notOnItem(Verdict.Reason reason) {
        return switch (reason) {
            case NONE -> HeldMark.READY;
            case LIMIT -> HeldMark.FULL;
            case PERMISSION -> HeldMark.DENIED;
            case CONFLICT -> HeldMark.CONFLICT;
            case ITEM, UNKNOWN, DISABLED, LEVEL -> HeldMark.NO_FIT;
        };
    }

    /** Whether the hand holds an item with a list: the status is {@link Status#READY}. */
    public boolean browsable() {
        return status == Status.READY;
    }

    /** The most enchantments the item holds, or 0 without {@code slots}. */
    public int limit() {
        return slots == null ? 0 : slots.limit();
    }

    /** The places of the limit the item has free, or 0 without {@code slots}. */
    public int free() {
        return slots == null ? 0 : slots.free(used);
    }

    /**
     * The entries of {@code only}, or of every part for {@code null}: by part, then by mark, both in the order of
     * their declaration, then by name without regard to case, then by id.
     *
     * @param name gives the shown name of an enchantment by its id; asked once for each entry shown
     */
    public List<HeldEntry> shown(@Nullable HeldPart only, Function<String, String> name) {
        List<HeldEntry> shown = entries.stream().filter(entry -> only == null || entry.mark().part() == only)
            .toList();
        Map<String, String> names = new HashMap<>();
        shown.forEach(entry -> names.computeIfAbsent(entry.id(), name));
        return shown.stream().sorted(Comparator.comparing((HeldEntry entry) -> entry.mark().part())
            .thenComparing(HeldEntry::mark)
            .thenComparing(entry -> names.get(entry.id()), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(HeldEntry::id)).toList();
    }

    /** The number of entries in {@code part}. */
    public int count(HeldPart part) {
        return (int) entries.stream().filter(entry -> entry.mark().part() == part).count();
    }

    /** The number of entries with {@code mark}. */
    public int count(HeldMark mark) {
        return (int) entries.stream().filter(entry -> entry.mark() == mark).count();
    }

    /** The status of the gates of {@code piece}, or {@link Status#READY} for an item that passes them all. */
    private static Status gate(BlacksmithPlan.@Nullable Piece piece) {
        if (piece == null) {
            return Status.EMPTY;
        }
        if (piece.book() != null || piece.token()) {
            return Status.TOKEN;
        }
        if (!piece.writable()) {
            return Status.NEWER;
        }
        return piece.amount() != 1 ? Status.STACK : Status.READY;
    }

    private static Verdict check(Eligibility eligibility, BlacksmithPlan.Piece piece, String id, int level,
                                 Applicant applicant) {
        return eligibility.check(new Eligibility.Request(id, level, piece.state(), piece.material(), piece.vanilla(),
            applicant));
    }

    /**
     * {@code applicant} with the same name and permissions, whose granted permissions are those of
     * {@code applicant} that set a limit number, as {@link SlotLimit#number} reads them with
     * {@link SlotLimit#BASE_PERMISSION} and {@link SlotLimit#MAXIMUM_PERMISSION}: read from {@code applicant} at
     * the first call that asks for them, in their order, and kept for every later call. The limit
     * {@link Eligibility#slots} gives for it is that of {@code applicant}.
     */
    static Applicant once(Applicant applicant) {
        Supplier<List<String>> granted = new Supplier<>() {
            private @Nullable List<String> read;

            @Override
            public List<String> get() {
                List<String> kept = read;
                if (kept == null) {
                    kept = applicant.granted().stream().filter(HeldPlan::limits).toList();
                    read = kept;
                }
                return kept;
            }
        };
        return Applicant.of(applicant.name(), applicant::has, granted);
    }

    /** Whether {@code permission} sets the base or the maximum of a limit. */
    private static boolean limits(String permission) {
        return SlotLimit.number(SlotLimit.BASE_PERMISSION, permission).isPresent()
            || SlotLimit.number(SlotLimit.MAXIMUM_PERMISSION, permission).isPresent();
    }
}
