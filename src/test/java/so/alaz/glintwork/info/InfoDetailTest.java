package so.alaz.glintwork.info;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.info.InfoFixtures.definition;
import static so.alaz.glintwork.info.InfoFixtures.trigger;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.engine.Scaled;

class InfoDetailTest {

    @Test
    void theDetailsFollowTheFilesInTheirOrder() throws Exception {
        EnchantmentDefinition storm = definition("storm", true, 3, Set.of("wand", "boots", "sword"),
            Set.of("rare", "common", "epic"), Set.of("calm"),
            List.of(trigger("melee_hit", new Scaled(10, 15, 0, 30)), trigger("sneak", Scaled.constant(100))));
        EnchantmentDefinition calm = definition("calm", false, Set.of("sword"));
        EnchantmentDefinition gale = definition("gale", true, 1, Set.of("boots"), Set.of(), Set.of("storm"),
            List.of());
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(storm, calm, gale));

        InfoDetail detail = InfoDetail.of(storm, registry, InfoFixtures.groups(), InfoFixtures.categories());

        assertThat(detail.id()).isEqualTo("storm");
        assertThat(detail.maxLevel()).isEqualTo(3);
        assertThat(detail.groups()).containsExactly("sword", "boots", "wand");
        assertThat(detail.categories()).extracting(Category::id).containsExactly("common", "rare");
        assertThat(detail.conflicts()).containsExactly("calm", "gale");
        assertThat(detail.chances()).containsExactly(
            new InfoDetail.Chance("melee_hit", List.of(10.0, 25.0, 30.0)),
            new InfoDetail.Chance("sneak", List.of(100.0, 100.0, 100.0)));
        InfoDetail quiet = InfoDetail.of(gale, registry, InfoFixtures.groups(), InfoFixtures.categories());
        assertThat(quiet.chances()).isEmpty();
        assertThat(quiet.categories()).isEmpty();
        assertThat(quiet.conflicts()).containsExactly("storm");
        assertThat(detail.passive()).isFalse();
    }

    @Test
    void anIntervalTriggerThatAlwaysRunsIsShownAsAlways() throws Exception {
        EnchantmentDefinition aura = definition("aura", true, 3, Set.of("boots"), Set.of(), Set.of(),
            List.of(trigger("interval", Scaled.constant(100)), trigger("melee_hit", new Scaled(10, 5, 0, 100))));
        EnchantmentDefinition calm = definition("calm", true, 3, Set.of("boots"), Set.of(), Set.of(),
            List.of(trigger("sneak", Scaled.constant(100))));
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(aura, calm));

        InfoDetail detail = InfoDetail.of(aura, registry, InfoFixtures.groups(), InfoFixtures.categories());
        InfoDetail sneaking = InfoDetail.of(calm, registry, InfoFixtures.groups(), InfoFixtures.categories());

        assertThat(detail.chances()).containsExactly(new InfoDetail.Chance("melee_hit", List.of(10.0, 15.0, 20.0)));
        assertThat(detail.passive()).isTrue();
        assertThat(sneaking.chances()).containsExactly(new InfoDetail.Chance("sneak", List.of(100.0, 100.0, 100.0)));
        assertThat(sneaking.passive()).isFalse();
    }

    @Test
    void anIntervalTriggerWithAChanceKeepsItsChances() throws Exception {
        EnchantmentDefinition rain = definition("rain", true, 3, Set.of("boots"), Set.of(), Set.of(),
            List.of(trigger("interval", new Scaled(5, 5, 0, 100))));
        EnchantmentDefinition late = definition("late", true, 2, Set.of("boots"), Set.of(), Set.of(),
            List.of(trigger("interval", new Scaled(50, 50, 0, 100))));
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(rain, late));

        InfoDetail detail = InfoDetail.of(rain, registry, InfoFixtures.groups(), InfoFixtures.categories());
        InfoDetail rising = InfoDetail.of(late, registry, InfoFixtures.groups(), InfoFixtures.categories());

        assertThat(detail.chances()).containsExactly(new InfoDetail.Chance("interval", List.of(5.0, 10.0, 15.0)));
        assertThat(detail.passive()).isFalse();
        assertThat(rising.chances()).containsExactly(new InfoDetail.Chance("interval", List.of(50.0, 100.0)));
        assertThat(rising.passive()).isFalse();
    }
}
