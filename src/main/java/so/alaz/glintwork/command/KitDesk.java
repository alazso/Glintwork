package so.alaz.glintwork.command;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitCooldowns;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.KitNames;
import so.alaz.glintwork.enchanter.KitNotices;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.TimeLeft;
import so.alaz.glintwork.hook.Refusal;

/**
 * Runs the {@code kits} subcommands over the kits in effect and words their ends for the sender. Every answer names
 * the player with the placeholder {@code player} and the kit with {@code kit}, which is the name of the language
 * file, and the id in title case where the file has none.
 *
 * @param <P> the type of a player on the server
 * @param <I> the type of an item stack
 */
public final class KitDesk<P, I> implements KitOrders<P> {

    /** The key of the answer for a kit id no kit in effect has. Its {@code kit} is the id as it was typed. */
    public static final String UNKNOWN = "command.kits.unknown";
    /** The key of the answer for a kit id whose file has a mistake. Its {@code kit} is the id. */
    public static final String WITHDRAWN = "command.kits.withdrawn";
    /** The key of the answer for a player the server has not seen. */
    public static final String UNKNOWN_PLAYER = "command.kits.unknown-player";
    /** The key of the answer for a give that went through. */
    public static final String GIVEN = "command.kits.given";
    /** The key of the answer for a kit that is switched off or no longer in effect. */
    public static final String GONE = "command.kits.gone";
    /** The key of the answer for a kit whose file changed while it was given. */
    public static final String CHANGED = "command.kits.changed";
    /** The key of the answer for a kit one of whose items could not be made. */
    public static final String BROKEN = "command.kits.broken";
    /** The key of the answer for a receiver with another exchange in flight. */
    public static final String BUSY = "command.kits.busy";
    /** The key of the answer for a receiver without room. It names {@code slots}. */
    public static final String CAPACITY = "command.kits.capacity";
    /** The key of the answer for a receiver who left, or whose thread took no work. */
    public static final String OFFLINE = "command.kits.offline";
    /** The key of the answer for a receiver who is dead. */
    public static final String DEAD = "command.kits.dead";
    /** The key of the answer for items that did not all change hands and are as before. */
    public static final String REVERTED = "command.kits.reverted";
    /** The key of the answer for items that could not all be put back. It names {@code reference}. */
    public static final String NEEDS_REVIEW = "command.kits.needs-review";
    /** The key of the answer for any other end without the kit. */
    public static final String FAILED = "command.kits.failed";
    /** The key of the answer for a wait that was ended. */
    public static final String RESET = "command.kits.reset";
    /** The key of the answer for a reset of a player who waits for nothing. */
    public static final String NO_COOLDOWN = "command.kits.no-cooldown";
    /** The key of the answer while the waits cannot be kept. */
    public static final String UNAVAILABLE = "command.kits.unavailable";
    /** The key of the answer for a claim that went through. */
    public static final String CLAIM_DONE = "command.kits.claim.done";
    /** The key of the answer for a claim while kits are switched off. */
    public static final String CLAIM_DISABLED = "command.kits.claim.disabled";
    /** The key of the answer for a claim for a player without the permission of the kit. */
    public static final String CLAIM_PERMISSION = "command.kits.claim.permission";
    /** The start of the key of the answer for a claim for a player who waits, followed by the unit of the time. */
    public static final String CLAIM_COOLDOWN = "command.kits.claim.cooldown.";
    /** The key of the answer while Glintwork stands by. */
    public static final String STANDBY = "command.status.standby";

    /** Every key under {@code command.kits} an answer can have. */
    public static final List<String> KEYS = Stream.concat(
        Stream.of(UNKNOWN, WITHDRAWN, UNKNOWN_PLAYER, GIVEN, GONE, CHANGED, BROKEN, BUSY, CAPACITY, OFFLINE, DEAD,
            REVERTED, NEEDS_REVIEW, FAILED, RESET, NO_COOLDOWN, UNAVAILABLE, CLAIM_DONE, CLAIM_DISABLED,
            CLAIM_PERMISSION),
        Stream.of(TimeLeft.Unit.values()).map(unit -> CLAIM_COOLDOWN + unit.key())).toList();

    private static final String NEEDS_REVIEW_END = "exchange.needs-review";
    private static final int ID_LENGTH = 36;

    private final Supplier<Map<String, Kit>> kits;
    private final KitClaim<I> claim;
    private final KitCooldowns cooldowns;
    private final Function<P, KitClaim.Receiver<I>> receivers;
    private final Function<String, Optional<Person>> people;

    /**
     * A player the server knows.
     *
     * @param id the id of the player
     * @param name the name of the player
     */
    public record Person(UUID id, String name) {
    }

    /**
     * @param kits the kits in effect, by id
     * @param claim claims and gives kits
     * @param cooldowns the waits
     * @param receivers a player as a claim reads one; called on the thread of the player
     * @param people the player with a name, online or not, or empty for a name the server has not seen; may be
     *     called from any thread
     */
    public KitDesk(Supplier<Map<String, Kit>> kits, KitClaim<I> claim, KitCooldowns cooldowns,
                   Function<P, KitClaim.Receiver<I>> receivers, Function<String, Optional<Person>> people) {
        this.kits = Objects.requireNonNull(kits, "kits");
        this.claim = Objects.requireNonNull(claim, "claim");
        this.cooldowns = Objects.requireNonNull(cooldowns, "cooldowns");
        this.receivers = Objects.requireNonNull(receivers, "receivers");
        this.people = Objects.requireNonNull(people, "people");
    }

    @Override
    public Collection<String> ids() {
        return new TreeSet<>(kits.get().keySet());
    }

    @Override
    public boolean known(String kit) {
        return kits.get().containsKey(kit);
    }

    /** The answer for the kit id {@code kit}, which no kit in effect has. */
    public static ShopNotice unknown(String kit) {
        return new ShopNotice(false, UNKNOWN, Map.of("kit", kit), Map.of());
    }

    /** The answer for the kit id {@code kit}, whose file has a mistake and gives no kit. */
    public static ShopNotice withdrawn(String kit) {
        return new ShopNotice(false, WITHDRAWN, Map.of("kit", kit), Map.of());
    }

    /** The answer for a receiver named {@code player} who left before the kit {@code kit} could be given. */
    public static ShopNotice offline(String kit, String player) {
        return about(false, OFFLINE, kit, player);
    }

    /**
     * The receiver reads of a give that went through and of nothing else, so the sender who is the receiver is
     * answered for every other end.
     */
    @Override
    public void give(P receiver, String kit, boolean own, Consumer<ShopNotice> answer) {
        KitClaim.Receiver<I> to = receivers.apply(receiver);
        boolean began = claim.give(to, kit, ended -> {
            if (!own || !ended.bought()) {
                answer.accept(answer(ended, kit, to.name(), false));
            }
        });
        if (!began) {
            answer.accept(about(false, BUSY, kit, to.name()));
        }
    }

    /** The receiver reads how a claim ended, so the sender who is the receiver is answered only when none began. */
    @Override
    public void claim(P receiver, String kit, boolean own, Consumer<ShopNotice> answer) {
        KitClaim.Receiver<I> to = receivers.apply(receiver);
        boolean began = claim.claim(to, kit, ended -> {
            if (!own) {
                answer.accept(answer(ended, kit, to.name(), true));
            }
        });
        if (!began) {
            answer.accept(about(false, BUSY, kit, to.name()));
        }
    }

    /**
     * A text of 36 characters that reads as an id names the player with that id, seen by the server or not, and
     * the answer names the player by that text. Nothing is ended while the waits cannot be kept.
     */
    @Override
    public ShopNotice reset(String kit, String player) {
        if (!cooldowns.ready()) {
            return about(false, UNAVAILABLE, kit, player);
        }
        Optional<Person> found = id(player).map(id -> new Person(id, player)).or(() -> people.apply(player));
        if (found.isEmpty()) {
            return about(false, UNKNOWN_PLAYER, kit, player);
        }
        boolean ended = cooldowns.reset(found.get().id(), kit);
        return about(ended, ended ? RESET : NO_COOLDOWN, kit, found.get().name());
    }

    private static Optional<UUID> id(String text) {
        if (text.length() != ID_LENGTH) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(text));
        } catch (IllegalArgumentException notAnId) {
            return Optional.empty();
        }
    }

    /**
     * The line for the sender about {@code ended}, the notice a claim or a give of the kit {@code kit} for
     * {@code player} ended with. A notice that does not name its kit is answered with the name of {@code kit}.
     *
     * @param claimed whether it was a claim rather than a give
     */
    public static ShopNotice answer(ShopNotice ended, String kit, String player, boolean claimed) {
        Map<String, String> tags = new LinkedHashMap<>(ended.tags());
        tags.put("player", player);
        Map<String, String> named = new LinkedHashMap<>(ended.named());
        if (tags.putIfAbsent("kit", KitNames.titled(kit)) == null) {
            named.putIfAbsent("kit", KitNames.key(kit));
        }
        return new ShopNotice(ended.bought(), key(ended, claimed), tags, named);
    }

    private static String key(ShopNotice ended, boolean claimed) {
        if (ended.bought()) {
            return claimed ? CLAIM_DONE : GIVEN;
        }
        String key = ended.key();
        if (key.startsWith(KitGate.COOLDOWN)) {
            return CLAIM_COOLDOWN + key.substring(KitGate.COOLDOWN.length());
        }
        if (key.equals(Refusal.Reason.OFFLINE.key()) || key.equals(Refusal.Reason.UNAVAILABLE.key())) {
            return OFFLINE;
        }
        if (key.equals(Refusal.Reason.STANDBY.key())) {
            return STANDBY;
        }
        return switch (key) {
            case KitNotices.DISABLED -> CLAIM_DISABLED;
            case KitGate.NO_PERMISSION -> CLAIM_PERMISSION;
            case KitGate.UNAVAILABLE -> UNAVAILABLE;
            case KitGate.GONE -> GONE;
            case KitGate.CHANGED -> CHANGED;
            case KitNotices.CAPACITY -> CAPACITY;
            case KitNotices.BROKEN -> BROKEN;
            case KitNotices.DEAD -> DEAD;
            case KitNotices.REVERTED -> REVERTED;
            case NEEDS_REVIEW_END -> NEEDS_REVIEW;
            default -> FAILED;
        };
    }

    private static ShopNotice about(boolean done, String key, String kit, String player) {
        return new ShopNotice(done, key, Map.of("kit", KitNames.titled(kit), "player", player),
            Map.of("kit", KitNames.key(kit)));
    }
}
