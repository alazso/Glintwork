package so.alaz.glintwork.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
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
import so.alaz.glintwork.api.event.ChangeCause;
import so.alaz.glintwork.api.event.EnchantmentApplyEvent;
import so.alaz.glintwork.api.event.EnchantmentItemEvent;
import so.alaz.glintwork.api.event.EnchantmentUpgradeEvent;
import so.alaz.glintwork.api.relation.Relation;
import so.alaz.glintwork.api.relation.RelationRegistration;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.command.Reports;
import so.alaz.glintwork.command.Reports.Standing;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemEnchanter;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.MemoryItem;
import so.alaz.glintwork.item.Presentation;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.service.bukkit.EventGate;
import so.alaz.glintwork.service.bukkit.ServiceListener;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

class GlintworkServiceTest {

    private static final NamespacedKey CE_ENCHANTS = new NamespacedKey("crazyenchantments", "crazyenchants");

    /** Lifesteal counts in the main hand only; Viper lists the conflict with Lifesteal. */
    private static final EnchantmentRegistry REGISTRY = EnchantmentRegistry.of(List.of(
        definition("lifesteal", true, 5, Set.of(Slot.MAIN_HAND), Set.of("legendary"), Set.of(), List.of()),
        definition("viper", true, 3, Set.of(), Set.of("elite"), Set.of("lifesteal"), List.of()),
        definition("glow", true, 1, Set.of(Slot.HEAD), Set.of(), Set.of(), List.of()),
        definition("frozen", false, 2, Set.of(), Set.of(), Set.of(), List.of()),
        definition("venom", true, 3, Set.of(), Set.of(), Set.of(), List.of(new TriggerBinding("projectile_hit",
            Scaled.constant(100), Duration.ZERO, false, false, Options.NONE, List.of(), List.of())))));

    @TempDir
    Path folder;

    private final AtomicBoolean standby = new AtomicBoolean();
    private final AtomicBoolean mobs = new AtomicBoolean(true);
    private final AtomicBoolean owned = new AtomicBoolean(true);
    private final Set<String> denied = new HashSet<>();
    private final List<String> rendered = new ArrayList<>();
    private final AtomicReference<EnchantmentRegistry> registry = new AtomicReference<>(REGISTRY);
    private final List<String> log = new ArrayList<>();
    /** The lines the service logged about relation sources. */
    private final List<String> logged = new ArrayList<>();
    /** The warnings the service logged about relation sources, with their failures in {@link #warned}. */
    private final List<String> warnings = new ArrayList<>();
    private final List<Throwable> warned = new ArrayList<>();
    @SuppressWarnings("unchecked")
    private final BiConsumer<String, Throwable> errors = mock(BiConsumer.class);
    /** Scoreboard teams, which see every pair as neutral, and the sources other plugins register. */
    private final RelationProvider relations = new RelationProvider(List.of(teams()), errors,
        Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), ZoneOffset.UTC));
    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private EnchantSettings rules = EnchantSettings.DEFAULTS;
    private ItemData data;
    private ItemAccess access;
    private ItemEnchanter enchanter;
    private GlintworkService service;

    @BeforeEach
    void setUp() throws Exception {
        CeAliases aliases = CeAliases.load();
        Path crazy = Files.createDirectory(folder.resolve("crazyenchantments"));
        data = new ItemData(new CeItemFormat(aliases, () -> false, CeLore.load(aliases, crazy, failure -> { })));
        access = new ItemAccess(data, mock(Presentation.class));
        access.standDown(standby::get);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("groups:\n  sword: {materials: [diamond_sword]}\n");
        ItemGroups groups = ItemGroups.read(yaml, "groups.yml", new TestMaterials());
        enchanter = new ItemEnchanter(access, new Eligibility(registry::get, () -> groups, () -> rules, log::add));
        service = service(new Threads(() -> true, entity -> owned.get()));
    }

    private GlintworkService service(Threads threads) {
        return new GlintworkService("1.2.3", access, enchanter, registry::get, id -> {
            rendered.add("name " + id);
            return Component.text("Name of " + id);
        }, id -> {
            rendered.add("description " + id);
            return Component.text("What " + id + " does");
        }, standby::get, (holder, id) -> holder instanceof Player && denied.contains(id), mobs::get,
            GlintworkServiceTest::natural, threads, relations, logged::add, (message, failure) -> {
                warnings.add(message);
                warned.add(failure);
            });
    }

    /** Scoreboard teams that are on and see every pair as neutral. */
    private static so.alaz.glintwork.hook.RelationSource teams() {
        return new so.alaz.glintwork.hook.RelationSource() {
            @Override
            public String name() {
                return "Scoreboard teams";
            }

            @Override
            public HookStatus status() {
                return new HookStatus("Scoreboard teams", HookState.ON, null, "Every team makes friends");
            }

            @Override
            public Relations.Relation between(LivingEntity actor, LivingEntity other) {
                return Relations.Relation.NEUTRAL;
            }
        };
    }

    /** An enabled plugin called {@code name}, of version 1.0.0. */
    private static Plugin owner(String name) {
        Plugin owner = mock(Plugin.class);
        PluginMeta meta = mock(PluginMeta.class);
        when(owner.getName()).thenReturn(name);
        when(owner.isEnabled()).thenReturn(true);
        when(owner.getPluginMeta()).thenReturn(meta);
        when(meta.getVersion()).thenReturn("1.0.0");
        return owner;
    }

    private List<String> sources() {
        return relations.statuses().stream().map(HookStatus::plugin).toList();
    }

    private static @Nullable Slot natural(ItemStack item) {
        return switch (item.getType()) {
            case DIAMOND_SWORD -> Slot.MAIN_HAND;
            case DIAMOND_HELMET -> Slot.HEAD;
            default -> null;
        };
    }

    private static EnchantmentDefinition definition(String id, boolean enabled, int max, Set<Slot> slots,
                                                    Set<String> categories, Set<String> conflicts,
                                                    List<TriggerBinding> triggers) {
        return new EnchantmentDefinition(id, enabled, max, Set.of("sword"), slots, categories, conflicts, triggers,
            List.of(), null);
    }

    /** An item of {@code material} without vanilla enchantments whose Glintwork data holds {@code enchants}. */
    private MemoryItem item(Material material, Map<String, Integer> enchants) {
        MemoryItem item = new MemoryItem(material, 1, new MemoryData()) {
            @Override
            public Map<Enchantment, Integer> getEnchantments() {
                return Map.of();
            }
        };
        data.write(item.data(), new ItemState(enchants, 0, false, false));
        return item;
    }

    private MemoryItem sword(String id, int level) {
        return item(Material.DIAMOND_SWORD, Map.of(id, level));
    }

    /** An entity that wears and holds {@code items}. */
    private static <T extends LivingEntity> T wearing(Class<T> type, Map<EquipmentSlot, ? extends ItemStack> items) {
        T holder = mock(type);
        EntityEquipment equipment = mock(EntityEquipment.class);
        items.forEach((slot, item) -> when(equipment.getItem(slot)).thenReturn(item));
        when(holder.getEquipment()).thenReturn(equipment);
        return holder;
    }

    private static List<String> entries(StoredEnchantments stored) {
        return stored.all().stream().map(entry -> entry.id() + " " + entry.level()).toList();
    }

    @Test
    void versionIsThePluginVersionAndStandbyFollowsTheCheck() {
        assertThat(service.version()).isEqualTo("1.2.3");
        assertThat(service.standby()).isFalse();

        standby.set(true);

        assertThat(service.standby()).isTrue();
    }

    @Test
    void storedListsTheEnchantmentsInTheOrderOfTheItemAndLeavesItUnchanged() {
        MemoryItem item = item(Material.DIAMOND_SWORD, Map.of("viper", 2, "lifesteal", 4));
        Map<NamespacedKey, Object> before = item.data().snapshot();
        List<String> order = access.view(item).state().enchants().entrySet().stream()
            .map(entry -> entry.getKey() + " " + entry.getValue()).toList();

        StoredEnchantments stored = service.stored(item);

        assertThat(entries(stored)).containsExactlyElementsOf(order).containsExactlyInAnyOrder("viper 2",
            "lifesteal 4");
        assertThat(stored.source()).isEqualTo(ItemSource.GLINTWORK);
        assertThat(stored.level("viper")).isEqualTo(2);
        assertThat(stored.level("glow")).isZero();
        assertThat(stored.has("lifesteal")).isTrue();
        assertThat(stored.has("glow")).isFalse();
        assertThat(stored.all().getFirst().info()).isEqualTo(service.enchantment(stored.all().getFirst().id())
            .orElseThrow());
        assertThat(item.data().snapshot()).isEqualTo(before);
    }

    @Test
    void storedOfNullAirOrAPlainItemIsEmptyWithSourceNone() {
        MemoryItem air = new MemoryItem(Material.AIR, 0, new MemoryData()) {
            @Override
            public boolean isEmpty() {
                return true;
            }
        };

        for (StoredEnchantments stored : List.of(service.stored(null), service.stored(air),
            service.stored(new MemoryItem()))) {
            assertThat(stored.all()).isEmpty();
            assertThat(stored.source()).isEqualTo(ItemSource.NONE);
            assertThat(stored.level("viper")).isZero();
        }
    }

    @Test
    void storedOfAnItemOfANewerGlintworkIsEmptyWithSourceNewer() {
        MemoryItem item = new MemoryItem();
        item.data().set(new NamespacedKey(ItemData.NAMESPACE, "schema"), PersistentDataType.INTEGER,
            ItemData.SCHEMA + 1);

        StoredEnchantments stored = service.stored(item);

        assertThat(stored.all()).isEmpty();
        assertThat(stored.source()).isEqualTo(ItemSource.NEWER);
    }

    @Test
    void storedReadsCrazyEnchantmentsDataAsForeign() {
        MemoryItem item = new MemoryItem();
        item.data().set(CE_ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":3}}");
        Map<NamespacedKey, Object> before = item.data().snapshot();

        StoredEnchantments stored = service.stored(item);

        assertThat(entries(stored)).containsExactly("viper 3");
        assertThat(stored.source()).isEqualTo(ItemSource.FOREIGN);
        assertThat(item.data().snapshot()).isEqualTo(before);
    }

    @Test
    void anIdNoFileDefinesIsStoredWithoutInfo() {
        StoredEnchantments stored = service.stored(item(Material.DIAMOND_SWORD, Map.of("ghost", 2, "viper", 1)));

        assertThat(stored.all()).extracting(StoredEnchantment::id).containsExactly("ghost", "viper");
        assertThat(stored.all().getFirst().info()).isNull();
        assertThat(stored.all().getFirst().level()).isEqualTo(2);
        assertThat(stored.all().getLast().info()).isNotNull();
    }

    /**
     * One enchantment on one item of one holder.
     *
     * @param expected the reason the service gives, or {@code null} for an active enchantment
     */
    record Case(String name, boolean standby, boolean player, boolean mobs, Material material, EquipmentSlot slot,
                String id, boolean denied, @Nullable InactiveReason expected) {

        @Override
        public String toString() {
            return name;
        }
    }

    static Stream<Case> reasons() {
        return Stream.of(
            new Case("standby", true, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND, "lifesteal", false,
                InactiveReason.STANDBY),
            new Case("unknown id", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND, "ghost", false,
                InactiveReason.UNKNOWN),
            new Case("disabled", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND, "frozen", false,
                InactiveReason.DISABLED),
            new Case("a zombie while mobs is off", false, false, false, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
                "lifesteal", false, InactiveReason.MOBS_OFF),
            new Case("a helmet enchantment in the main hand", false, true, true, Material.DIAMOND_SWORD,
                EquipmentSlot.HAND, "glow", false, InactiveReason.WRONG_SLOT),
            new Case("the deny permission", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
                "lifesteal", true, InactiveReason.DENIED),
            new Case("active", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND, "lifesteal", false,
                null),
            new Case("a zombie while mobs is on", false, false, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
                "lifesteal", false, null));
    }

    static Stream<Case> orders() {
        return Stream.of(
            new Case("standby before unknown", true, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND, "ghost",
                false, InactiveReason.STANDBY),
            new Case("unknown before mobs off", false, false, false, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
                "ghost", false, InactiveReason.UNKNOWN),
            new Case("disabled before a wrong slot", false, true, true, Material.DIAMOND_SWORD,
                EquipmentSlot.OFF_HAND, "frozen", false, InactiveReason.DISABLED),
            new Case("mobs off before a wrong slot", false, false, false, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
                "glow", false, InactiveReason.MOBS_OFF),
            new Case("a wrong slot before denied", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
                "glow", true, InactiveReason.WRONG_SLOT));
    }

    private @Nullable InactiveReason reasonOf(Case scenario) {
        standby.set(scenario.standby());
        mobs.set(scenario.mobs());
        if (scenario.denied()) {
            denied.add(scenario.id());
        }
        MemoryItem item = item(scenario.material(), Map.of(scenario.id(), 2));
        Class<? extends LivingEntity> type = scenario.player() ? Player.class : Zombie.class;
        LivingEntity holder = wearing(type, Map.of(scenario.slot(), item));

        List<SlotEnchantment> all = service.active(holder).all();

        assertThat(all).singleElement().satisfies(entry -> {
            assertThat(entry.id()).isEqualTo(scenario.id());
            assertThat(entry.level()).isEqualTo(2);
            assertThat(entry.slot()).isEqualTo(scenario.slot());
            assertThat(entry.isActive()).isEqualTo(entry.inactiveReason() == null);
        });
        return all.getFirst().inactiveReason();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("reasons")
    void activeGivesEachReasonTheEngineWouldGive(Case scenario) {
        assertThat(reasonOf(scenario)).isEqualTo(scenario.expected());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("orders")
    void theFirstReasonInTheOrderOfTheEnumIsGiven(Case scenario) {
        assertThat(reasonOf(scenario)).isEqualTo(scenario.expected());
    }

    @Test
    void everyStandingOfInspectIsTheSameAnswer() {
        Map<Standing, Case> cases = new EnumMap<>(Standing.class);
        cases.put(Standing.ACTIVE, new Case("active", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
            "lifesteal", false, null));
        cases.put(Standing.UNKNOWN, new Case("unknown", false, true, true, Material.DIAMOND_SWORD,
            EquipmentSlot.HAND, "ghost", false, null));
        cases.put(Standing.DISABLED, new Case("disabled", false, true, true, Material.DIAMOND_SWORD,
            EquipmentSlot.HAND, "frozen", false, null));
        cases.put(Standing.WRONG_SLOT, new Case("wrong slot", false, true, true, Material.DIAMOND_SWORD,
            EquipmentSlot.OFF_HAND, "lifesteal", false, null));
        cases.put(Standing.DENIED, new Case("denied", false, true, true, Material.DIAMOND_SWORD, EquipmentSlot.HAND,
            "lifesteal", true, null));

        assertThat(cases).containsOnlyKeys(Standing.values());
        cases.forEach((standing, scenario) -> {
            denied.clear();
            Slot slot = scenario.slot() == EquipmentSlot.HAND ? Slot.MAIN_HAND : Slot.OFF_HAND;
            StoredEnchant stored = StoredEnchant.of(new ItemState(Map.of(scenario.id(), 2), 0, false, false),
                REGISTRY).getFirst();
            Standing inspect = Reports.standing(stored, slot, Slot.MAIN_HAND, scenario.denied());

            InactiveReason reason = reasonOf(scenario);

            assertThat(inspect).isEqualTo(standing);
            assertThat(reason == null ? Standing.ACTIVE : Standing.valueOf(reason.name())).isEqualTo(standing);
        });
    }

    @Test
    void anEnchantmentOnlyProjectilesRunIsActiveInEitherHand() {
        Player player = wearing(Player.class, Map.of(EquipmentSlot.HAND, sword("venom", 1),
            EquipmentSlot.OFF_HAND, sword("venom", 2), EquipmentSlot.HEAD, sword("venom", 3)));

        ActiveEnchantments active = service.active(player);

        assertThat(active.slot(EquipmentSlot.HAND)).singleElement()
            .satisfies(entry -> assertThat(entry.isActive()).isTrue());
        assertThat(active.slot(EquipmentSlot.OFF_HAND)).singleElement()
            .satisfies(entry -> assertThat(entry.isActive()).isTrue());
        assertThat(active.slot(EquipmentSlot.HEAD)).singleElement()
            .satisfies(entry -> assertThat(entry.inactiveReason()).isEqualTo(InactiveReason.WRONG_SLOT));
        assertThat(active.level("venom")).isEqualTo(2);
    }

    @Test
    void levelIsTheHighestActiveLevelOfAnId() {
        Player player = wearing(Player.class, Map.of(EquipmentSlot.HAND, sword("lifesteal", 2),
            EquipmentSlot.HEAD, item(Material.DIAMOND_HELMET, Map.of("lifesteal", 3, "glow", 1)),
            EquipmentSlot.OFF_HAND, sword("lifesteal", 4)));

        ActiveEnchantments active = service.active(player);

        assertThat(active.all()).extracting(entry -> entry.slot() + " " + entry.id() + " " + entry.level())
            .containsExactly("HEAD glow 1", "HEAD lifesteal 3", "HAND lifesteal 2", "OFF_HAND lifesteal 4");
        assertThat(active.active()).extracting(entry -> entry.slot() + " " + entry.id())
            .containsExactly("HEAD glow", "HAND lifesteal");
        assertThat(active.level("lifesteal")).isEqualTo(2);
        assertThat(active.level("glow")).isEqualTo(1);
        assertThat(active.level("viper")).isZero();
        assertThat(active.slot(EquipmentSlot.BODY)).isEmpty();
        assertThat(active.slot(EquipmentSlot.FEET)).isEmpty();
    }

    @Test
    void activeOffTheThreadThatOwnsTheHolderThrows() {
        Server server = mock(Server.class);
        Player player = mock(Player.class);
        GlintworkService checked = service(Threads.of(server));

        assertThatThrownBy(() -> checked.active(player)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(player);

        when(server.isOwnedByCurrentRegion(player)).thenReturn(true);
        when(server.isPrimaryThread()).thenReturn(true);

        assertThat(checked.active(player).all()).isEmpty();
        assertThat(Threads.of(server).tick().getAsBoolean()).isTrue();
    }

    @Test
    void enchantmentGivesTheDefinitionWithItsTextsSlotsAndConflictsInBothDirections() {
        EnchantmentInfo lifesteal = service.enchantment("lifesteal").orElseThrow();
        EnchantmentInfo viper = service.enchantment("viper").orElseThrow();

        assertThat(lifesteal.id()).isEqualTo("lifesteal");
        assertThat(lifesteal.enabled()).isTrue();
        assertThat(lifesteal.maxLevel()).isEqualTo(5);
        assertThat(lifesteal.name()).isEqualTo(Component.text("Name of lifesteal"));
        assertThat(lifesteal.description()).isEqualTo(Component.text("What lifesteal does"));
        assertThat(lifesteal.groups()).containsExactly("sword");
        assertThat(lifesteal.slots()).containsExactly(EquipmentSlot.HAND);
        assertThat(lifesteal.categories()).containsExactly("legendary");
        assertThat(lifesteal.conflicts()).containsExactly("viper");
        assertThat(viper.conflicts()).containsExactly("lifesteal");
        assertThat(viper.slots()).isEmpty();
        assertThat(service.enchantment("frozen").orElseThrow().enabled()).isFalse();
        assertThat(service.enchantment("glow").orElseThrow().slots()).containsExactly(EquipmentSlot.HEAD);
    }

    @Test
    void enchantmentsAreInTheOrderOfTheIdsAndAnUnknownIdIsEmpty() {
        assertThat(service.enchantments()).extracting(EnchantmentInfo::id)
            .containsExactly("frozen", "glow", "lifesteal", "venom", "viper");
        assertThat(service.enchantment("ghost")).isEmpty();
    }

    @Test
    void everyCollectionTheServiceGivesIsUnmodifiable() {
        StoredEnchantments stored = service.stored(sword("lifesteal", 1));
        ActiveEnchantments active = service.active(wearing(Player.class, Map.of(EquipmentSlot.HAND,
            sword("lifesteal", 1))));
        EnchantmentInfo info = service.enchantment("viper").orElseThrow();
        StoredEnchantment entry = stored.all().getFirst();
        SlotEnchantment held = active.all().getFirst();

        assertThatThrownBy(() -> stored.all().add(entry)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> active.all().add(held)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> active.active().add(held)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> active.slot(EquipmentSlot.HAND).add(held))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> service.enchantments().add(info)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> info.groups().add("bow")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> info.slots().add(EquipmentSlot.FEET))
            .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> info.categories().add("rare")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> info.conflicts().add("glow")).isInstanceOf(UnsupportedOperationException.class);
        Map<String, String> details = service.check(sword("lifesteal", 1), "viper", 1, sender("Alex")).details();
        assertThat(details).containsEntry("other", "lifesteal");
        assertThatThrownBy(() -> details.put("other", "glow")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void everyMethodThrowsOnceTheServiceIsClosed() {
        Player player = wearing(Player.class, Map.of());
        MemoryItem item = sword("viper", 1);
        Map<NamespacedKey, Object> before = item.data().snapshot();
        Plugin plugin = plugin();

        service.close();

        List<Runnable> calls = List.of(service::version, service::standby, () -> service.stored(item),
            () -> service.active(player), () -> service.enchantment("viper"), service::enchantments,
            () -> service.check(item, "viper", 2, player), () -> service.apply(plugin, item, "viper", 2, player,
                false), () -> service.remove(plugin, item, "viper"),
            () -> service.registerRelationSource(owner("PartyPlugin"), new ScriptedSource("Parties", null)));
        for (Runnable call : calls) {
            assertThatThrownBy(call::run).isInstanceOf(IllegalStateException.class)
                .hasMessage("Glintwork is disabled");
        }
        assertThat(item.data().snapshot()).isEqualTo(before);
    }

    @Test
    void anInfoIsBuiltOncePerRegistryAndRendersItsTextsWhenAsked() {
        Function<StoredEnchantments, EnchantmentInfo> first = stored -> stored.all().getFirst().info();
        EnchantmentInfo once = first.apply(service.stored(sword("viper", 1)));

        assertThat(first.apply(service.stored(sword("viper", 2)))).isSameAs(once);
        assertThat(service.enchantment("viper").orElseThrow()).isSameAs(once);
        assertThat(rendered).isEmpty();

        once.name();
        once.name();
        once.description();

        assertThat(rendered).containsExactly("name viper", "name viper", "description viper");

        registry.set(EnchantmentRegistry.of(List.copyOf(REGISTRY.all())));
        EnchantmentInfo again = service.enchantment("viper").orElseThrow();

        assertThat(again).isNotSameAs(once).isEqualTo(once);
    }

    /** The example plugin, by its name. */
    private static Plugin plugin() {
        Plugin plugin = mock(Plugin.class);
        when(plugin.getName()).thenReturn("GlintworkDisenchanter");
        return plugin;
    }

    /** A player called {@code name} who holds {@code permissions} and nothing else. */
    private static Player sender(String name, String... permissions) {
        Player player = mock(Player.class);
        Set<String> held = Set.of(permissions);
        when(player.getName()).thenReturn(name);
        when(player.isPermissionSet(anyString()))
            .thenAnswer(call -> held.contains(call.<String>getArgument(0)));
        when(player.hasPermission(anyString()))
            .thenAnswer(call -> held.contains(call.<String>getArgument(0)));
        Set<PermissionAttachmentInfo> effective = new HashSet<>();
        for (String permission : permissions) {
            effective.add(new PermissionAttachmentInfo(player, permission, null, true));
        }
        when(player.getEffectivePermissions()).thenReturn(effective);
        return player;
    }

    @Test
    void checkAnswersByTheRulesAloneAndNeverBypasses() {
        Player admin = sender("Sam", Eligibility.BYPASS);
        MemoryItem item = sword("viper", 1);
        Map<NamespacedKey, Object> before = item.data().snapshot();

        Verdict verdict = service.check(item, "lifesteal", 9, admin);

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.refusal()).isEqualTo(Refusal.CONFLICT);
        assertThat(verdict.bypassed()).isFalse();

        Verdict level = service.check(sword("glow", 1), "lifesteal", 9, admin);

        assertThat(level.allowed()).isFalse();
        assertThat(level.refusal()).isEqualTo(Refusal.LEVEL);
        assertThat(level.bypassed()).isFalse();
        assertThat(level.details()).containsEntry("enchantment", "lifesteal").containsEntry("level", "9")
            .containsEntry("item", "diamond_sword").containsEntry("max", "5");

        Verdict allowed = service.check(item, "glow", 1, sender("Alex"));

        assertThat(allowed.allowed()).isTrue();
        assertThat(allowed.refusal()).isNull();
        assertThat(allowed.bypassed()).isFalse();
        assertThat(allowed.details()).isEmpty();
        assertThat(service.check(null, "glow", 1, admin).refusal()).isEqualTo(Refusal.ITEM);
        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(log).isEmpty();
    }

    @Test
    void everyReasonOfThePolicyIsTheRefusalOfTheSameName() {
        List<String> reasons = Stream.of(so.alaz.glintwork.item.Verdict.Reason.values())
            .filter(reason -> reason != so.alaz.glintwork.item.Verdict.Reason.NONE)
            .map(Enum::name)
            .toList();

        assertThat(Stream.of(Refusal.values()).map(Enum::name).toList()).containsExactlyElementsOf(reasons);
    }

    @Test
    void theDetailsOfAVerdictAreThoseOfThePolicyMessages() {
        rules = new EnchantSettings(1, 1, false, false, false);

        Verdict limit = service.check(sword("glow", 1), "venom", 1, sender("Alex"));

        assertThat(limit.refusal()).isEqualTo(Refusal.LIMIT);
        assertThat(limit.details()).containsOnlyKeys("enchantment", "level", "item", "max", "limit", "base_limit",
            "item_slots", "max_limit");
        assertThat(limit.details()).containsEntry("limit", "1").containsEntry("base_limit", "1")
            .containsEntry("item_slots", "0").containsEntry("max_limit", "1");

        Verdict conflict = service.check(sword("lifesteal", 2), "viper", 1, sender("Alex"));

        assertThat(conflict.refusal()).isEqualTo(Refusal.CONFLICT);
        assertThat(conflict.details()).containsOnlyKeys("enchantment", "level", "item", "max", "other")
            .containsEntry("other", "lifesteal");

        rules = new EnchantSettings(8, 10, false, true, false);
        Verdict permission = service.check(sword("glow", 1), "venom", 1, sender("Alex"));

        assertThat(permission.refusal()).isEqualTo(Refusal.PERMISSION);
        assertThat(permission.details()).containsEntry("permission", "glintwork.enchant.venom");
        assertThat(service.check(sword("glow", 1), "venom", 1, sender("Alex", "glintwork.enchant.venom"))
            .allowed()).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = ChangeStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "CANCELLED")
    void applyEndsAsTheChangeEnds(ChangeStatus expected) {
        MemoryItem item = switch (expected) {
            case NO_ITEM -> new MemoryItem(Material.AIR, 0, new MemoryData()) {
                @Override
                public boolean isEmpty() {
                    return true;
                }
            };
            case NEWER_DATA -> {
                MemoryItem newer = new MemoryItem();
                newer.data().set(new NamespacedKey(ItemData.NAMESPACE, "schema"), PersistentDataType.INTEGER,
                    ItemData.SCHEMA + 1);
                yield newer;
            }
            case UNCHANGED -> sword("viper", 2);
            default -> sword("glow", 1);
        };
        standby.set(expected == ChangeStatus.STANDBY);
        int level = expected == ChangeStatus.REFUSED ? 9 : 2;
        Map<NamespacedKey, Object> before = item.data().snapshot();

        ChangeResult result = service.apply(plugin(), item, "viper", level, sender("Alex"), false);

        assertThat(result.status()).isEqualTo(expected);
        assertThat(result.changed()).isEqualTo(expected == ChangeStatus.CHANGED);
        boolean decided = expected == ChangeStatus.REFUSED || expected == ChangeStatus.UNCHANGED
            || expected == ChangeStatus.CHANGED;
        assertThat(result.verdict() != null).isEqualTo(decided);
        if (expected == ChangeStatus.CHANGED) {
            assertThat(entries(service.stored(item))).containsExactlyInAnyOrder("glow 1", "viper 2");
            assertThat(result.verdict().allowed()).isTrue();
        } else {
            assertThat(item.data().snapshot()).isEqualTo(before);
        }
        if (expected == ChangeStatus.REFUSED) {
            assertThat(result.verdict().refusal()).isEqualTo(Refusal.LEVEL);
        }
        assertThat(log).isEmpty();
    }

    @Test
    void aBypassNeedsTheBypassPermissionOfTheApplicantAndIsLoggedWithThePlugin() {
        Plugin plugin = plugin();
        MemoryItem refused = sword("glow", 1);
        MemoryItem unasked = sword("glow", 1);
        MemoryItem bypassed = sword("glow", 1);

        ChangeResult without = service.apply(plugin, refused, "viper", 9, sender("Alex"), true);
        ChangeResult notAsked = service.apply(plugin, unasked, "viper", 9, sender("Steve", Eligibility.BYPASS),
            false);

        assertThat(without.status()).isEqualTo(ChangeStatus.REFUSED);
        assertThat(without.verdict().bypassed()).isFalse();
        assertThat(notAsked.status()).isEqualTo(ChangeStatus.REFUSED);
        assertThat(log).isEmpty();

        ChangeResult with = service.apply(plugin, bypassed, "viper", 9, sender("Steve", Eligibility.BYPASS), true);

        assertThat(with.status()).isEqualTo(ChangeStatus.CHANGED);
        assertThat(with.verdict().allowed()).isTrue();
        assertThat(with.verdict().bypassed()).isTrue();
        assertThat(with.verdict().refusal()).isEqualTo(Refusal.LEVEL);
        assertThat(service.stored(bypassed).level("viper")).isEqualTo(9);
        assertThat(service.stored(refused).level("viper")).isZero();
        assertThat(service.stored(unasked).level("viper")).isZero();
        assertThat(log).containsExactly("GlintworkDisenchanter for Steve bypassed the enchantment policy: viper 9 on "
            + "diamond_sword, which the rule level refuses.");
        assertThat(service.apply(plugin, sword("glow", 1), "viper", Eligibility.HIGHEST_LEVEL + 1,
            sender("Steve", Eligibility.BYPASS), true).status()).isEqualTo(ChangeStatus.REFUSED);
        assertThat(service.apply(plugin, sword("glow", 1), "viper", 0, sender("Steve", Eligibility.BYPASS), true)
            .status()).isEqualTo(ChangeStatus.REFUSED);
        assertThat(service.apply(plugin, sword("glow", 1), "ghost", 1, sender("Steve", Eligibility.BYPASS), true)
            .verdict().refusal()).isEqualTo(Refusal.UNKNOWN);
        assertThat(log).hasSize(1);
    }

    @Test
    void removeTakesOneEnchantmentOffAndKeepsTheOthers() {
        MemoryItem item = item(Material.DIAMOND_SWORD, Map.of("viper", 2, "glow", 1, "ghost", 3));
        Plugin plugin = plugin();

        ChangeResult result = service.remove(plugin, item, "viper");

        assertThat(result.status()).isEqualTo(ChangeStatus.CHANGED);
        assertThat(result.changed()).isTrue();
        assertThat(result.verdict()).isNull();
        assertThat(entries(service.stored(item))).containsExactlyInAnyOrder("glow 1", "ghost 3");
        assertThat(service.remove(plugin, item, "ghost").status()).isEqualTo(ChangeStatus.CHANGED);
        assertThat(entries(service.stored(item))).containsExactly("glow 1");
        assertThatThrownBy(() -> service.remove(null, item, "glow")).isInstanceOf(NullPointerException.class);
        assertThat(entries(service.stored(item))).containsExactly("glow 1");
        verify(plugin, never()).getName();
        assertThat(log).isEmpty();
    }

    @Test
    void removeOfAnIdTheItemDoesNotStoreIsUnchangedAndAnEmptyNewerOrStandbyItemSaysSo() {
        Plugin plugin = plugin();
        MemoryItem sword = sword("glow", 1);
        Map<NamespacedKey, Object> before = sword.data().snapshot();
        MemoryItem air = new MemoryItem(Material.AIR, 0, new MemoryData()) {
            @Override
            public boolean isEmpty() {
                return true;
            }
        };
        MemoryItem newer = new MemoryItem();
        newer.data().set(new NamespacedKey(ItemData.NAMESPACE, "schema"), PersistentDataType.INTEGER,
            ItemData.SCHEMA + 1);

        ChangeResult unchanged = service.remove(plugin, sword, "viper");
        ChangeResult empty = service.remove(plugin, air, "viper");
        ChangeResult old = service.remove(plugin, newer, "viper");
        standby.set(true);
        ChangeResult standing = service.remove(plugin, sword, "glow");

        assertThat(List.of(unchanged, empty, old, standing)).extracting(ChangeResult::status).containsExactly(
            ChangeStatus.UNCHANGED, ChangeStatus.NO_ITEM, ChangeStatus.NEWER_DATA, ChangeStatus.STANDBY);
        assertThat(List.of(unchanged, empty, old, standing)).allSatisfy(result -> {
            assertThat(result.verdict()).isNull();
            assertThat(result.changed()).isFalse();
        });
        assertThat(sword.data().snapshot()).isEqualTo(before);
        assertThat(newer.data().snapshot()).hasSize(1);
    }

    @Test
    void aRemoveWhoseWriteStandbyRefusesAfterTheChecksEndsAsStandbyWithNoVerdict() {
        AtomicInteger reads = new AtomicInteger();
        access.standDown(() -> reads.getAndIncrement() > 0);
        MemoryItem sword = sword("glow", 1);
        Map<NamespacedKey, Object> before = sword.data().snapshot();

        ChangeResult result = service.remove(plugin(), sword, "glow");

        assertThat(result.status()).isEqualTo(ChangeStatus.STANDBY);
        assertThat(result.verdict()).isNull();
        assertThat(result.changed()).isFalse();
        assertThat(reads).hasValueGreaterThan(1);
        assertThat(sword.data().snapshot()).isEqualTo(before);
    }

    @Test
    void applyAndRemoveOffATickThreadThrowAndChangeNothing() {
        GlintworkService off = service(new Threads(() -> false, entity -> true));
        MemoryItem item = sword("glow", 1);
        Map<NamespacedKey, Object> before = item.data().snapshot();
        Plugin plugin = plugin();
        Player admin = sender("Steve", Eligibility.BYPASS);

        assertThatThrownBy(() -> off.apply(plugin, item, "viper", 9, admin, true))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("Glintwork.apply");
        assertThatThrownBy(() -> off.remove(plugin, item, "glow"))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("Glintwork.remove");

        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(log).isEmpty();
        assertThat(off.check(item, "viper", 2, admin).allowed()).isTrue();
    }

    @Test
    void applyFiresWithThePluginCauseAndACancelEndsCancelled() {
        List<Event> fired = new ArrayList<>();
        AtomicBoolean cancel = new AtomicBoolean(true);
        CommandSender console = mock(CommandSender.class);
        enchanter.gate(new EventGate(event -> {
            fired.add(event);
            ((Cancellable) event).setCancelled(cancel.get());
        }, console));
        List<HandlerList> lists = List.of(EnchantmentApplyEvent.getHandlerList(),
            EnchantmentUpgradeEvent.getHandlerList());
        RegisteredListener listener = new RegisteredListener(new Listener() { }, (owner, event) -> { },
            EventPriority.NORMAL, mock(Plugin.class), false);
        lists.forEach(list -> list.register(listener));
        try {
            Plugin plugin = plugin();
            Player steve = sender("Steve", Eligibility.BYPASS);
            MemoryItem item = sword("glow", 1);
            Map<NamespacedKey, Object> before = item.data().snapshot();

            ChangeResult added = service.apply(plugin, item, "viper", 9, steve, true);
            ChangeResult raised = service.apply(plugin, item, "glow", 1, console, false);

            assertThat(added.status()).isEqualTo(ChangeStatus.CANCELLED);
            assertThat(added.changed()).isFalse();
            assertThat(added.verdict()).isNotNull();
            assertThat(added.verdict().allowed()).isTrue();
            assertThat(added.verdict().bypassed()).isTrue();
            assertThat(raised.status()).isEqualTo(ChangeStatus.UNCHANGED);
            assertThat(item.data().snapshot()).isEqualTo(before);
            assertThat(log).isEmpty();
            EnchantmentApplyEvent apply = (EnchantmentApplyEvent) fired.getFirst();
            assertThat(fired).hasSize(1);
            assertThat(apply.getCause()).isEqualTo(ChangeCause.PLUGIN);
            assertThat(apply.getPlugin()).isSameAs(plugin);
            assertThat(apply.getPlayer()).isSameAs(steve);
            assertThat(apply.getApplicant()).isSameAs(steve);
            assertThat(apply.getEnchantment()).isEqualTo("viper");
            assertThat(apply.getLevel()).isEqualTo(9);
            assertThat(apply.isBypassed()).isTrue();

            ChangeResult lowered = service.apply(plugin, sword("viper", 3), "viper", 2, console, false);

            assertThat(lowered.status()).isEqualTo(ChangeStatus.CANCELLED);
            EnchantmentItemEvent event = (EnchantmentItemEvent) fired.getLast();
            assertThat(event).isInstanceOf(EnchantmentUpgradeEvent.class);
            assertThat(((EnchantmentUpgradeEvent) event).getPreviousLevel()).isEqualTo(3);
            assertThat(((EnchantmentUpgradeEvent) event).getLevel()).isEqualTo(2);
            assertThat(event.getCause()).isEqualTo(ChangeCause.PLUGIN);
            assertThat(event.getPlayer()).isNull();
            assertThat(event.getApplicant()).isSameAs(console);

            cancel.set(false);

            assertThat(service.apply(plugin, item, "viper", 2, steve, false).status())
                .isEqualTo(ChangeStatus.CHANGED);
            assertThat(service.stored(item).level("viper")).isEqualTo(2);
            assertThat(fired).hasSize(3);
        } finally {
            lists.forEach(list -> list.unregister(listener));
        }
    }

    @Test
    void registerRefusesADisabledOwnerABlankNameAndATakenName() {
        Plugin sleepy = mock(Plugin.class);
        when(sleepy.getName()).thenReturn("SleepyPlugin");
        Plugin partyPlugin = owner("PartyPlugin");
        ScriptedSource parties = new ScriptedSource("Parties", Relation.FRIENDLY);

        assertThatThrownBy(() -> service.registerRelationSource(sleepy, parties))
            .isInstanceOf(IllegalStateException.class).hasMessage("SleepyPlugin is not enabled");
        assertThat(parties.names).hasValue(0);
        for (String blank : List.of("", "   ")) {
            assertThatThrownBy(() -> service.registerRelationSource(partyPlugin, new ScriptedSource(blank, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A relation source of PartyPlugin has no name");
        }
        assertThatThrownBy(() -> service.registerRelationSource(partyPlugin, new ScriptedSource("scoreboard TEAMS",
            Relation.FRIENDLY))).isInstanceOf(IllegalArgumentException.class)
            .hasMessage("A relation source named scoreboard TEAMS is registered already");

        RelationRegistration registered = service.registerRelationSource(partyPlugin, parties);
        ScriptedSource copy = new ScriptedSource("PARTIES", Relation.FRIENDLY);

        assertThatThrownBy(() -> service.registerRelationSource(owner("IslandPlugin"), copy))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("A relation source named PARTIES is registered already");
        assertThatThrownBy(() -> service.registerRelationSource(partyPlugin, parties))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(registered.isRegistered()).isTrue();
        assertThat(registered.source()).isSameAs(parties);
        assertThat(parties.names).hasValue(2);
        assertThat(copy.names).hasValue(1);
        assertThat(sources()).containsExactly("Scoreboard teams", "Parties");
        assertThat(logged).containsExactly("Relation source Parties of PartyPlugin is registered.");
        assertThatThrownBy(() -> service.registerRelationSource(partyPlugin, null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void unregisterIsIdempotentAndForgetRemovesTheSourcesOfOnePlugin() {
        Plugin partyPlugin = owner("PartyPlugin");
        Plugin islandPlugin = owner("IslandPlugin");
        ScriptedSource parties = new ScriptedSource("Parties", Relation.FRIENDLY);
        RelationRegistration first = service.registerRelationSource(partyPlugin, parties);
        RelationRegistration second = service.registerRelationSource(partyPlugin,
            new ScriptedSource("Guilds", Relation.NEUTRAL));
        RelationRegistration third = service.registerRelationSource(islandPlugin,
            new ScriptedSource("Islands", Relation.HOSTILE));

        assertThat(relations.between(alex, sam)).isEqualTo(Relations.Relation.FRIENDLY);

        first.unregister();
        first.unregister();

        assertThat(first.isRegistered()).isFalse();
        assertThat(second.isRegistered()).isTrue();
        assertThat(relations.between(alex, sam)).isEqualTo(Relations.Relation.HOSTILE);
        assertThat(sources()).containsExactly("Scoreboard teams", "Guilds", "Islands");

        PluginDisableEvent disabled = mock(PluginDisableEvent.class);
        when(disabled.getPlugin()).thenReturn(partyPlugin);
        new ServiceListener(service, task -> { }).onPluginDisable(disabled);

        assertThat(second.isRegistered()).isFalse();
        assertThat(third.isRegistered()).isTrue();
        assertThat(sources()).containsExactly("Scoreboard teams", "Islands");

        second.unregister();
        service.forget(partyPlugin);

        assertThat(logged).containsExactly("Relation source Parties of PartyPlugin is registered.",
            "Relation source Guilds of PartyPlugin is registered.",
            "Relation source Islands of IslandPlugin is registered.",
            "Relation source Parties of PartyPlugin is removed.",
            "Relation source Guilds of PartyPlugin is removed.");
        assertThat(service.registerRelationSource(partyPlugin, parties).isRegistered()).isTrue();
        assertThat(sources()).containsExactly("Scoreboard teams", "Islands", "Parties");
    }

    @Test
    void aSourceRegisteredWhileItsPluginDisablesIsRemovedOnceTheDisableEnded() {
        Plugin partyPlugin = owner("PartyPlugin");
        Plugin islandPlugin = owner("IslandPlugin");
        List<Runnable> later = new ArrayList<>();
        ServiceListener listener = new ServiceListener(service, later::add);
        PluginDisableEvent parties = mock(PluginDisableEvent.class);
        when(parties.getPlugin()).thenReturn(partyPlugin);
        PluginDisableEvent islands = mock(PluginDisableEvent.class);
        when(islands.getPlugin()).thenReturn(islandPlugin);

        listener.onPluginDisable(parties);
        listener.onPluginDisable(islands);
        RelationRegistration late = service.registerRelationSource(partyPlugin,
            new ScriptedSource("Parties", Relation.FRIENDLY));
        RelationRegistration again = service.registerRelationSource(islandPlugin,
            new ScriptedSource("Islands", Relation.HOSTILE));
        when(partyPlugin.isEnabled()).thenReturn(false);

        assertThat(later).hasSize(2);
        later.forEach(Runnable::run);

        assertThat(late.isRegistered()).isFalse();
        assertThat(again.isRegistered()).isTrue();
        assertThat(sources()).containsExactly("Scoreboard teams", "Islands");
        assertThat(logged).containsExactly("Relation source Parties of PartyPlugin is registered.",
            "Relation source Islands of IslandPlugin is registered.",
            "Relation source Parties of PartyPlugin is removed.");
    }

    @Test
    void anOwnerThatStopsBeingEnabledBeforeTheSourceIsAddedIsRefused() {
        Plugin partyPlugin = owner("PartyPlugin");
        when(partyPlugin.isEnabled()).thenReturn(true, false);

        assertThatThrownBy(() -> service.registerRelationSource(partyPlugin,
            new ScriptedSource("Parties", Relation.FRIENDLY)))
            .isInstanceOf(IllegalStateException.class).hasMessage("PartyPlugin is not enabled");
        assertThat(sources()).containsExactly("Scoreboard teams");
        assertThat(logged).isEmpty();
    }

    @Test
    void closingRemovesEverySourceAndRefusesNewOnes() {
        Plugin partyPlugin = owner("PartyPlugin");
        RelationRegistration parties = service.registerRelationSource(partyPlugin,
            new ScriptedSource("Parties", Relation.FRIENDLY));
        RelationRegistration islands = service.registerRelationSource(owner("IslandPlugin"),
            new ScriptedSource("Islands", Relation.HOSTILE));

        service.close();

        assertThat(parties.isRegistered()).isFalse();
        assertThat(islands.isRegistered()).isFalse();
        assertThat(sources()).containsExactly("Scoreboard teams");
        assertThat(relations.between(alex, sam)).isEqualTo(Relations.Relation.NEUTRAL);
        assertThatThrownBy(() -> service.registerRelationSource(partyPlugin,
            new ScriptedSource("Guilds", Relation.FRIENDLY))).isInstanceOf(IllegalStateException.class)
            .hasMessage("Glintwork is disabled");

        parties.unregister();
        service.forget(partyPlugin);

        assertThat(logged).containsExactly("Relation source Parties of PartyPlugin is registered.",
            "Relation source Islands of IslandPlugin is registered.",
            "Relation source Parties of PartyPlugin is removed.",
            "Relation source Islands of IslandPlugin is removed.");
        assertThat(sources()).containsExactly("Scoreboard teams");
    }

    @Test
    void registerAndRemoveAreLogged() {
        RelationRegistration registration = service.registerRelationSource(owner("PartyPlugin"),
            new ScriptedSource("Parties", Relation.NEUTRAL));

        assertThat(logged).containsExactly("Relation source Parties of PartyPlugin is registered.");

        registration.unregister();

        assertThat(logged).containsExactly("Relation source Parties of PartyPlugin is registered.",
            "Relation source Parties of PartyPlugin is removed.");
        assertThat(warnings).isEmpty();
        assertThat(log).isEmpty();
    }

    @Test
    void aFailingRegisteredSourceIsLoggedWithItsPluginAndNeverReported() {
        IllegalStateException down = new IllegalStateException("down");
        ScriptedSource parties = new ScriptedSource("Parties", null);
        parties.answer = () -> {
            throw down;
        };
        service.registerRelationSource(owner("PartyPlugin"), parties);

        for (int round = 0; round < 3; round++) {
            assertThat(relations.between(alex, sam)).isEqualTo(Relations.Relation.UNKNOWN);
        }

        verifyNoInteractions(errors);
        assertThat(warnings).containsExactly("Relation source Parties of PartyPlugin failed (relations.parties); the"
            + " pairs it was asked about are unknown.");
        assertThat(warned).containsExactly(down);
        assertThat(parties.asked).hasSize(3);
    }
}
