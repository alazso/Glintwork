package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.Verdict.Reason;
import so.alaz.taffy.config.StrictYaml;

class HeldPlanTest {

    static final String SWORD = "iron_sword";
    static final Applicant PLAYER = Applicant.of("Alex", permission -> false);
    /** Holds every enchantment permission but that of viper. */
    static final Applicant KAI = Applicant.of("Kai",
        permission -> permission.startsWith(Eligibility.ENCHANT) && !permission.equals(Eligibility.ENCHANT + "viper"));

    /**
     * What {@link HeldPlan#onItem} gives for each reason: with books.upgrade on below the highest level, on at it,
     * off below it, and off at it.
     */
    private static final Map<Reason, List<HeldMark>> ON_ITEM = new EnumMap<>(Map.of(
        Reason.NONE, List.of(HeldMark.RAISE, HeldMark.HIGHEST, HeldMark.NO_RAISE, HeldMark.NO_RAISE),
        Reason.UNKNOWN, List.of(HeldMark.UNKNOWN, HeldMark.UNKNOWN, HeldMark.UNKNOWN, HeldMark.UNKNOWN),
        Reason.DISABLED, List.of(HeldMark.DISABLED, HeldMark.DISABLED, HeldMark.DISABLED, HeldMark.DISABLED),
        Reason.ITEM, List.of(HeldMark.STUCK_ITEM, HeldMark.STUCK_ITEM, HeldMark.STUCK_ITEM, HeldMark.STUCK_ITEM),
        Reason.CONFLICT, List.of(HeldMark.STUCK_CONFLICT, HeldMark.HIGHEST, HeldMark.NO_RAISE, HeldMark.NO_RAISE),
        Reason.LEVEL, List.of(HeldMark.HIGHEST, HeldMark.HIGHEST, HeldMark.NO_RAISE, HeldMark.NO_RAISE),
        Reason.LIMIT, List.of(HeldMark.HIGHEST, HeldMark.HIGHEST, HeldMark.NO_RAISE, HeldMark.NO_RAISE),
        Reason.PERMISSION, List.of(HeldMark.STUCK_PERMISSION, HeldMark.HIGHEST, HeldMark.NO_RAISE,
            HeldMark.NO_RAISE)));
    /** What {@link HeldPlan#notOnItem} gives for each reason. */
    private static final Map<Reason, HeldMark> OFF_ITEM = new EnumMap<>(Map.of(Reason.NONE, HeldMark.READY,
        Reason.LIMIT, HeldMark.FULL, Reason.PERMISSION, HeldMark.DENIED, Reason.CONFLICT, HeldMark.CONFLICT,
        Reason.ITEM, HeldMark.NO_FIT, Reason.UNKNOWN, HeldMark.NO_FIT, Reason.DISABLED, HeldMark.NO_FIT,
        Reason.LEVEL, HeldMark.NO_FIT));

    private EnchantSettings settings = new EnchantSettings(3, 10, false, false, false);
    private EnchantmentRegistry registry;
    private Eligibility eligibility;
    private List<EnchantmentDefinition> enabled;

    /** Item groups for swords and bows. */
    static ItemGroups groups() throws Exception {
        return ItemGroups.read(StrictYaml.parse("""
            groups:
              sword: {materials: [iron_sword]}
              bow: {materials: [bow]}
            """, "groups.yml"), "groups.yml", InfoFixtures.MATERIALS);
    }

    /**
     * Viper, wither, glow and off for swords, venom for bows. Wither conflicts with viper, off with glow and venom
     * with viper, each written in one file. Off is switched off.
     */
    static EnchantmentRegistry registry() {
        return EnchantmentRegistry.of(List.of(
            InfoFixtures.definition("viper", true, 3, Set.of("sword"), Set.of("common"), Set.of(), List.of()),
            InfoFixtures.definition("wither", true, 3, Set.of("sword"), Set.of("rare"), Set.of("viper"), List.of()),
            InfoFixtures.definition("glow", true, 2, Set.of("sword"), Set.of(), Set.of(), List.of()),
            InfoFixtures.definition("off", false, 3, Set.of("sword"), Set.of(), Set.of("glow"), List.of()),
            InfoFixtures.definition("venom", true, 5, Set.of("bow"), Set.of(), Set.of("viper"), List.of())));
    }

    /** A state that holds each id at the level after it, such as {@code state("viper", 1, "glow", 2)}. */
    static ItemState state(Object... levels) {
        ItemState state = ItemState.EMPTY;
        for (int index = 0; index < levels.length; index += 2) {
            state = state.with((String) levels[index], (Integer) levels[index + 1]);
        }
        return state;
    }

    /** One item of {@code material} that Glintwork may write, with no vanilla enchantment. */
    static BlacksmithPlan.Piece piece(String material, ItemState state) {
        return new BlacksmithPlan.Piece(null, false, true, state, material, 0, 1, false);
    }

    static BlacksmithPlan.Piece sword(Object... levels) {
        return piece(SWORD, state(levels));
    }

    @BeforeEach
    void setUp() throws Exception {
        ItemGroups groups = groups();
        registry = registry();
        eligibility = new Eligibility(() -> registry, () -> groups, () -> settings, line -> { });
        enabled = InfoIndex.of(groups, registry).enabled();
    }

    private HeldPlan plan(BlacksmithPlan.Piece piece) {
        return plan(piece, PLAYER, true);
    }

    private HeldPlan plan(BlacksmithPlan.Piece piece, Applicant applicant, boolean upgrade) {
        return HeldPlan.of(piece, enabled, registry, eligibility, applicant, upgrade);
    }

    private static Map<String, HeldMark> marks(HeldPlan plan) {
        Map<String, HeldMark> marks = new LinkedHashMap<>();
        plan.entries().forEach(entry -> marks.put(entry.id(), entry.mark()));
        return marks;
    }

    private static HeldEntry pick(HeldPlan plan, String id) {
        return plan.entries().stream().filter(entry -> entry.id().equals(id)).findFirst().orElseThrow();
    }

    /** Every item the tests of the plan read, in each kind a hand can hold. */
    private List<BlacksmithPlan.Piece> fixture() {
        List<BlacksmithPlan.Piece> pieces = new ArrayList<>(List.of(sword(), sword("viper", 1), sword("viper", 3),
            sword("glow", 4), sword("wither", 1), sword("viper", 1, "wither", 1), sword("off", 1), sword("gone", 2),
            sword("venom", 1), sword("venom", 5), piece(SWORD, state("viper", 1).withSlots(-2)),
            piece(SWORD, ItemState.EMPTY.withSlots(-3)), piece("dirt", ItemState.EMPTY), piece("dirt",
                state("viper", 1)), new BlacksmithPlan.Piece(null, false, true, ItemState.EMPTY, "enchanted_book", 1,
                1, false), piece("bow", state("viper", 2))));
        pieces.add(null);
        pieces.add(new BlacksmithPlan.Piece(Book.sure("viper", 1), false, true, ItemState.EMPTY, "enchanted_book",
            0, 1, false));
        pieces.add(new BlacksmithPlan.Piece(null, true, true, ItemState.EMPTY, "sugar", 0, 1, false));
        pieces.add(new BlacksmithPlan.Piece(null, false, false, ItemState.EMPTY, SWORD, 0, 1, false));
        pieces.add(new BlacksmithPlan.Piece(null, false, true, state("viper", 1), SWORD, 0, 2, false));
        return pieces;
    }

    @Test
    void eachReasonGivesItsMarkOnTheItem() {
        for (Reason reason : Reason.values()) {
            assertThat(ON_ITEM).as(reason.name()).containsKey(reason);
            List<HeldMark> marks = ON_ITEM.get(reason);

            assertThat(List.of(HeldPlan.onItem(reason, true, false), HeldPlan.onItem(reason, true, true),
                HeldPlan.onItem(reason, false, false), HeldPlan.onItem(reason, false, true)))
                .as(reason.name()).isEqualTo(marks);
            assertThat(marks).allSatisfy(mark -> assertThat(mark.part()).isEqualTo(HeldPart.ON_ITEM));
        }
    }

    @Test
    void eachReasonGivesItsMarkOffTheItem() {
        for (Reason reason : Reason.values()) {
            assertThat(OFF_ITEM).as(reason.name()).containsKey(reason);

            assertThat(HeldPlan.notOnItem(reason)).as(reason.name()).isEqualTo(OFF_ITEM.get(reason));
            assertThat(HeldPlan.notOnItem(reason).part()).isNotEqualTo(HeldPart.ON_ITEM);
        }
    }

    @Test
    void eachMarkIsInItsPartWithItsKey() {
        Map<HeldMark, String> keys = new EnumMap<>(HeldMark.class);
        keys.put(HeldMark.RAISE, "raise");
        keys.put(HeldMark.STUCK_CONFLICT, "stuck-conflict");
        keys.put(HeldMark.STUCK_ITEM, "stuck-item");
        keys.put(HeldMark.STUCK_PERMISSION, "stuck-permission");
        keys.put(HeldMark.NO_RAISE, "no-raise");
        keys.put(HeldMark.HIGHEST, "highest");
        keys.put(HeldMark.DISABLED, "disabled");
        keys.put(HeldMark.UNKNOWN, "unknown");
        keys.put(HeldMark.READY, "ready");
        keys.put(HeldMark.FULL, "full");
        keys.put(HeldMark.DENIED, "denied");
        keys.put(HeldMark.CONFLICT, "conflict");
        keys.put(HeldMark.NO_FIT, "no-fit");

        assertThat(keys).hasSize(HeldMark.values().length);
        keys.forEach((mark, id) -> assertThat(mark.key()).isEqualTo("gui.info.held.line." + id));
        assertThat(List.of(HeldMark.values())).filteredOn(HeldMark::inactive)
            .containsExactly(HeldMark.DISABLED, HeldMark.UNKNOWN);
        assertThat(List.of(HeldMark.values())).extracting(HeldMark::part).containsExactly(HeldPart.ON_ITEM,
            HeldPart.ON_ITEM, HeldPart.ON_ITEM, HeldPart.ON_ITEM, HeldPart.ON_ITEM, HeldPart.ON_ITEM, HeldPart.ON_ITEM,
            HeldPart.ON_ITEM, HeldPart.FITS, HeldPart.FITS, HeldPart.FITS, HeldPart.CONFLICTS, HeldPart.NO_FIT);
        assertThat(List.of(HeldPart.values())).extracting(HeldPart::id)
            .containsExactly("on-item", "fits", "conflicts", "no-fit");
    }

    @Test
    void theReasonsTheMappingNeverGetsAreNeverGiven() {
        for (boolean permission : List.of(false, true)) {
            settings = new EnchantSettings(3, 10, false, permission, false);
            for (BlacksmithPlan.Piece piece : fixture()) {
                if (piece == null) {
                    continue;
                }
                ItemState held = piece.state();
                held.enchants().forEach((id, level) -> {
                    Reason reason = eligibility.check(new Eligibility.Request(id, level + 1, held, piece.material(),
                        piece.vanilla(), KAI)).reason();
                    assertThat(reason).as(id + " on " + held).isNotEqualTo(Reason.LIMIT);
                    if (registry.find(id).map(definition -> level < definition.maxLevel()).orElse(false)) {
                        assertThat(reason).as(id + " on " + held).isNotEqualTo(Reason.LEVEL);
                    }
                });
                for (EnchantmentDefinition definition : enabled) {
                    if (held.level(definition.id()) == 0) {
                        assertThat(eligibility.check(new Eligibility.Request(definition.id(), 1, held,
                            piece.material(), piece.vanilla(), KAI)).reason()).as(definition.id() + " on " + held)
                            .isNotIn(Reason.UNKNOWN, Reason.DISABLED, Reason.LEVEL);
                    }
                }
            }
        }
    }

    @Test
    void aPlainSwordListsWhatFitsAndWhatDoesNot() {
        HeldPlan plan = plan(sword());

        assertThat(plan.status()).isEqualTo(HeldPlan.Status.READY);
        assertThat(plan.browsable()).isTrue();
        assertThat(marks(plan)).containsOnly(entry("viper", HeldMark.READY), entry("wither", HeldMark.READY),
            entry("glow", HeldMark.READY), entry("venom", HeldMark.NO_FIT));
        assertThat(plan.entries()).allSatisfy(entry -> {
            assertThat(entry.level()).isZero();
            assertThat(entry.other()).isNull();
            assertThat(entry.definition()).isEqualTo(registry.find(entry.id()).orElseThrow());
        });
    }

    @Test
    void aHeldEnchantmentBelowItsHighestCanRise() {
        HeldEntry viper = pick(plan(sword("viper", 1)), "viper");

        assertThat(viper.mark()).isEqualTo(HeldMark.RAISE);
        assertThat(viper.level()).isEqualTo(1);
        assertThat(viper.definition()).isEqualTo(registry.find("viper").orElseThrow());
        assertThat(pick(plan(sword("viper", 2)), "viper").mark()).isEqualTo(HeldMark.RAISE);
    }

    @Test
    void atItsHighestItGoesNoHigher() {
        HeldEntry viper = pick(plan(sword("viper", 3)), "viper");

        assertThat(viper.mark()).isEqualTo(HeldMark.HIGHEST);
        assertThat(viper.level()).isEqualTo(3);
    }

    @Test
    void aLevelAboveALoweredHighestGoesNoHigher() {
        HeldEntry glow = pick(plan(sword("glow", 4)), "glow");

        assertThat(glow.mark()).isEqualTo(HeldMark.HIGHEST);
        assertThat(glow.level()).isEqualTo(4);
        assertThat(pick(plan(sword("glow", Integer.MAX_VALUE)), "glow").mark()).isEqualTo(HeldMark.HIGHEST);
    }

    @Test
    void whileBooksDoNotUpgradeAHeldEnchantmentIsNotRaised() {
        assertThat(pick(plan(sword("viper", 1), PLAYER, false), "viper").mark()).isEqualTo(HeldMark.NO_RAISE);
        assertThat(pick(plan(sword("viper", 3), PLAYER, false), "viper").mark()).isEqualTo(HeldMark.NO_RAISE);
        assertThat(pick(plan(sword("glow", 4), PLAYER, false), "glow").mark()).isEqualTo(HeldMark.NO_RAISE);
        assertThat(pick(plan(sword("viper", 1), PLAYER, false), "glow").mark()).isEqualTo(HeldMark.READY);
    }

    @Test
    void aConflictNamesTheEnchantmentInTheWayInEitherDirection() {
        HeldEntry wither = pick(plan(sword("viper", 1)), "wither");
        HeldEntry viper = pick(plan(sword("wither", 2)), "viper");

        assertThat(wither.mark()).isEqualTo(HeldMark.CONFLICT);
        assertThat(wither.other()).isEqualTo("viper");
        assertThat(wither.mark().part()).isEqualTo(HeldPart.CONFLICTS);
        assertThat(viper.mark()).isEqualTo(HeldMark.CONFLICT);
        assertThat(viper.other()).isEqualTo("wither");
        assertThat(viper.level()).isZero();
    }

    @Test
    void aHeldEnchantmentThatConflictsWithAnotherCannotRiseAndNamesIt() {
        HeldPlan pair = plan(sword("viper", 1, "wither", 2));

        assertThat(pick(pair, "viper").mark()).isEqualTo(HeldMark.STUCK_CONFLICT);
        assertThat(pick(pair, "viper").other()).isEqualTo("wither");
        assertThat(pick(pair, "wither").mark()).isEqualTo(HeldMark.STUCK_CONFLICT);
        assertThat(pick(pair, "wither").other()).isEqualTo("viper");
        HeldEntry highest = pick(plan(sword("viper", 3, "wither", 1)), "viper");
        assertThat(highest.mark()).isEqualTo(HeldMark.HIGHEST);
        assertThat(highest.other()).isNull();
    }

    @Test
    void aHeldEnchantmentThatNoLongerFitsIsStuckWhateverTheUpgradeSetting() {
        for (boolean upgrade : List.of(true, false)) {
            for (int level : List.of(1, 5)) {
                HeldEntry venom = pick(plan(sword("venom", level), KAI, upgrade), "venom");

                assertThat(venom.mark()).as("upgrade " + upgrade + ", level " + level).isEqualTo(HeldMark.STUCK_ITEM);
                assertThat(venom.other()).isNull();
            }
        }
        settings = new EnchantSettings(3, 10, false, true, false);
        assertThat(pick(plan(piece("bow", state("viper", 2)), PLAYER, true), "viper").mark())
            .isEqualTo(HeldMark.STUCK_ITEM);
    }

    @Test
    void aFullItemKeepsItsFittingEnchantmentsAsFullAndStillRaisesItsOwn() {
        HeldPlan plan = plan(piece(SWORD, state("viper", 1).withSlots(-2)));

        assertThat(plan.limit()).isEqualTo(1);
        assertThat(plan.used()).isEqualTo(1);
        assertThat(plan.free()).isZero();
        assertThat(marks(plan)).containsOnly(entry("viper", HeldMark.RAISE), entry("wither", HeldMark.CONFLICT),
            entry("glow", HeldMark.FULL), entry("venom", HeldMark.NO_FIT));
    }

    @Test
    void withRequirePermissionAMissingPermissionIsDeniedOrStuck() {
        settings = new EnchantSettings(3, 10, false, true, false);

        assertThat(marks(plan(sword(), KAI, true))).containsOnly(entry("viper", HeldMark.DENIED),
            entry("wither", HeldMark.READY), entry("glow", HeldMark.READY), entry("venom", HeldMark.NO_FIT));
        assertThat(pick(plan(sword("viper", 1), KAI, true), "viper").mark()).isEqualTo(HeldMark.STUCK_PERMISSION);
        assertThat(pick(plan(sword("viper", 1), KAI, false), "viper").mark()).isEqualTo(HeldMark.NO_RAISE);
        assertThat(pick(plan(sword("viper", 3), KAI, true), "viper").mark()).isEqualTo(HeldMark.HIGHEST);
        settings = new EnchantSettings(3, 10, false, false, false);
        assertThat(pick(plan(sword(), KAI, true), "viper").mark()).isEqualTo(HeldMark.READY);
    }

    @Test
    void aSwitchedOffEnchantmentOnTheItemTakesAPlaceAndStillBlocks() {
        HeldPlan plan = plan(sword("off", 1));
        HeldEntry off = pick(plan, "off");

        assertThat(off.mark()).isEqualTo(HeldMark.DISABLED);
        assertThat(off.mark().inactive()).isTrue();
        assertThat(off.definition()).isEqualTo(registry.find("off").orElseThrow());
        assertThat(plan.used()).isEqualTo(1);
        assertThat(plan.free()).isEqualTo(2);
        assertThat(pick(plan, "glow").mark()).isEqualTo(HeldMark.CONFLICT);
        assertThat(pick(plan, "glow").other()).isEqualTo("off");
        assertThat(pick(plan(sword("off", 1), PLAYER, false), "off").mark()).isEqualTo(HeldMark.DISABLED);
    }

    @Test
    void aSwitchedOffOneNotOnTheItemIsNotListed() {
        assertThat(marks(plan(sword()))).doesNotContainKey("off");
        assertThat(marks(plan(sword("viper", 1)))).doesNotContainKey("off");
    }

    @Test
    void anUnknownEnchantmentOnTheItemTakesAPlaceAndBlocksNothing() {
        HeldPlan plan = plan(sword("gone", 2));
        HeldEntry gone = pick(plan, "gone");

        assertThat(gone.mark()).isEqualTo(HeldMark.UNKNOWN);
        assertThat(gone.definition()).isNull();
        assertThat(gone.level()).isEqualTo(2);
        assertThat(plan.used()).isEqualTo(1);
        assertThat(marks(plan)).containsOnly(entry("gone", HeldMark.UNKNOWN), entry("viper", HeldMark.READY),
            entry("wither", HeldMark.READY), entry("glow", HeldMark.READY), entry("venom", HeldMark.NO_FIT));
        assertThat(pick(plan(sword("gone", 2), PLAYER, false), "gone").mark()).isEqualTo(HeldMark.UNKNOWN);
    }

    @Test
    void anEnchantmentThatDoesNotFitAndConflictsDoesNotFit() {
        HeldEntry venom = pick(plan(sword("viper", 1)), "venom");

        assertThat(venom.mark()).isEqualTo(HeldMark.NO_FIT);
        assertThat(venom.other()).isNull();
        assertThat(registry.conflict("venom", "viper")).isTrue();
    }

    @Test
    void thePlacesAreThoseOfTheLimitCommand() {
        settings = new EnchantSettings(3, 10, true, false, false);
        Applicant granted = Applicant.of("Kai", permission -> false, () -> List.of("glintwork.player.info",
            "glintwork.LIMIT.12", "glintwork.base-limit.4", "glintwork.limit.many"));
        for (int slots : List.of(2, -1)) {
            ItemState state = state("viper", 1, "gone", 1).withSlots(slots);
            BlacksmithPlan.Piece piece = new BlacksmithPlan.Piece(null, false, true, state, SWORD, 2, 1, false);
            SlotLimit expected = eligibility.slots(state, granted);
            int used = eligibility.used(state, 2);

            HeldPlan plan = plan(piece, granted, true);

            assertThat(plan.slots()).isEqualTo(expected);
            assertThat(plan.slots().maximum()).isEqualTo(12);
            assertThat(plan.slots().base()).isEqualTo(4);
            assertThat(plan.slots().value()).isEqualTo(slots);
            assertThat(plan.used()).isEqualTo(used).isEqualTo(4);
            assertThat(plan.limit()).isEqualTo(expected.limit()).isEqualTo(4 + slots);
            assertThat(plan.free()).isEqualTo(expected.free(used));
            assertThat(plan.vanilla()).isEqualTo(2);
        }
        settings = new EnchantSettings(3, 10, false, false, false);
        HeldPlan off = plan(new BlacksmithPlan.Piece(null, false, true, state("viper", 1), SWORD, 2, 1, false));
        assertThat(off.vanilla()).isZero();
        assertThat(off.used()).isEqualTo(1);
    }

    @Test
    void theGrantedPermissionsAreReadOncePerPlan() {
        AtomicInteger reads = new AtomicInteger();
        Applicant counted = Applicant.of("Kai", permission -> false, () -> {
            reads.incrementAndGet();
            return List.of("glintwork.limit.4");
        });

        HeldPlan plan = plan(sword("viper", 1), counted, true);

        assertThat(plan.limit()).isEqualTo(3);
        assertThat(plan.count(HeldMark.READY)).isEqualTo(1);
        assertThat(reads).hasValue(1);
    }

    @Test
    void theViewerOfAPlanListsOnlyItsLimitPermissionsReadOnce() {
        AtomicInteger reads = new AtomicInteger();
        Applicant kai = Applicant.of("Kai", permission -> permission.equals("glintwork.player.info"), () -> {
            reads.incrementAndGet();
            return List.of("glintwork.player.info", "glintwork.LIMIT.12", "essentials.fly", "glintwork.base-limit.5",
                "glintwork.limit.many", "glintwork.base-limit.1001");
        });

        Applicant viewer = HeldPlan.once(kai);

        assertThat(reads).hasValue(0);
        assertThat(viewer.granted()).containsExactly("glintwork.LIMIT.12", "glintwork.base-limit.5");
        assertThat(viewer.granted()).containsExactly("glintwork.LIMIT.12", "glintwork.base-limit.5");
        assertThat(reads).hasValue(1);
        assertThat(viewer.name()).isEqualTo("Kai");
        assertThat(viewer.has("glintwork.player.info")).isTrue();
        assertThat(viewer.has("essentials.fly")).isFalse();
    }

    @Test
    void theGrantedPermissionsAreReadOncePerStatus() {
        AtomicInteger reads = new AtomicInteger();
        Applicant counted = Applicant.of("Kai", permission -> false, () -> {
            reads.incrementAndGet();
            return List.of();
        });

        assertThat(HeldPlan.status(sword(), enabled, eligibility, counted)).isEqualTo(HeldPlan.Status.READY);
        assertThat(reads).hasValue(1);
        reads.set(0);
        assertThat(HeldPlan.status(null, enabled, eligibility, counted)).isEqualTo(HeldPlan.Status.EMPTY);
        assertThat(HeldPlan.status(piece("dirt", ItemState.EMPTY), enabled, eligibility, counted))
            .isEqualTo(HeldPlan.Status.NOTHING);
        assertThat(reads).hasValue(0);
    }

    @Test
    void aViewerWithTheBypassSeesTheRulesABookFollows() {
        Applicant admin = Applicant.of("Sam", permission -> true);
        Applicant player = Applicant.of("Kai", permission -> permission.startsWith(Eligibility.ENCHANT));
        settings = new EnchantSettings(3, 10, false, true, false);
        for (BlacksmithPlan.Piece piece : List.of(sword("viper", 1), sword("viper", 1, "wither", 1),
            piece(SWORD, state("viper", 1).withSlots(-2)), sword("venom", 1))) {
            assertThat(admin.has(Eligibility.BYPASS)).isTrue();
            assertThat(marks(plan(piece, admin, true))).as(piece.state().toString())
                .isEqualTo(marks(plan(piece, player, true)));
        }
        assertThat(marks(plan(sword("viper", 1, "wither", 1), admin, true)))
            .containsEntry("viper", HeldMark.STUCK_CONFLICT).containsEntry("venom", HeldMark.NO_FIT);
        assertThat(marks(plan(piece(SWORD, state("viper", 1).withSlots(-2)), admin, true)))
            .containsEntry("glow", HeldMark.FULL);
    }

    @Test
    void anEmptyHandABookATokenNewerDataAndAStackHaveTheirStatus() {
        Map<HeldPlan.Status, BlacksmithPlan.Piece> hands = new LinkedHashMap<>();
        hands.put(HeldPlan.Status.TOKEN, new BlacksmithPlan.Piece(Book.sure("viper", 1), false, true,
            ItemState.EMPTY, "enchanted_book", 0, 1, false));
        hands.put(HeldPlan.Status.NEWER, new BlacksmithPlan.Piece(null, false, false, ItemState.EMPTY, SWORD, 0, 1,
            false));
        hands.put(HeldPlan.Status.STACK, new BlacksmithPlan.Piece(null, false, true, state("viper", 1), SWORD, 0, 2,
            false));

        assertThat(plan(null, PLAYER, true)).isEqualTo(new HeldPlan(HeldPlan.Status.EMPTY, null, 0, 0, List.of()));
        assertThat(plan(new BlacksmithPlan.Piece(null, true, true, ItemState.EMPTY, "sugar", 0, 1, false), PLAYER,
            true).status()).isEqualTo(HeldPlan.Status.TOKEN);
        assertThat(plan(new BlacksmithPlan.Piece(Book.sure("viper", 1), false, false, ItemState.EMPTY,
            "enchanted_book", 0, 3, false), PLAYER, true).status()).isEqualTo(HeldPlan.Status.TOKEN);
        assertThat(plan(new BlacksmithPlan.Piece(null, false, false, ItemState.EMPTY, SWORD, 0, 2, false), PLAYER,
            true).status()).isEqualTo(HeldPlan.Status.NEWER);
        hands.forEach((status, piece) -> {
            HeldPlan plan = plan(piece, PLAYER, true);

            assertThat(plan).as(status.name()).isEqualTo(new HeldPlan(status, null, 0, 0, List.of()));
            assertThat(plan.browsable()).isFalse();
            assertThat(plan.limit()).isZero();
            assertThat(plan.free()).isZero();
            assertThat(plan.shown(null, id -> id)).isEmpty();
        });
    }

    @Test
    void dirtIsNothingButDirtWithAnEnchantmentOnItIsReady() {
        HeldPlan dirt = plan(piece("dirt", ItemState.EMPTY));
        HeldPlan enchanted = plan(piece("dirt", state("viper", 1)));

        assertThat(dirt.status()).isEqualTo(HeldPlan.Status.NOTHING);
        assertThat(dirt.browsable()).isFalse();
        assertThat(dirt.entries()).allSatisfy(entry -> assertThat(entry.mark()).isEqualTo(HeldMark.NO_FIT));
        assertThat(enchanted.status()).isEqualTo(HeldPlan.Status.READY);
        assertThat(pick(enchanted, "viper").mark()).isEqualTo(HeldMark.STUCK_ITEM);
        assertThat(enchanted.count(HeldPart.ON_ITEM)).isEqualTo(1);
    }

    @Test
    void anEnchantedBookIsNothing() {
        HeldPlan plan = plan(new BlacksmithPlan.Piece(null, false, true, ItemState.EMPTY, "enchanted_book", 1, 1,
            false));

        assertThat(plan.status()).isEqualTo(HeldPlan.Status.NOTHING);
        assertThat(plan.count(HeldPart.NO_FIT)).isEqualTo(enabled.size());
    }

    @Test
    void aFullItemOrAMissingPermissionIsStillReady() {
        HeldPlan full = plan(piece(SWORD, ItemState.EMPTY.withSlots(-3)));
        settings = new EnchantSettings(3, 10, false, true, false);
        HeldPlan denied = plan(sword());

        assertThat(full.status()).isEqualTo(HeldPlan.Status.READY);
        assertThat(full.limit()).isZero();
        assertThat(full.count(HeldMark.FULL)).isEqualTo(3);
        assertThat(full.count(HeldMark.READY)).isZero();
        assertThat(denied.status()).isEqualTo(HeldPlan.Status.READY);
        assertThat(denied.count(HeldMark.DENIED)).isEqualTo(3);
        assertThat(denied.count(HeldPart.FITS)).isEqualTo(3);
        assertThat(denied.count(HeldMark.READY)).isZero();
    }

    @Test
    void theStatusAloneIsThatOfThePlan() {
        for (boolean permission : List.of(false, true)) {
            settings = new EnchantSettings(3, 10, false, permission, false);
            for (BlacksmithPlan.Piece piece : fixture()) {
                for (Applicant applicant : List.of(PLAYER, KAI)) {
                    assertThat(HeldPlan.status(piece, enabled, eligibility, applicant))
                        .as(piece == null ? "an empty hand" : piece.toString())
                        .isEqualTo(plan(piece, applicant, true).status()).isEqualTo(plan(piece, applicant, false)
                            .status());
                }
            }
        }
        assertThat(HeldPlan.status(sword(), List.of(), eligibility, PLAYER)).isEqualTo(HeldPlan.Status.NOTHING);
    }

    /** A plan of entries in no order, whose names sort otherwise than their ids, two of them equal but for case. */
    private static HeldPlan mixed() {
        return new HeldPlan(HeldPlan.Status.READY, null, 0, 0, List.of(
            new HeldEntry("eel", null, HeldMark.NO_FIT, 0, null),
            new HeldEntry("beta", null, HeldMark.READY, 0, null),
            new HeldEntry("xray", null, HeldMark.RAISE, 2, null),
            new HeldEntry("dog", null, HeldMark.CONFLICT, 0, "xray"),
            new HeldEntry("gone", null, HeldMark.UNKNOWN, 1, null),
            new HeldEntry("cat", null, HeldMark.FULL, 0, null),
            new HeldEntry("apple", null, HeldMark.HIGHEST, 3, null),
            new HeldEntry("alpha", null, HeldMark.READY, 0, null),
            new HeldEntry("zed", null, HeldMark.RAISE, 1, null)));
    }

    private static final Map<String, String> NAMES = Map.of("eel", "Eel", "beta", "beta", "xray", "Xray", "dog",
        "Dog", "gone", "Gone", "cat", "Cat", "apple", "Apple", "alpha", "Beta", "zed", "Ape");

    @Test
    void theOrderIsByPartThenMarkThenNameThenId() {
        List<String> asked = new ArrayList<>();
        Function<String, String> name = id -> {
            asked.add(id);
            return NAMES.get(id);
        };

        assertThat(mixed().shown(null, name)).extracting(HeldEntry::id)
            .containsExactly("zed", "xray", "apple", "gone", "alpha", "beta", "cat", "dog", "eel");
        assertThat(asked).hasSize(9).doesNotHaveDuplicates();
    }

    @Test
    void onePartShowsItsOwnInTheSameOrder() {
        HeldPlan plan = mixed();

        assertThat(plan.shown(HeldPart.ON_ITEM, NAMES::get)).extracting(HeldEntry::id)
            .containsExactly("zed", "xray", "apple", "gone");
        assertThat(plan.shown(HeldPart.FITS, NAMES::get)).extracting(HeldEntry::id)
            .containsExactly("alpha", "beta", "cat");
        assertThat(plan.shown(HeldPart.CONFLICTS, NAMES::get)).extracting(HeldEntry::id).containsExactly("dog");
        assertThat(plan.shown(HeldPart.NO_FIT, NAMES::get)).extracting(HeldEntry::id).containsExactly("eel");
        assertThat(new HeldPlan(HeldPlan.Status.READY, null, 0, 0, List.of()).shown(HeldPart.FITS, NAMES::get))
            .isEmpty();
    }

    @Test
    void theCountsByPartAndByMark() {
        HeldPlan plan = mixed();

        assertThat(plan.count(HeldPart.ON_ITEM)).isEqualTo(4);
        assertThat(plan.count(HeldPart.FITS)).isEqualTo(3);
        assertThat(plan.count(HeldPart.CONFLICTS)).isEqualTo(1);
        assertThat(plan.count(HeldPart.NO_FIT)).isEqualTo(1);
        assertThat(plan.count(HeldMark.RAISE)).isEqualTo(2);
        assertThat(plan.count(HeldMark.READY)).isEqualTo(2);
        assertThat(plan.count(HeldMark.DENIED)).isZero();
        assertThat(plan.limit()).isZero();
        assertThat(plan.free()).isZero();
        assertThat(plan.browsable()).isTrue();
    }

    @Test
    void thePlanKeepsACopyOfItsEntries() {
        List<HeldEntry> entries = new ArrayList<>(List.of(new HeldEntry("viper", null, HeldMark.READY, 0, null)));
        HeldPlan plan = new HeldPlan(HeldPlan.Status.READY, null, 0, 0, entries);
        entries.clear();

        assertThat(plan.entries()).hasSize(1);
    }
}
