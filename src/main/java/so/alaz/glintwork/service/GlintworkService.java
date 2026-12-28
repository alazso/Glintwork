package so.alaz.glintwork.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.ActiveEnchantments;
import so.alaz.glintwork.api.ChangeResult;
import so.alaz.glintwork.api.ChangeStatus;
import so.alaz.glintwork.api.EnchantmentInfo;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.api.InactiveReason;
import so.alaz.glintwork.api.ItemSource;
import so.alaz.glintwork.api.SlotEnchantment;
import so.alaz.glintwork.api.StoredEnchantment;
import so.alaz.glintwork.api.StoredEnchantments;
import so.alaz.glintwork.api.Verdict;
import so.alaz.glintwork.api.relation.RelationRegistration;
import so.alaz.glintwork.api.relation.RelationSource;
import so.alaz.glintwork.command.Reports;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.EnchantGate;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemEnchanter;
import so.alaz.glintwork.item.ItemView;
import so.alaz.glintwork.item.StoredEnchant;

/** The Glintwork API as the plugin registers it with the services manager. Thread rules as {@link Glintwork} says. */
public final class GlintworkService implements Glintwork {

    private final String version;
    private final ItemAccess items;
    private final ItemEnchanter enchanter;
    private final Supplier<EnchantmentRegistry> registry;
    private final Function<String, Component> names;
    private final Function<String, Component> descriptions;
    private final BooleanSupplier standby;
    private final BiPredicate<LivingEntity, String> denied;
    private final BooleanSupplier mobs;
    private final Function<ItemStack, @Nullable Slot> natural;
    private final Threads threads;
    private final RelationProvider relations;
    private final Consumer<String> log;
    private final BiConsumer<String, Throwable> warn;
    /** Guards {@link #registrations} and the closing of the service. */
    private final Object lock = new Object();
    private final List<Registration> registrations = new ArrayList<>();
    private volatile boolean closed;
    private volatile @Nullable Infos infos;

    /**
     * @param version the version of the plugin
     * @param items reads and writes item state
     * @param enchanter puts enchantments on items through the rules
     * @param registry gives the enchantments in effect
     * @param names gives the name of an enchantment in the server language, callable from any thread
     * @param descriptions gives what an enchantment does in the server language, callable from any thread
     * @param standby whether Glintwork stands by
     * @param denied whether an entity has the deny permission of an enchantment
     * @param mobs whether entities other than players use enchantments
     * @param natural gives the slot an item type is worn or held in by itself, or {@code null} for none
     * @param threads the thread checks
     * @param relations the relation sources the engine asks
     * @param log receives the line of each registration and removal of a relation source
     * @param warn receives the warning, with the failure, of the first throw and the first unknown answer of each
     *     registered relation source; never Glintwork's error reporter
     */
    public GlintworkService(String version, ItemAccess items, ItemEnchanter enchanter,
                            Supplier<EnchantmentRegistry> registry, Function<String, Component> names,
                            Function<String, Component> descriptions, BooleanSupplier standby,
                            BiPredicate<LivingEntity, String> denied, BooleanSupplier mobs,
                            Function<ItemStack, @Nullable Slot> natural, Threads threads, RelationProvider relations,
                            Consumer<String> log, BiConsumer<String, Throwable> warn) {
        this.version = Objects.requireNonNull(version, "version");
        this.items = Objects.requireNonNull(items, "items");
        this.enchanter = Objects.requireNonNull(enchanter, "enchanter");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.names = Objects.requireNonNull(names, "names");
        this.descriptions = Objects.requireNonNull(descriptions, "descriptions");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.denied = Objects.requireNonNull(denied, "denied");
        this.mobs = Objects.requireNonNull(mobs, "mobs");
        this.natural = Objects.requireNonNull(natural, "natural");
        this.threads = Objects.requireNonNull(threads, "threads");
        this.relations = Objects.requireNonNull(relations, "relations");
        this.log = Objects.requireNonNull(log, "log");
        this.warn = Objects.requireNonNull(warn, "warn");
    }

    /** Ends the service: every method throws from now on, and every relation source is removed. */
    public void close() {
        List<Registration> all;
        synchronized (lock) {
            closed = true;
            all = List.copyOf(registrations);
        }
        all.forEach(this::unregister);
    }

    /** Removes every relation source {@code plugin} registered. Any thread. */
    public void forget(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        List<Registration> owned;
        synchronized (lock) {
            owned = registrations.stream().filter(registration -> registration.owner.equals(plugin)).toList();
        }
        owned.forEach(this::unregister);
    }

    /**
     * Removes every relation source {@code plugin} registered when it is no longer enabled. Asked once its disable
     * ended, for a source it registered from another thread while its disable event ran. Any thread.
     */
    public void forgetDisabled(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        if (!plugin.isEnabled()) {
            forget(plugin);
        }
    }

    @Override
    public RelationRegistration registerRelationSource(Plugin owner, RelationSource source) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(source, "source");
        open();
        String plugin = owner.getName();
        if (!owner.isEnabled()) {
            throw new IllegalStateException(plugin + " is not enabled");
        }
        String name = source.name();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A relation source of " + plugin + " has no name");
        }
        ApiRelationSource adapter = new ApiRelationSource(owner, source, name);
        Registration registration = new Registration(owner, source, adapter);
        synchronized (lock) {
            open();
            if (!owner.isEnabled()) {
                throw new IllegalStateException(plugin + " is not enabled");
            }
            if (!relations.add(adapter, (key, failure) -> warn.accept("Relation source " + name + " of " + plugin
                + " failed (" + key + "); the pairs it was asked about are unknown.", failure))) {
                throw new IllegalArgumentException("A relation source named " + name + " is registered already");
            }
            registrations.add(registration);
        }
        log.accept("Relation source " + name + " of " + plugin + " is registered.");
        return registration;
    }

    /** Removes the source of {@code registration} and logs it, once. */
    private void unregister(Registration registration) {
        synchronized (lock) {
            if (!registration.registered) {
                return;
            }
            registration.registered = false;
            registrations.remove(registration);
            relations.remove(registration.adapter);
        }
        log.accept("Relation source " + registration.adapter.name() + " of " + registration.owner.getName()
            + " is removed.");
    }

    @Override
    public String version() {
        open();
        return version;
    }

    @Override
    public boolean standby() {
        open();
        return standby.getAsBoolean();
    }

    @Override
    public StoredEnchantments stored(@Nullable ItemStack item) {
        open();
        ItemView view = items.view(item);
        Infos now = infos();
        List<StoredEnchantment> entries = new ArrayList<>();
        for (StoredEnchant stored : StoredEnchant.of(view.state(), now.registry())) {
            entries.add(new Snapshots.Entry(stored.id(), stored.level(), now.byId().get(stored.id())));
        }
        return new Snapshots.Stored(entries, source(view.source()));
    }

    @Override
    public ActiveEnchantments active(LivingEntity holder) {
        Objects.requireNonNull(holder, "holder");
        open();
        if (!threads.owns().test(holder)) {
            throw new IllegalStateException("Glintwork.active must be called on the thread that owns the holder");
        }
        EntityEquipment equipment = holder.getEquipment();
        if (equipment == null) {
            return new Snapshots.Active(List.of());
        }
        Infos now = infos();
        boolean standing = standby.getAsBoolean();
        boolean mobsOff = !(holder instanceof Player) && !mobs.getAsBoolean();
        List<SlotEnchantment> entries = new ArrayList<>();
        for (Slot slot : Slot.values()) {
            EquipmentSlot bukkit = EquipmentReader.bukkit(slot);
            ItemStack item = equipment.getItem(bukkit);
            if (item == null || item.isEmpty()) {
                continue;
            }
            Slot worn = natural.apply(item);
            for (StoredEnchant stored : StoredEnchant.of(items.view(item).state(), now.registry())) {
                entries.add(new Snapshots.InSlot(bukkit, stored.id(), stored.level(), now.byId().get(stored.id()),
                    reason(stored, slot, worn, holder, standing, mobsOff)));
            }
        }
        return new Snapshots.Active(entries);
    }

    @Override
    public Optional<EnchantmentInfo> enchantment(String id) {
        Objects.requireNonNull(id, "id");
        open();
        return Optional.ofNullable(infos().byId().get(id));
    }

    @Override
    public List<EnchantmentInfo> enchantments() {
        open();
        return infos().all();
    }

    @Override
    public Verdict check(@Nullable ItemStack item, String id, int level, CommandSender applicant) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(applicant, "applicant");
        open();
        return Snapshots.Policy.of(enchanter.check(item, id, level, Applicant.of(applicant)));
    }

    @Override
    public ChangeResult apply(Plugin caller, ItemStack item, String id, int level, CommandSender applicant,
                              boolean bypass) {
        Objects.requireNonNull(caller, "caller");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(applicant, "applicant");
        open();
        tick("Glintwork.apply");
        Applicant asked = Applicant.named(caller.getName() + " for " + applicant.getName(), applicant);
        EnchantGate.Origin origin = new EnchantGate.Origin(EnchantGate.Route.PLUGIN,
            applicant instanceof Player player ? player : null, caller);
        ItemEnchanter.Result result = enchanter.change(origin, item, id, level, asked, bypass);
        so.alaz.glintwork.item.Verdict verdict = result.verdict();
        return new Snapshots.Result(status(result.status()), verdict == null ? null : Snapshots.Policy.of(verdict));
    }

    @Override
    public ChangeResult remove(Plugin caller, ItemStack item, String id) {
        Objects.requireNonNull(caller, "caller");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(id, "id");
        open();
        tick("Glintwork.remove");
        if (item.isEmpty()) {
            return new Snapshots.Result(ChangeStatus.NO_ITEM, null);
        }
        if (items.stoodDown()) {
            return new Snapshots.Result(ChangeStatus.STANDBY, null);
        }
        if (!items.view(item).writable()) {
            return new Snapshots.Result(ChangeStatus.NEWER_DATA, null);
        }
        ChangeStatus status = switch (items.edit(item, state -> state.without(id))) {
            case CHANGED -> ChangeStatus.CHANGED;
            case UNCHANGED -> ChangeStatus.UNCHANGED;
            // Standby turned on, or the data changed, between the checks above and the write.
            case REFUSED -> items.stoodDown() ? ChangeStatus.STANDBY : ChangeStatus.NEWER_DATA;
        };
        return new Snapshots.Result(status, null);
    }

    private void tick(String method) {
        if (!threads.tick().getAsBoolean()) {
            throw new IllegalStateException(method + " must be called on a server tick thread");
        }
    }

    private static ChangeStatus status(ItemEnchanter.Status status) {
        return switch (status) {
            case CHANGED -> ChangeStatus.CHANGED;
            case UNCHANGED -> ChangeStatus.UNCHANGED;
            case REFUSED -> ChangeStatus.REFUSED;
            case CANCELLED -> ChangeStatus.CANCELLED;
            case NO_ITEM -> ChangeStatus.NO_ITEM;
            case STANDBY -> ChangeStatus.STANDBY;
            case NEWER -> ChangeStatus.NEWER_DATA;
        };
    }

    private void open() {
        if (closed) {
            throw new IllegalStateException("Glintwork is disabled");
        }
    }

    private @Nullable InactiveReason reason(StoredEnchant stored, Slot slot, @Nullable Slot worn,
                                            LivingEntity holder, boolean standing, boolean mobsOff) {
        if (standing) {
            return InactiveReason.STANDBY;
        }
        return switch (Reports.standing(stored, slot, worn, denied.test(holder, stored.id()))) {
            case UNKNOWN -> InactiveReason.UNKNOWN;
            case DISABLED -> InactiveReason.DISABLED;
            case WRONG_SLOT -> mobsOff ? InactiveReason.MOBS_OFF : InactiveReason.WRONG_SLOT;
            case DENIED -> mobsOff ? InactiveReason.MOBS_OFF : InactiveReason.DENIED;
            case ACTIVE -> mobsOff ? InactiveReason.MOBS_OFF : null;
        };
    }

    private static ItemSource source(ItemView.Source source) {
        return switch (source) {
            case NONE -> ItemSource.NONE;
            case GLINTWORK -> ItemSource.GLINTWORK;
            case FOREIGN -> ItemSource.FOREIGN;
            case NEWER -> ItemSource.NEWER;
        };
    }

    /**
     * The infos of the registry in effect. They are built again only when the registry is another object; two threads
     * that build at once build equal values.
     */
    private Infos infos() {
        EnchantmentRegistry current = registry.get();
        Infos held = infos;
        if (held != null && held.registry() == current) {
            return held;
        }
        Map<String, EnchantmentInfo> byId = new LinkedHashMap<>();
        for (EnchantmentDefinition definition : current.all()) {
            byId.put(definition.id(), info(definition, current));
        }
        Infos built = new Infos(current, Collections.unmodifiableMap(byId), List.copyOf(byId.values()));
        infos = built;
        return built;
    }

    private EnchantmentInfo info(EnchantmentDefinition definition, EnchantmentRegistry current) {
        return new Snapshots.Info(definition.id(), definition.enabled(), definition.maxLevel(), definition.groups(),
            definition.slots().stream().map(EquipmentReader::bukkit).collect(Collectors.toSet()),
            definition.categories(), current.conflictsOf(definition.id()), names, descriptions);
    }

    /** A relation source of another plugin, as the provider asks it while it is registered. */
    private final class Registration implements RelationRegistration {

        private final Plugin owner;
        private final RelationSource source;
        private final ApiRelationSource adapter;
        /** Written under the lock of the service. */
        private volatile boolean registered = true;

        Registration(Plugin owner, RelationSource source, ApiRelationSource adapter) {
            this.owner = owner;
            this.source = source;
            this.adapter = adapter;
        }

        @Override
        public RelationSource source() {
            return source;
        }

        @Override
        public boolean isRegistered() {
            return registered;
        }

        @Override
        public void unregister() {
            GlintworkService.this.unregister(this);
        }
    }

    /**
     * The infos of one registry.
     *
     * @param byId each info by its id, in the order of the ids
     * @param all every info, in the order of the ids
     */
    private record Infos(EnchantmentRegistry registry, Map<String, EnchantmentInfo> byId, List<EnchantmentInfo> all) {
    }
}
