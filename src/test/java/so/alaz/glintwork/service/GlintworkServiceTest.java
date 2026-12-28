package so.alaz.glintwork.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.api.ActiveEnchantments;
import so.alaz.glintwork.api.EnchantmentInfo;
import so.alaz.glintwork.api.InactiveReason;
import so.alaz.glintwork.api.ItemSource;
import so.alaz.glintwork.api.SlotEnchantment;
import so.alaz.glintwork.api.StoredEnchantment;
import so.alaz.glintwork.api.StoredEnchantments;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.command.Reports;
import so.alaz.glintwork.command.Reports.Standing;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.MemoryItem;
import so.alaz.glintwork.item.Presentation;
import so.alaz.glintwork.item.StoredEnchant;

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
    private ItemData data;
    private ItemAccess access;
    private GlintworkService service;

    @BeforeEach
    void setUp() throws Exception {
        CeAliases aliases = CeAliases.load();
        Path crazy = Files.createDirectory(folder.resolve("crazyenchantments"));
        data = new ItemData(new CeItemFormat(aliases, () -> false, CeLore.load(aliases, crazy, failure -> { })));
        access = new ItemAccess(data, mock(Presentation.class));
        service = service(new Threads(() -> true, entity -> owned.get()));
    }

    private GlintworkService service(Threads threads) {
        return new GlintworkService("1.2.3", access, registry::get, id -> {
            rendered.add("name " + id);
            return Component.text("Name of " + id);
        }, id -> {
            rendered.add("description " + id);
            return Component.text("What " + id + " does");
        }, standby::get, (holder, id) -> holder instanceof Player && denied.contains(id), mobs::get,
            GlintworkServiceTest::natural, threads);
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

    /** An item of {@code material} whose Glintwork data holds {@code enchants}. */
    private MemoryItem item(Material material, Map<String, Integer> enchants) {
        MemoryItem item = new MemoryItem(material, 1, new MemoryData());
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
    }

    @Test
    void everyMethodThrowsOnceTheServiceIsClosed() {
        Player player = wearing(Player.class, Map.of());
        MemoryItem item = sword("viper", 1);

        service.close();

        List<Runnable> calls = List.of(service::version, service::standby, () -> service.stored(item),
            () -> service.active(player), () -> service.enchantment("viper"), service::enchantments);
        for (Runnable call : calls) {
            assertThatThrownBy(call::run).isInstanceOf(IllegalStateException.class)
                .hasMessage("Glintwork is disabled");
        }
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
}
