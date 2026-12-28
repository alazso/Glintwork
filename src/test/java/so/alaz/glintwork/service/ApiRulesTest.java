package so.alaz.glintwork.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.taffy.test.ApiRules;

/** Checks the design rules of the published API against every class and file of the glintwork-api jar. */
class ApiRulesTest {

    private static final ApiRules RULES = ApiRules.of("so.alaz.glintwork.api", List.of("so.alaz.glintwork.api.",
        "java.", "org.bukkit.block.", "org.bukkit.command.", "org.bukkit.entity.", "org.bukkit.event.",
        "org.bukkit.inventory.", "org.bukkit.plugin.", "net.kyori.adventure.text."));

    @Test
    void publicSignaturesNameOnlyTheApiJavaAndTheBukkitPackagesItUses() throws Exception {
        assertThat(RULES.signatureViolationsOf(Glintwork.class)).isEmpty();
    }

    @Test
    void noStaticFieldHoldsAPluginLoggerExecutorOrThread() throws Exception {
        assertThat(RULES.staticHoldersOf(Glintwork.class)).isEmpty();
    }

    @Test
    void theApiJarHoldsNoResourceFile() throws Exception {
        assertThat(RULES.resourceFilesOf(Glintwork.class)).isEmpty();
    }

    @Test
    void thePublicTypesAreExactlyTheListedOnesAndNoneIsARegistry() throws Exception {
        List<String> types = RULES.classesOf(Glintwork.class).stream()
            .filter(type -> type.getEnclosingClass() == null && Modifier.isPublic(type.getModifiers()))
            .map(Class::getName)
            .toList();

        assertThat(types).containsExactlyInAnyOrder(
            "so.alaz.glintwork.api.Glintwork",
            "so.alaz.glintwork.api.StoredEnchantments",
            "so.alaz.glintwork.api.StoredEnchantment",
            "so.alaz.glintwork.api.ItemSource",
            "so.alaz.glintwork.api.ActiveEnchantments",
            "so.alaz.glintwork.api.SlotEnchantment",
            "so.alaz.glintwork.api.InactiveReason",
            "so.alaz.glintwork.api.EnchantmentInfo",
            "so.alaz.glintwork.api.Verdict",
            "so.alaz.glintwork.api.Refusal",
            "so.alaz.glintwork.api.ChangeResult",
            "so.alaz.glintwork.api.ChangeStatus",
            "so.alaz.glintwork.api.event.EnchantmentItemEvent",
            "so.alaz.glintwork.api.event.EnchantmentApplyEvent",
            "so.alaz.glintwork.api.event.EnchantmentUpgradeEvent",
            "so.alaz.glintwork.api.event.EnchantmentDestroyEvent",
            "so.alaz.glintwork.api.event.ChangeCause",
            "so.alaz.glintwork.api.event.DestroyLoss",
            "so.alaz.glintwork.api.event.EnchantmentActivateEvent",
            "so.alaz.glintwork.api.event.EnchantmentMassBreakEvent",
            "so.alaz.glintwork.api.relation.RelationSource",
            "so.alaz.glintwork.api.relation.Relation",
            "so.alaz.glintwork.api.relation.SourceState",
            "so.alaz.glintwork.api.relation.RelationRegistration");
        assertThat(types).noneMatch(name -> name.endsWith("Registry"));
    }

    @Test
    void everyApiPackageIsNullMarked() throws Exception {
        assertThat(RULES.classesOf(Glintwork.class))
            .isNotEmpty()
            .allSatisfy(type -> assertThat(type.getPackage().isAnnotationPresent(NullMarked.class))
                .as("%s is in a package marked @NullMarked", type.getName())
                .isTrue());
    }

    @Test
    void everyEventIsCancellableAndFinalWithAStaticHandlerListOrAbstractWithout() throws Exception {
        List<Class<?>> events = RULES.classesOf(Glintwork.class).stream()
            .filter(Event.class::isAssignableFrom)
            .toList();

        assertThat(events).extracting(Class::getSimpleName).contains("EnchantmentItemEvent",
            "EnchantmentApplyEvent", "EnchantmentUpgradeEvent", "EnchantmentDestroyEvent", "EnchantmentActivateEvent",
            "EnchantmentMassBreakEvent");
        for (Class<?> event : events) {
            int modifiers = event.getModifiers();
            assertThat(Cancellable.class.isAssignableFrom(event)).as("%s is cancellable", event).isTrue();
            assertThat(Modifier.isFinal(modifiers) != Modifier.isAbstract(modifiers))
                .as("%s is final or abstract", event).isTrue();
            List<Method> lists = List.of(event.getDeclaredMethods()).stream()
                .filter(method -> method.getName().equals("getHandlerList"))
                .toList();
            List<Field> fields = List.of(event.getDeclaredFields()).stream()
                .filter(field -> field.getType() == HandlerList.class)
                .toList();
            if (Modifier.isAbstract(modifiers)) {
                assertThat(lists).as("%s declares no handler list", event).isEmpty();
                assertThat(fields).as("%s holds no handler list", event).isEmpty();
                continue;
            }
            assertThat(lists).as("%s declares getHandlerList", event).singleElement().satisfies(method -> {
                assertThat(Modifier.isStatic(method.getModifiers())).isTrue();
                assertThat(Modifier.isPublic(method.getModifiers())).isTrue();
                assertThat(method.getParameterCount()).isZero();
                assertThat(method.getReturnType()).isEqualTo(HandlerList.class);
            });
            assertThat(fields).as("%s holds one handler list", event).singleElement().satisfies(field -> {
                assertThat(Modifier.isStatic(field.getModifiers())).isTrue();
                assertThat(Modifier.isFinal(field.getModifiers())).isTrue();
                assertThat(Modifier.isPrivate(field.getModifiers())).isTrue();
            });
            assertThat(lists.getFirst().invoke(null)).isNotNull().isSameAs(lists.getFirst().invoke(null));
        }
    }
}
