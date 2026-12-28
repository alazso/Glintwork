package so.alaz.glintwork.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.EquipmentSlot;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.ActiveEnchantments;
import so.alaz.glintwork.api.ChangeResult;
import so.alaz.glintwork.api.ChangeStatus;
import so.alaz.glintwork.api.EnchantmentInfo;
import so.alaz.glintwork.api.InactiveReason;
import so.alaz.glintwork.api.ItemSource;
import so.alaz.glintwork.api.Refusal;
import so.alaz.glintwork.api.SlotEnchantment;
import so.alaz.glintwork.api.StoredEnchantment;
import so.alaz.glintwork.api.StoredEnchantments;
import so.alaz.glintwork.api.Verdict;

/** The values the API returns, each immutable. */
final class Snapshots {

    private Snapshots() {
    }

    /**
     * The enchantments of one item.
     *
     * @param all the entries, in the order of the item
     * @param source where they were read from
     */
    record Stored(List<StoredEnchantment> all, ItemSource source) implements StoredEnchantments {

        /** Copies the entries. */
        Stored {
            all = List.copyOf(all);
        }

        @Override
        public int level(String id) {
            Objects.requireNonNull(id, "id");
            for (StoredEnchantment entry : all) {
                if (entry.id().equals(id)) {
                    return entry.level();
                }
            }
            return 0;
        }
    }

    /** One stored enchantment, with its info or {@code null} for an id no file defines. */
    record Entry(String id, int level, @Nullable EnchantmentInfo info) implements StoredEnchantment {
    }

    /**
     * The enchantments of the six slots of one entity.
     *
     * @param all the entries, slot by slot
     */
    record Active(List<SlotEnchantment> all) implements ActiveEnchantments {

        /** Copies the entries. */
        Active {
            all = List.copyOf(all);
        }

        @Override
        public List<SlotEnchantment> active() {
            return all.stream().filter(SlotEnchantment::isActive).toList();
        }

        @Override
        public List<SlotEnchantment> slot(EquipmentSlot slot) {
            Objects.requireNonNull(slot, "slot");
            return all.stream().filter(entry -> entry.slot() == slot).toList();
        }

        @Override
        public int level(String id) {
            Objects.requireNonNull(id, "id");
            int level = 0;
            for (SlotEnchantment entry : all) {
                if (entry.isActive() && entry.id().equals(id)) {
                    level = Math.max(level, entry.level());
                }
            }
            return level;
        }
    }

    /** One enchantment of an item in one slot, with why it does not act or {@code null} when it acts. */
    record InSlot(EquipmentSlot slot, String id, int level, @Nullable EnchantmentInfo info,
                  @Nullable InactiveReason inactiveReason) implements SlotEnchantment {
    }

    /**
     * What the rules said about one change.
     *
     * @param refusal the rule that refuses, or {@code null} when none does
     * @param details the values the rule names
     */
    record Policy(boolean allowed, @Nullable Refusal refusal, boolean bypassed, Map<String, String> details)
        implements Verdict {

        /** Copies the details. */
        Policy {
            details = Map.copyOf(details);
        }

        /** The verdict of {@code verdict}, whose reasons other than NONE share their names with {@link Refusal}. */
        static Policy of(so.alaz.glintwork.item.Verdict verdict) {
            Refusal refusal = verdict.reason() == so.alaz.glintwork.item.Verdict.Reason.NONE
                ? null : Refusal.valueOf(verdict.reason().name());
            return new Policy(verdict.allowed(), refusal, verdict.bypassed(), verdict.details());
        }
    }

    /**
     * How a change ended.
     *
     * @param verdict what the rules said, or {@code null} when they were not asked
     */
    record Result(ChangeStatus status, @Nullable Verdict verdict) implements ChangeResult {
    }

    /**
     * One enchantment as its file defines it. Equality reads the copied values and not the two text functions.
     *
     * @param names renders the name of an id
     * @param descriptions renders what an id does
     */
    record Info(String id, boolean enabled, int maxLevel, Set<String> groups, Set<EquipmentSlot> slots,
                Set<String> categories, Set<String> conflicts, Function<String, Component> names,
                Function<String, Component> descriptions) implements EnchantmentInfo {

        /** Copies the sets. */
        Info {
            groups = Set.copyOf(groups);
            slots = Set.copyOf(slots);
            categories = Set.copyOf(categories);
            conflicts = Set.copyOf(conflicts);
        }

        @Override
        public Component name() {
            return names.apply(id);
        }

        @Override
        public Component description() {
            return descriptions.apply(id);
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return other instanceof Info info && id.equals(info.id) && enabled == info.enabled
                && maxLevel == info.maxLevel && groups.equals(info.groups) && slots.equals(info.slots)
                && categories.equals(info.categories) && conflicts.equals(info.conflicts);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, enabled, maxLevel, groups, slots, categories, conflicts);
        }

        @Override
        public String toString() {
            return "Info[id=" + id + ", enabled=" + enabled + ", maxLevel=" + maxLevel + ", groups=" + groups
                + ", slots=" + slots + ", categories=" + categories + ", conflicts=" + conflicts + "]";
        }
    }
}
