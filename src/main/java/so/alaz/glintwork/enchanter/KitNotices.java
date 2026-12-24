package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;

/**
 * Turns the end of a claim or a give of a kit into what the receiver is told. Every notice of a kit names it: the
 * placeholder {@code kit} is the name of the language file, and the id in title case where the file has none.
 */
public final class KitNotices {

    /** The key of the message for a claim that went through. */
    public static final String CLAIMED = "kits.claimed";
    /** The key of the message for a give that went through. */
    public static final String RECEIVED = "kits.received";
    /** The key of the message for a claim while kits are switched off. */
    public static final String DISABLED = "kits.disabled";
    /** The key of the message for a claim whose items did not all change hands and are as before. */
    public static final String REVERTED = "kits.reverted";
    /** The key of the message for an inventory without room for the kit. */
    public static final String CAPACITY = "kits.refused.capacity";
    /** The key of the message for a kit one of whose items could not be made. */
    public static final String BROKEN = "kits.refused.broken";
    /** The key of the message for a receiver who is dead. */
    public static final String DEAD = "kits.refused.dead";

    private KitNotices() {
    }

    /**
     * The notice for {@code result}, the end of the exchange of the kit {@code kit}. The notice of an inventory
     * without room carries the placeholder {@code slots}.
     *
     * @param claimed whether the exchange was a claim rather than a give
     * @param slots the number of stacks the exchange gives, each of which fits one free slot
     */
    public static ShopNotice of(ExchangeResult result, String kit, boolean claimed, int slots) {
        Map<String, String> tags = new LinkedHashMap<>(result.tags());
        if (result.success()) {
            return notice(true, claimed ? CLAIMED : RECEIVED, tags, kit);
        }
        if (result.outcome() == ExchangeOutcome.REVERTED) {
            return notice(false, REVERTED, tags, kit);
        }
        Refusal refusal = result.refusal();
        boolean full = result.outcome() == ExchangeOutcome.REFUSED && refusal != null
            && refusal.reason() == Refusal.Reason.CAPACITY;
        if (full) {
            tags.put("slots", Integer.toString(slots));
            return notice(false, CAPACITY, tags, kit);
        }
        return notice(false, result.messageKey(), tags, kit);
    }

    /** The notice for a claim or a give of the kit {@code kit} that {@code refusal} ends before any exchange. */
    public static ShopNotice refused(Refusal refusal, String kit) {
        return notice(false, refusal.messageKey(), new LinkedHashMap<>(refusal.tags()), kit);
    }

    /** The notice for a kit one of whose items could not be made. Nothing was given. */
    public static ShopNotice broken(String kit) {
        return notice(false, BROKEN, new LinkedHashMap<>(), kit);
    }

    /** The notice for a claim while kits are switched off. */
    public static ShopNotice disabled() {
        return new ShopNotice(false, DISABLED, Map.of(), Map.of());
    }

    /** The notice for a claim or a give while Glintwork stands by. */
    public static ShopNotice standby() {
        return new ShopNotice(false, Refusal.Reason.STANDBY.key(), Map.of(), Map.of());
    }

    /** The refusal of a receiver who is dead. */
    public static Refusal dead() {
        return Refusal.policy(DEAD, Map.of());
    }

    private static ShopNotice notice(boolean done, String key, Map<String, String> tags, String kit) {
        tags.put("kit", KitNames.titled(kit));
        if (!done) {
            tags.putIfAbsent("reason", "");
        }
        return new ShopNotice(done, key, tags, Map.of("kit", KitNames.key(kit)));
    }
}
