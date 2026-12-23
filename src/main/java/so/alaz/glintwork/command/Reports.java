package so.alaz.glintwork.command;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.ServerTime;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.TraceLog;
import so.alaz.glintwork.hook.ReviewEntry;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.StoredEnchant;

/** What the inspect, explain, transactions and limit subcommands show. */
public final class Reports {

    /** The most attempts explain shows. */
    public static final int SHOWN = 10;

    private static final Set<String> PROJECTILE_TRIGGERS = Set.of("projectile_launch", "projectile_hit",
        "projectile_friend");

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
     * The standing of {@code stored} on an item in {@code slot}. An enchantment that only answers the projectile
     * triggers counts in either hand whatever its slots are, because a launcher runs it from either hand.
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
        boolean hand = slot == Slot.MAIN_HAND || slot == Slot.OFF_HAND;
        if (!(hand && launchedOnly(definition))
            && (definition.slots().isEmpty() ? slot != natural : !definition.slots().contains(slot))) {
            return Standing.WRONG_SLOT;
        }
        return denied ? Standing.DENIED : Standing.ACTIVE;
    }

    private static boolean launchedOnly(EnchantmentDefinition definition) {
        return !definition.triggers().isEmpty() && definition.passives().isEmpty()
            && definition.mechanic().isEmpty()
            && definition.triggers().stream().allMatch(binding -> PROJECTILE_TRIGGERS.contains(binding.trigger()));
    }

    /**
     * The key of the message that says why {@code definition} runs nothing, or {@code null} when it runs.
     *
     * @param definition the definition of an enchantment, or {@code null} when no file defines its id
     */
    public static @Nullable String idle(@Nullable EnchantmentDefinition definition) {
        if (definition == null) {
            return "policy.unknown";
        }
        return definition.enabled() ? null : "policy.disabled";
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
                shown.add(shown(attempt, nowMillis));
            }
        }
        return shown;
    }

    private static Shown shown(Attempt attempt, long nowMillis) {
        long seconds = Math.max(0, (nowMillis - attempt.millis()) / 1000);
        return new Shown(seconds < 60 ? seconds + "s" : seconds / 60 + "m " + seconds % 60 + "s", attempt);
    }

    /**
     * The lines explain shows for the checks of the {@code interval} trigger of {@code enchantment}: a header, then
     * for each binding, ordered by its key, its latest check and, when an earlier check fired, the last that fired.
     * Empty when {@code checks} holds no check of {@code enchantment}.
     *
     * @param checks the checks of the player, as {@link TraceLog#checks} gives them
     * @param player the name of the player
     */
    public static List<Message> checks(List<TraceLog.Check> checks, String enchantment, String player,
                                       long nowMillis) {
        List<TraceLog.Check> kept = checks.stream().filter(check -> check.latest().enchantment().equals(enchantment))
            .sorted(Comparator.comparing(TraceLog.Check::key)).toList();
        if (kept.isEmpty()) {
            return List.of();
        }
        List<Message> lines = new ArrayList<>();
        lines.add(new Message("command.explain.checks", Map.of("enchantment", enchantment, "player", player)));
        for (TraceLog.Check check : kept) {
            lines.add(check(shown(check.latest(), nowMillis)));
            Attempt fired = check.lastFired();
            if (fired != null && fired != check.latest()) {
                lines.add(check(shown(fired, nowMillis)));
            }
        }
        return lines;
    }

    private static Message check(Shown shown) {
        return new Message("command.explain.check", Map.of("ago", shown.ago(),
            "level", Integer.toString(shown.attempt().level()),
            "outcome", shown.attempt().outcome().name().toLowerCase(Locale.ROOT), "detail", shown.detail()));
    }

    /**
     * The values of the line for each of {@code open}, in its order, by placeholder: {@code reference},
     * {@code time} (in {@code zone}, with its offset), {@code outcome}, {@code player}, {@code kind},
     * {@code currency}, {@code amount}, {@code items} and {@code error}.
     */
    public static List<Map<String, String>> transactions(List<ReviewEntry> open, ZoneId zone) {
        List<Map<String, String>> lines = new ArrayList<>();
        for (ReviewEntry entry : open) {
            Map<String, String> line = new LinkedHashMap<>();
            line.put("reference", entry.reference());
            line.put("time", ServerTime.text(entry.time(), zone));
            line.put("outcome", entry.outcome().name().toLowerCase(Locale.ROOT).replace('_', ' '));
            line.put("player", entry.playerName());
            line.put("kind", entry.kind());
            line.put("currency", entry.currency());
            line.put("amount", entry.amount());
            line.put("items", entry.items());
            line.put("error", entry.error());
            lines.add(line);
        }
        return lines;
    }

    /**
     * One message line.
     *
     * @param key the key of the message in the language file
     * @param tags the plain values the message names, by placeholder
     */
    public record Message(String key, Map<String, String> tags) {

        /** Copies the map. */
        public Message {
            tags = Map.copyOf(tags);
        }
    }

    /**
     * What {@code /glintwork limit} shows for the item {@code item} that {@code player} holds: a header, the base
     * with the config key or the permission it came from, the slot value of the item with its sign, the maximum
     * with where it came from or the note that the base lifted it, and the limit with the places used and free.
     *
     * @param used the places of the limit the item uses
     */
    public static List<Message> limit(String player, String item, SlotLimit slots, int used) {
        List<Message> lines = new ArrayList<>();
        lines.add(new Message("command.limit.header", Map.of("player", player, "item", item)));
        lines.add(slots.baseFromPermission()
            ? new Message("command.limit.base.permission", Map.of("base", Integer.toString(slots.base()),
                "permission", slots.baseSource()))
            : new Message("command.limit.base.config", Map.of("base", Integer.toString(slots.base()),
                "key", slots.baseSource())));
        lines.add(new Message("command.limit.item",
            Map.of("slots", (slots.value() > 0 ? "+" : "") + slots.value())));
        lines.add(slots.maximumFromBase()
            ? new Message("command.limit.max.base", Map.of("max", Integer.toString(slots.maximum())))
            : slots.maximumFromPermission()
            ? new Message("command.limit.max.permission", Map.of("max", Integer.toString(slots.maximum()),
                "permission", slots.maximumSource()))
            : new Message("command.limit.max.config", Map.of("max", Integer.toString(slots.maximum()),
                "key", slots.maximumSource())));
        lines.add(new Message("command.limit.result", Map.of("limit", Integer.toString(slots.limit()),
            "used", Integer.toString(used), "free", Integer.toString(slots.free(used)))));
        return lines;
    }
}
