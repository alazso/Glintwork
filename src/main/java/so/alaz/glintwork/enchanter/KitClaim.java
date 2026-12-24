package so.alaz.glintwork.enchanter;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;

/**
 * Claims and gives kits: draws the levels, has the items made and runs one exchange that gives all of them or
 * none. A claim asks the {@link KitGate}, begins the wait of the kit with the items and tells the receiver how it
 * ended; a give asks neither the permission nor the wait, begins none, tells its caller how it ended and the
 * receiver only that the kit was given. A kit gives every receiver the same items but for the levels drawn. A
 * player has one exchange in flight at a time, shared with every other exchange that takes the same guard.
 *
 * @param <I> the type of an item stack
 */
public final class KitClaim<I> {

    /** The name of the exchange of a claim in the log. */
    public static final String KIND = "kit";
    /** The name of the exchange of a give in the log. */
    public static final String GIVE_KIND = "kit-give";
    /** The name of the source a failure to make an item is reported with. */
    public static final String BUILD = "kit:build";
    /** The name of the source a failure of what runs after a claim is reported with. */
    public static final String AFTER = "kit:after";
    /** The name of the source a failure of what takes the end of a claim or a give is reported with. */
    public static final String ENDED = "kit:ended";

    private static final String SOURCE = "kit:";

    private final Supplier<Map<String, Kit>> kits;
    private final KitCooldowns cooldowns;
    private final Clock clock;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Stacks<I> stacks;
    private final RandomGenerator random;
    private final BooleanSupplier standby;
    private final BooleanSupplier enabled;
    private final Consumer<Claimed> after;
    private final BiConsumer<String, Throwable> errors;
    private final Function<Exchange, CompletableFuture<ExchangeResult>> exchanges;
    private final PurchaseGuard guard;
    private final BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell;
    private final KitGate gate;
    private final ShopCheckout checkout;

    /**
     * Who gets a kit.
     *
     * @param id the id of the player
     * @param name the name of the player, for the log
     * @param slots the inventory of the player
     * @param permission whether the player holds a permission
     * @param dead whether the player is dead, asked on the thread of the player at each check of the exchange
     * @param <I> the type of an item stack
     */
    public record Receiver<I>(UUID id, String name, Slots<I> slots, Predicate<String> permission,
                              BooleanSupplier dead) {
    }

    /**
     * An enchantment at the level drawn for one claim.
     *
     * @param key the id of a Glintwork enchantment, or the key of a vanilla one with its namespace
     * @param vanilla whether {@code key} names a vanilla enchantment
     * @param level the level, 1 or more
     */
    public record Level(String key, boolean vanilla, int level) {
    }

    /**
     * A claim or a give that went through.
     *
     * @param player the id of the receiver
     * @param name the name of the receiver
     * @param kit the kit as it was given
     */
    public record Claimed(UUID player, String name, Kit kit) {
    }

    /**
     * Makes the stacks of one item entry of a kit.
     *
     * @param <I> the type of an item stack
     */
    @FunctionalInterface
    public interface Stacks<I> {

        /**
         * The stacks of {@code item} with {@code levels} on each: together {@link KitItem#amount()} items, none
         * above the stack size of the item. Called on the thread of the receiver. The stacks do not depend on
         * who receives them: no permission and no limit of the receiver is asked.
         *
         * @param levels the enchantments to put on, in file order; one that cannot be put on makes the entry
         *     impossible to make
         * @return the stacks, or empty when the entry cannot be made exactly as written
         */
        Optional<List<I>> build(KitItem item, List<Level> levels);
    }

    /**
     * @param kits the kits in effect, by id
     * @param cooldowns the waits
     * @param clock the clock a wait is measured against
     * @param enchantments the enchantments in effect
     * @param stacks makes the stacks of an item entry
     * @param random draws the levels
     * @param standby whether Glintwork stands by, which refuses every claim and give
     * @param enabled whether kits are switched on, which a claim asks and a give does not
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param after runs once for each claim and each give that went through, on the thread the exchange ended on,
     *     before the notice is delivered; a failure of it is reported and changes nothing else
     * @param errors takes each failure with the name of its source
     */
    public KitClaim(Supplier<Map<String, Kit>> kits, KitCooldowns cooldowns, Clock clock,
                    Supplier<EnchantmentRegistry> enchantments, Stacks<I> stacks, RandomGenerator random,
                    BooleanSupplier standby, BooleanSupplier enabled,
                    Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                    BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell, Consumer<Claimed> after,
                    BiConsumer<String, Throwable> errors) {
        this.kits = Objects.requireNonNull(kits, "kits");
        this.cooldowns = Objects.requireNonNull(cooldowns, "cooldowns");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.stacks = Objects.requireNonNull(stacks, "stacks");
        this.random = Objects.requireNonNull(random, "random");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.enabled = Objects.requireNonNull(enabled, "enabled");
        this.after = Objects.requireNonNull(after, "after");
        this.errors = Objects.requireNonNull(errors, "errors");
        this.exchanges = Objects.requireNonNull(exchanges, "exchanges");
        this.guard = Objects.requireNonNull(guard, "guard");
        this.tell = Objects.requireNonNull(tell, "tell");
        this.gate = new KitGate(kits, cooldowns, clock);
        this.checkout = new ShopCheckout(SOURCE, exchanges, guard, tell, errors);
    }

    /** The gate every claim asks. */
    public KitGate gate() {
        return gate;
    }

    /**
     * Claims the kit {@code kitId} for {@code receiver}, with every check: the kit permission, the wait and the
     * bypass of the receiver decide, and a kit with a cooldown begins its wait with the items. The wait ends one
     * cooldown after the claim and replaces a wait that was running, which only a receiver with the bypass can
     * have, also where that one ended later. Call it on the thread of the receiver. All items are given or none
     * is, and without the items no wait begins. The hold of the player ends when the notice is delivered, or when
     * it cannot be handed over. Never throws.
     *
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean claim(Receiver<I> receiver, String kitId) {
        return claim(receiver, kitId, null, checkout);
    }

    /**
     * Claims the kit {@code kitId} for {@code receiver} as {@link #claim(Receiver, String)} does, and tells the
     * caller how the claim ended. The receiver is told as well, after the caller. Never throws.
     *
     * @param ended takes the notice the receiver is told, once, on the thread the claim ended on; a failure of it
     *     is reported and changes nothing else
     * @return {@code false} when the player has an exchange in flight, so that nothing was done and
     *     {@code ended} is not called
     */
    public boolean claim(Receiver<I> receiver, String kitId, Consumer<ShopNotice> ended) {
        Objects.requireNonNull(ended, "ended");
        return claim(receiver, kitId, null, reporting(ended));
    }

    /**
     * Claims {@code shown}, the kit as a menu drew it, for {@code receiver} as {@link #claim(Receiver, String)}
     * claims a kit by its id, and tells the caller how the claim ended. A kit of that id that is gone, switched off
     * or no longer equal to {@code shown} refuses the claim before any item is made. The items, the wait and the
     * rule of the exchange are those of {@code shown}, so a kit replaced later is refused by that rule. Never throws.
     *
     * @param ended takes the notice the receiver is told, once, on the thread the claim ended on; a failure of it
     *     is reported and changes nothing else
     * @return {@code false} when the player has an exchange in flight, so that nothing was done and
     *     {@code ended} is not called
     */
    public boolean claim(Receiver<I> receiver, Kit shown, Consumer<ShopNotice> ended) {
        Objects.requireNonNull(shown, "shown");
        Objects.requireNonNull(ended, "ended");
        return claim(receiver, shown.id(), shown, reporting(ended));
    }

    private ShopCheckout reporting(Consumer<ShopNotice> ended) {
        return new ShopCheckout(SOURCE, exchanges, guard, (player, notice) -> {
            report(ended, notice);
            return tell.apply(player, notice);
        }, errors);
    }

    private boolean claim(Receiver<I> receiver, String kitId, @Nullable Kit shown, ShopCheckout desk) {
        KitGate.Claimer claimer = new KitGate.Claimer(receiver.id(), receiver.permission());
        return desk.run(receiver.id(), receiver.name(), () -> {
            if (standby.getAsBoolean()) {
                return new ShopCheckout.Refuse(KitNotices.standby());
            }
            if (!enabled.getAsBoolean()) {
                return new ShopCheckout.Refuse(KitNotices.disabled());
            }
            Optional<Refusal> refused = shown == null ? gate.refusal(claimer, kitId) : gate.refusal(claimer, shown);
            Kit kit = shown == null ? kits.get().get(kitId) : shown;
            if (refused.isPresent() || kit == null) {
                return new ShopCheckout.Refuse(KitNotices.refused(
                    refused.orElseGet(() -> Refusal.policy(KitGate.GONE, Map.of())), kitId));
            }
            KitGoods.Wait wait = kit.cooldown().isZero() ? null : new KitGoods.Wait(cooldowns, receiver.id(),
                Math.addExact(clock.millis(), kit.cooldown().toMillis()));
            Supplier<Optional<Refusal>> rule = () -> gate.refusal(claimer, kit);
            return grant(receiver, kit, KIND, rule, wait, true);
        });
    }

    /**
     * Gives the kit {@code kitId} to {@code receiver} without the kit permission, without asking the wait and
     * without beginning one, also while kits are switched off. Call it on the thread of the receiver. All items
     * are given or none is. The receiver is told of a give that went through and of nothing else. The hold of the
     * player ends when that notice is delivered or cannot be handed over, and for a give that did not go through
     * once {@code ended} has run. Never throws.
     *
     * @param ended takes how the give ended, once, on the thread it ended on: the notice a claim would deliver,
     *     with {@link ShopNotice#bought()} for a give that went through; a failure of it is reported and changes
     *     nothing else
     * @return {@code false} when the player has an exchange in flight, so that nothing was done and
     *     {@code ended} is not called
     */
    public boolean give(Receiver<I> receiver, String kitId, Consumer<ShopNotice> ended) {
        Objects.requireNonNull(ended, "ended");
        ShopCheckout gift = new ShopCheckout(SOURCE, exchanges, guard, (player, notice) -> {
            report(ended, notice);
            return notice.bought() ? tell.apply(player, notice) : CompletableFuture.completedFuture(null);
        }, errors);
        return gift.run(receiver.id(), receiver.name(), () -> {
            if (standby.getAsBoolean()) {
                return new ShopCheckout.Refuse(KitNotices.standby());
            }
            Kit kit = kits.get().get(kitId);
            if (kit == null || !kit.enabled()) {
                return new ShopCheckout.Refuse(KitNotices.refused(Refusal.policy(KitGate.GONE, Map.of()), kitId));
            }
            Supplier<Optional<Refusal>> rule = () -> gate.replaced(kit);
            return grant(receiver, kit, GIVE_KIND, rule, null, false);
        });
    }

    private void report(Consumer<ShopNotice> ended, ShopNotice notice) {
        try {
            ended.accept(notice);
        } catch (Throwable failure) {
            errors.accept(ENDED, failure);
        }
    }

    private ShopCheckout.Step grant(Receiver<I> receiver, Kit kit, String kind, Supplier<Optional<Refusal>> rule,
                                    KitGoods.@Nullable Wait wait, boolean claimed) {
        Optional<Made> items = items(receiver.slots(), kit);
        if (items.isEmpty()) {
            return new ShopCheckout.Refuse(KitNotices.broken(kit.id()));
        }
        int stacks = items.get().stacks();
        Goods goods = new KitGoods(kit.id(), items.get().goods(), rule, receiver.dead(), wait, errors);
        return new ShopCheckout.Grant(kind, rule, goods, result -> {
            if (result.success()) {
                try {
                    after.accept(new Claimed(receiver.id(), receiver.name(), kit));
                } catch (Throwable failure) {
                    errors.accept(AFTER, failure);
                }
            }
            return KitNotices.of(result, kit.id(), claimed, stacks);
        });
    }

    /**
     * The items of {@code kit} as goods over {@code slots}, or empty when one of them cannot be made. With
     * {@link Kit#autoEquip()}, a single helmet, chestplate, leggings or boots is put on where its armor slot is
     * empty.
     */
    private Optional<Made> items(Slots<I> slots, Kit kit) {
        SlotGoods.Builder<I> builder = SlotGoods.of(slots);
        int count = 0;
        for (KitItem item : kit.items()) {
            Optional<List<I>> made;
            try {
                made = stacks.build(item, levels(item));
            } catch (RuntimeException failure) {
                errors.accept(BUILD, failure);
                return Optional.empty();
            }
            if (made.isEmpty() || made.get().isEmpty()) {
                return Optional.empty();
            }
            Optional<KitItem.Armor> armor = kit.autoEquip() && made.get().size() == 1 ? item.armor()
                : Optional.empty();
            for (I stack : made.get()) {
                if (armor.isPresent()) {
                    builder.equip(armor.get().slot(), stack);
                } else {
                    builder.give(stack);
                }
                count++;
            }
        }
        return Optional.of(new Made(count > 0 ? builder.build() : new Nothing<>(slots), count));
    }

    /**
     * The items of a kit, made.
     *
     * @param goods the items as goods
     * @param stacks the number of stacks
     */
    private record Made(Goods goods, int stacks) {
    }

    /**
     * Draws the level of each enchantment of {@code item} once, in file order. A level of 0 leaves the enchantment
     * out, and so does a Glintwork enchantment that is switched off.
     */
    private List<Level> levels(KitItem item) {
        EnchantmentRegistry registry = enchantments.get();
        List<Level> levels = new ArrayList<>();
        for (KitEnchant enchant : item.enchantments()) {
            int level = enchant.min() + random.nextInt(enchant.max() - enchant.min() + 1);
            boolean off = !enchant.vanilla()
                && registry.find(enchant.key()).filter(definition -> !definition.enabled()).isPresent();
            if (level > 0 && !off) {
                levels.add(new Level(enchant.key(), enchant.vanilla(), level));
            }
        }
        return levels;
    }

    /** The goods of a kit without items: nothing changes hands, and the player has to be on the server. */
    private record Nothing<I>(Slots<I> slots) implements Goods {

        @Override
        public Optional<Refusal> check() {
            return slots.connected() ? Optional.empty() : Optional.of(Refusal.of(Refusal.Reason.OFFLINE));
        }

        @Override
        public void commit() {
        }

        @Override
        public boolean rollback() {
            return true;
        }

        @Override
        public boolean undo() {
            return true;
        }

        @Override
        public String describe() {
            return "no items";
        }
    }
}
