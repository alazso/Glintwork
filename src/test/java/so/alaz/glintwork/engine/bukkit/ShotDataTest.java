package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.engine.ProjectileTurns;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class ShotDataTest {

    private static final NamespacedKey SHOT = new NamespacedKey("glintwork", "shot");
    private static final NamespacedKey INFO = new NamespacedKey("glintwork", "shot_info");

    private final EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition("venom"),
        definition("sniper")));
    private final List<StoredEnchant> bow = StoredEnchant.of(ItemState.EMPTY.with("venom", 3).with("sniper", 2),
        registry);
    private final UUID lead = UUID.nameUUIDFromBytes("lead".getBytes(StandardCharsets.UTF_8));
    private final UUID side = UUID.nameUUIDFromBytes("side".getBytes(StandardCharsets.UTF_8));

    private static EnchantmentDefinition definition(String id) {
        return new EnchantmentDefinition(id, true, 5, Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(),
            List.of(), null);
    }

    /** An arrow with the id {@code id} and an empty persistent data container. */
    private static Arrow arrow(UUID id) {
        Arrow arrow = mock(Arrow.class);
        CopiedData data = new CopiedData();
        when(arrow.getUniqueId()).thenReturn(id);
        when(arrow.getPersistentDataContainer()).thenReturn(data);
        return arrow;
    }

    private static CopiedData data(Arrow arrow) {
        return (CopiedData) arrow.getPersistentDataContainer();
    }

    private static CopiedData info(Arrow arrow) {
        return (CopiedData) data(arrow).raw(INFO);
    }

    @Test
    void theRecordOfASideArrowRoundTrips() {
        Arrow arrow = arrow(side);
        Shot shot = new Shot(lead, side, true, false, "minecraft:crossbow");

        ShotData.write(arrow, bow, shot, EquipmentSlot.OFF_HAND);
        ShotData.Captured read = ShotData.read(arrow, registry);

        assertThat(read.enchants()).extracting(StoredEnchant::id, StoredEnchant::level)
            .containsExactlyInAnyOrder(tuple("venom", 3), tuple("sniper", 2));
        assertThat(read.enchants()).allMatch(StoredEnchant::active);
        assertThat(read.shot()).isEqualTo(shot);
        assertThat(read.hand()).isEqualTo(EquipmentSlot.OFF_HAND);
        assertThat(read.landed()).isFalse();
        assertThat(ShotData.has(arrow)).isTrue();
        assertThat(info(arrow).raw(new NamespacedKey("glintwork", "id"))).isEqualTo(lead.toString());
        assertThat(info(arrow).raw(new NamespacedKey("glintwork", "launcher"))).isEqualTo("minecraft:crossbow");
        assertThat(info(arrow).raw(new NamespacedKey("glintwork", "hand"))).isEqualTo("off_hand");
        PersistentDataContainer levels = data(arrow).get(SHOT, PersistentDataType.TAG_CONTAINER);
        assertThat(levels.get(new NamespacedKey("glintwork", "venom"), PersistentDataType.INTEGER)).isEqualTo(3);
    }

    @Test
    void theMadeMarkAndTheMainHandRoundTrip() {
        Arrow arrow = arrow(side);
        Shot shot = new Shot(lead, side, true, true, "minecraft:bow");

        ShotData.write(arrow, bow, shot, EquipmentSlot.HAND);

        ShotData.Captured read = ShotData.read(arrow, registry);
        assertThat(read.shot().made()).isTrue();
        assertThat(read.hand()).isEqualTo(EquipmentSlot.HAND);
    }

    @Test
    void nothingIsWrittenForALauncherWithoutEnchantments() {
        Arrow arrow = arrow(lead);

        ShotData.write(arrow, List.of(), new Shot(lead, lead, false, false, "minecraft:bow"), EquipmentSlot.HAND);

        assertThat(data(arrow).isEmpty()).isTrue();
        assertThat(ShotData.has(arrow)).isFalse();
    }

    @Test
    void aProjectileWithoutARecordCarriesNothingAndLeadsItsOwnShot() {
        Arrow arrow = arrow(lead);

        ShotData.Captured read = ShotData.read(arrow, registry);

        assertThat(read.enchants()).isEmpty();
        assertThat(read.shot()).isEqualTo(new Shot(lead, lead, false, false, null));
        assertThat(read.hand()).isNull();
        assertThat(read.landed()).isFalse();
    }

    /** A record as builds before shot ids wrote it: the levels alone. */
    private static Arrow olderRecord(UUID id) {
        Arrow arrow = arrow(id);
        PersistentDataContainer levels = new CopiedData();
        levels.set(new NamespacedKey("glintwork", "venom"), PersistentDataType.INTEGER, 2);
        levels.set(new NamespacedKey("glintwork", "broken"), PersistentDataType.INTEGER, 0);
        data(arrow).set(SHOT, PersistentDataType.TAG_CONTAINER, levels);
        return arrow;
    }

    @Test
    void aRecordWithoutShotInfoReadsAsTheLeadOfItsOwnShotWithNoLauncherOrHand() {
        Arrow arrow = olderRecord(lead);

        ShotData.Captured read = ShotData.read(arrow, registry);

        assertThat(read.enchants()).extracting(StoredEnchant::id).containsExactly("venom");
        assertThat(read.shot()).isEqualTo(new Shot(lead, lead, false, false, null));
        assertThat(read.hand()).isNull();
        assertThat(read.landed()).isFalse();
    }

    @Test
    void markLandedOnARecordWithoutShotInfoCreatesItAndReadsBackAsLanded() {
        Arrow arrow = olderRecord(lead);

        assertThat(ShotData.markLanded(arrow)).isTrue();
        assertThat(ShotData.markLanded(arrow)).isFalse();

        ShotData.Captured read = ShotData.read(arrow, registry);
        assertThat(read.landed()).isTrue();
        assertThat(read.shot()).isEqualTo(new Shot(lead, lead, false, false, null));
        assertThat(read.enchants()).extracting(StoredEnchant::id).containsExactly("venom");
        assertThat(info(arrow).getKeys()).containsExactly(new NamespacedKey("glintwork", "landed"));
    }

    @Test
    void markLandedKeepsTheShotAndTheTurns() {
        Trident trident = mock(Trident.class);
        CopiedData data = new CopiedData();
        when(trident.getUniqueId()).thenReturn(lead);
        when(trident.getPersistentDataContainer()).thenReturn(data);
        Shot shot = new Shot(lead, lead, false, false, "minecraft:trident");
        ShotData.write(trident, bow, shot, EquipmentSlot.OFF_HAND);
        assertThat(ShotData.turns(trident).take("shot:boom#0#projectile_hit")).isTrue();

        ShotData.markLanded(trident);

        ShotData.Captured read = ShotData.read(trident, registry);
        assertThat(read.landed()).isTrue();
        assertThat(read.shot()).isEqualTo(shot);
        assertThat(read.hand()).isEqualTo(EquipmentSlot.OFF_HAND);
        assertThat(ShotData.turns(trident).take("shot:boom#0#projectile_hit")).isFalse();
    }

    @Test
    void aTurnIsTakenOnceAndGivenBackThroughTheTurnsList() {
        Arrow arrow = arrow(lead);
        ShotData.write(arrow, bow, new Shot(lead, lead, false, false, "minecraft:bow"), EquipmentSlot.HAND);
        NamespacedKey turns = new NamespacedKey("glintwork", "turns");

        assertThat(ShotData.turns(arrow).take("shot:boom#0#projectile_hit")).isTrue();
        assertThat(ShotData.turns(arrow).take("shot:boom#0#projectile_hit")).isFalse();
        assertThat(ShotData.turns(arrow).take("projectile:venom#0#projectile_hit")).isTrue();
        assertThat(info(arrow).raw(turns))
            .isEqualTo(List.of("shot:boom#0#projectile_hit", "projectile:venom#0#projectile_hit"));

        ShotData.turns(arrow).giveBack("shot:boom#0#projectile_hit");
        ShotData.turns(arrow).giveBack("shot:never#0#projectile_hit");

        assertThat(info(arrow).raw(turns)).isEqualTo(List.of("projectile:venom#0#projectile_hit"));
        assertThat(ShotData.turns(arrow).take("shot:boom#0#projectile_hit")).isTrue();
        assertThat(ShotData.read(arrow, registry).shot().launcher()).isEqualTo("minecraft:bow");
    }

    @Test
    void theTurnsAskTheServerWhetherTheCallingThreadOwnsTheProjectile() {
        Arrow arrow = arrow(lead);
        ProjectileTurns turns = ShotData.turns(arrow);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(arrow)).thenReturn(true, false);

            assertThat(turns.owned()).isTrue();
            assertThat(turns.owned()).isFalse();
        }
    }

    @Test
    void aTurnOnARecordWithoutShotInfoIsKept() {
        Arrow arrow = olderRecord(lead);

        assertThat(ShotData.turns(arrow).take("shot:boom#0#projectile_hit")).isTrue();

        assertThat(ShotData.turns(arrow).take("shot:boom#0#projectile_hit")).isFalse();
        assertThat(ShotData.read(arrow, registry).shot()).isEqualTo(new Shot(lead, lead, false, false, null));
    }

    @Test
    void aMalformedShotIdOrHandReadsAsTheProjectilesOwnShotWithNoHand() {
        Arrow arrow = arrow(side);
        ShotData.write(arrow, bow, new Shot(lead, side, true, false, "minecraft:bow"), EquipmentSlot.HAND);
        CopiedData info = info(arrow);
        info.set(new NamespacedKey("glintwork", "id"), PersistentDataType.STRING, "not an id");
        info.set(new NamespacedKey("glintwork", "hand"), PersistentDataType.STRING, "feet");
        data(arrow).set(INFO, PersistentDataType.TAG_CONTAINER, info);

        ShotData.Captured read = ShotData.read(arrow, registry);

        assertThat(read.shot().id()).isEqualTo(side);
        assertThat(read.shot().extra()).isTrue();
        assertThat(read.hand()).isNull();
    }

    @Test
    void aNewRecordReplacesAnOlderOne() {
        Arrow arrow = arrow(side);
        ShotData.write(arrow, bow, new Shot(lead, side, true, false, "minecraft:crossbow"), EquipmentSlot.HAND);
        ShotData.markLanded(arrow);

        List<StoredEnchant> other = StoredEnchant.of(ItemState.EMPTY.with("sniper", 1), registry);
        ShotData.write(arrow, other, new Shot(side, side, false, false, "minecraft:bow"), EquipmentSlot.OFF_HAND);

        ShotData.Captured read = ShotData.read(arrow, registry);
        assertThat(read.enchants()).extracting(StoredEnchant::id).containsExactly("sniper");
        assertThat(read.shot()).isEqualTo(new Shot(side, side, false, false, "minecraft:bow"));
        assertThat(read.landed()).isFalse();
    }

    @Test
    void anExtraArrowAnEnchantmentMadeFollowsTheRecordOfItsArrowAndIsMarkedMade() {
        UUID extraId = UUID.nameUUIDFromBytes("extra".getBytes(StandardCharsets.UTF_8));
        Arrow arrow = arrow(side);
        ShotData.write(arrow, bow, new Shot(lead, side, true, false, "minecraft:crossbow"), EquipmentSlot.OFF_HAND);
        assertThat(ShotData.turns(arrow).take("shot:boom#0#projectile_launch")).isTrue();
        ShotData.markLanded(arrow);
        Arrow extra = arrow(extraId);

        Extras.follow(arrow, extra);

        ShotData.Captured read = ShotData.read(extra, registry);
        assertThat(read.enchants()).extracting(StoredEnchant::id, StoredEnchant::level)
            .containsExactlyInAnyOrder(tuple("venom", 3), tuple("sniper", 2));
        assertThat(read.shot()).isEqualTo(new Shot(lead, extraId, true, true, "minecraft:crossbow"));
        assertThat(read.hand()).isEqualTo(EquipmentSlot.OFF_HAND);
        assertThat(read.landed()).isFalse();
        assertThat(info(extra).raw(new NamespacedKey("glintwork", "turns"))).isNull();
        assertThat(ShotData.made(extra)).isTrue();
        assertThat(ShotData.made(arrow)).isFalse();
        assertThat(ShotData.read(arrow, registry).landed()).isTrue();
    }

    @Test
    void anExtraOfAnOlderRecordLeadsWithTheIdOfItsArrowAndNamesNoLauncherOrHand() {
        Arrow arrow = olderRecord(lead);
        Arrow extra = arrow(side);

        Extras.follow(arrow, extra);

        ShotData.Captured read = ShotData.read(extra, registry);
        assertThat(read.shot()).isEqualTo(new Shot(lead, side, true, true, null));
        assertThat(read.hand()).isNull();
        assertThat(read.enchants()).extracting(StoredEnchant::id).containsExactly("venom");
        assertThat(ShotData.made(extra)).isTrue();
    }

    @Test
    void nothingFollowsAnArrowWithoutEnchantments() {
        Arrow extra = arrow(side);

        Extras.follow(arrow(lead), extra);

        assertThat(data(extra).isEmpty()).isTrue();
        assertThat(ShotData.made(extra)).isFalse();
        assertThat(ShotData.has(extra)).isFalse();
    }

    @Test
    void anEnchantmentNoFileDefinesIsReadAsMissing() {
        Arrow arrow = arrow(lead);
        ShotData.write(arrow, bow, new Shot(lead, lead, false, false, "minecraft:bow"), EquipmentSlot.HAND);

        ShotData.Captured read = ShotData.read(arrow, EnchantmentRegistry.of(List.of(definition("sniper"))));

        assertThat(read.enchants()).filteredOn(stored -> !stored.active()).extracting(StoredEnchant::id)
            .containsExactly("venom");
    }
}
