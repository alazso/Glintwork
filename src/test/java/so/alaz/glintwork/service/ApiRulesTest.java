package so.alaz.glintwork.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Modifier;
import java.util.List;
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
            "so.alaz.glintwork.api.ChangeStatus");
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
}
