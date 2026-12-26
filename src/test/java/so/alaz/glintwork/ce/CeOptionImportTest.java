package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeOptionImportTest {

    private static final String SOURCE = "config.yml of CrazyEnchantments: ";
    private static final String OPTIONS = "Settings.EnchantmentOptions.";
    private static final String WORLDS = OPTIONS + "Wings.Worlds.Whitelisted";
    private static final String LIMITLESS = OPTIONS + "Wings.Worlds.Limitless-Flight-Worlds";
    private static final String HAND = " Set hits in enchantments/rage.yml by hand.";

    private final YamlConfiguration source = CeConfigFixture.source();
    private final Files files = new Files();
    /** The max-level the import of {@code Enchantments.yml} sets in a definition, by its id. */
    private final Map<String, Integer> levels = new HashMap<>();

    /** The shipped definition files, read from the jar when first asked for, with what the import wrote over them. */
    private static final class Files implements CeEnchantmentImport.Store {

        private final Map<String, String> texts = new HashMap<>();
        private int reads;
        private int writes;
        private boolean stale;

        @Override
        public @Nullable String read(String id) throws IOException {
            reads++;
            if (!texts.containsKey(id)) {
                texts.put(id, shipped(id));
            }
            return texts.get(id);
        }

        @Override
        public boolean write(String id, String before, String after) {
            writes++;
            return !stale && texts.replace(id, before, after);
        }

        static @Nullable String shipped(String id) throws IOException {
            try (InputStream stream = Files.class.getResourceAsStream("/enchantments/" + id + ".yml")) {
                return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        }

        String text(String id) throws IOException {
            String text = texts.containsKey(id) ? texts.get(id) : shipped(id);
            return String.valueOf(text);
        }
    }

    private ImportReport run(boolean dryRun) {
        ImportReport.Builder report = ImportReport.builder();
        new CeOptionImport(CeConfigFixture.DEFAULTS).run(source.getConfigurationSection("Settings"),
            id -> levels.containsKey(id) ? OptionalInt.of(levels.get(id)) : OptionalInt.empty(), files, dryRun,
            report);
        return report.build();
    }

    /** The first effect of the first trigger of the definition {@code text}. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> effect(String text) {
        Map<?, ?> trigger = CeConfigFixture.parse(text).getMapList("triggers").getFirst();
        return (Map<String, Object>) ((List<?>) trigger.get("effects")).getFirst();
    }

    @Test
    void anEditedWingsWorldListAndAnEditedRageOptionCarryOver() throws IOException {
        source.set(WORLDS, List.of("hub", "spawn"));
        source.set(OPTIONS + "Rage-Boss-Bar", true);
        String wings = files.text("wings");
        String rage = files.text("rage");

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly("enchantments/rage.yml: display action_bar to boss_bar",
            "enchantments/wings.yml: worlds [world] to [hub, spawn]");
        assertThat(report.skipped()).isEmpty();
        assertThat(files.text("wings")).isEqualTo(wings.replace("worlds: [world]", "worlds: [hub, spawn]"));
        assertThat(files.text("rage")).isEqualTo(rage.replace("display: action_bar", "display: boss_bar"));
        assertThat(files.writes).isEqualTo(2);
        assertThat(report.read()).isZero();
    }

    @Test
    void everyKeyOfTheOptionsGoesToItsDefinitionFile() throws IOException {
        source.set(OPTIONS + "Blast-Full-Durability", false);
        source.set(OPTIONS + "VeinMiner-Full-Durability", "false");
        source.set(OPTIONS + "TreeFeller-Full-Durability", false);
        source.set(OPTIONS + "Wings.Enemy-Toggle", false);
        source.set(OPTIONS + "Wings.Distance", 40);
        source.set(OPTIONS + "Wings.Regions", List.of("Spawn", "market", "SPAWN", " "));
        source.set(LIMITLESS, List.of("lobby"));
        source.set(WORLDS, List.of("Hub", "LOBBY"));
        source.set(OPTIONS + "Rage-Increase", 0.2);
        source.set(OPTIONS + "MaxRageLevel", 1);
        source.set(OPTIONS + "Rage-Boss-Bar", true);

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly(
            "enchantments/rage.yml: step {base: 0.1, per-level: 0.05} to {base: 0.2, per-level: 0.2}",
            "enchantments/rage.yml: hits 5 to 1",
            "enchantments/rage.yml: display action_bar to boss_bar",
            "enchantments/blast.yml: durability per_block to once",
            "enchantments/veinminer.yml: durability per_block to once",
            "enchantments/treefeller.yml: durability per_block to once",
            "enchantments/wings.yml: enemy-radius 25 to 0",
            "enchantments/wings.yml: regions [] to [Spawn, market]",
            "enchantments/wings.yml: worlds [world] to [lobby, Hub]");
        assertThat(report.skipped()).containsExactly(SOURCE + OPTIONS + "Wings.Distance 40 is not imported. With"
            + " Wings.Enemy-Toggle false CrazyEnchantments did not use it.");
        assertThat(report.warnings()).isEmpty();
        assertThat(effect(files.text("rage"))).containsEntry("step", Map.of("base", 0.2, "per-level", 0.2))
            .containsEntry("hits", 1).containsEntry("display", "boss_bar").containsEntry("reset", "attacked");
        assertThat(effect(files.text("blast"))).containsEntry("durability", "once");
        assertThat(effect(files.text("veinminer"))).containsEntry("durability", "once");
        assertThat(files.text("treefeller")).doesNotContain("per_block").contains("durability: once");
        assertThat(effect(files.text("wings"))).containsEntry("enemy-radius", 0)
            .containsEntry("regions", List.of("Spawn", "market")).containsEntry("worlds", List.of("lobby", "Hub"))
            .containsEntry("warning", "3s");
        assertThat(files.writes).isEqualTo(5);
    }

    @Test
    void theDefaultValuesReadNoDefinitionFile() {
        source.set(OPTIONS + "Rage-Increase", "0.10");
        source.set(OPTIONS + "MaxRageLevel", "04");
        source.set(OPTIONS + "Wings.Distance", "025");
        source.set(OPTIONS + "Wings.Regions", List.of("safezone", "FREE_FLY"));
        source.set(OPTIONS + "Break-Rage-On-Damage", "TRUE");

        ImportReport report = run(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(files.reads + files.writes).isZero();
    }

    @Test
    void aPreviewReportsWhatAnApplyDoesAndASecondImportChangesNothing() throws IOException {
        source.set(WORLDS, List.of("hub"));
        source.set(OPTIONS + "Blast-Full-Durability", false);
        String wings = files.text("wings");

        ImportReport preview = run(true);

        assertThat(files.writes).isZero();
        assertThat(files.text("wings")).isEqualTo(wings);
        ImportReport applied = run(false);
        assertThat(applied).isEqualTo(preview);
        assertThat(applied.imported()).containsExactly("enchantments/blast.yml: durability per_block to once",
            "enchantments/wings.yml: worlds [world] to [hub]");
        assertThat(applied.warnings()).containsExactly("In CrazyEnchantments no enemy ended the flight in the"
            + " worlds of Limitless-Flight-Worlds and Whitelisted. In Glintwork enemy-radius 25 of"
            + " enchantments/wings.yml holds there too; enemy-radius: 0 turns the rule off everywhere.");
        int writes = files.writes;
        ImportReport again = run(false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(again.warnings()).isEmpty();
        assertThat(files.writes).isEqualTo(writes);
    }

    @Test
    void aValueGlintworkCannotExpressNamesWhyAndWritesNothing() {
        source.set(OPTIONS + "Break-Rage-On-Damage", false);
        source.set(OPTIONS + "Wings.Distance", 100);
        source.set(OPTIONS + "Wings.Regions", List.of("spawn:east"));
        source.set(WORLDS, List.of("sky*"));
        source.set(OPTIONS + "Rage-Increase", 0.5);
        source.set(OPTIONS + "Blast-Full-Durability", "sometimes");
        source.set(OPTIONS + "Wings.Enemy-Toggle", "yes");

        ImportReport report = run(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + OPTIONS + "Break-Rage-On-Damage false is not imported. Rage in Glintwork always ends when"
                + " another entity damages the holder, with reset: attacked in enchantments/rage.yml, or at any"
                + " damage, with reset: any.",
            SOURCE + OPTIONS + "Rage-Increase 0.5 is not imported. CrazyEnchantments added 0.5 times the level to"
                + " the multiplier for each hit, which is 1.5 at level 3, and Glintwork adds at most 1. Set step in"
                + " enchantments/rage.yml by hand.",
            SOURCE + OPTIONS + "Blast-Full-Durability sometimes is not true or false, so it is not imported. Set"
                + " durability in enchantments/blast.yml by hand.",
            SOURCE + OPTIONS + "Wings.Enemy-Toggle yes is not true or false, so it is not imported. Set"
                + " enemy-radius in enchantments/wings.yml by hand.",
            SOURCE + OPTIONS + "Wings.Distance 100 is not a whole number from 0 to 64, so it is not imported. Set"
                + " enemy-radius in enchantments/wings.yml by hand.",
            SOURCE + OPTIONS + "Wings.Regions is not imported. Glintwork reads a region with a colon as"
                + " <world>:<id>, which affects spawn:east. Set regions in enchantments/wings.yml by hand.",
            SOURCE + WORLDS + " is not imported. Glintwork reads * and ? in a world name as patterns and takes no"
                + " name that starts with !, which affects sky*. Set worlds in enchantments/wings.yml by hand.");
        assertThat(files.writes).isZero();
    }

    @Test
    void theHitsOfMaxRageLevelFollowTheStepOfEachLevel() throws IOException {
        source.set(OPTIONS + "MaxRageLevel", 2);

        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "MaxRageLevel 2 is not imported."
            + " CrazyEnchantments raised the multiplier of rage until it passed 2, which at the step of"
            + " enchantments/rage.yml takes 11, 7 and 6 hits at levels 1, 2 and 3. Glintwork counts from 1 to 10"
            + " hits." + HAND);

        source.set(OPTIONS + "Rage-Increase", 0.25);
        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "MaxRageLevel 2 is not imported."
            + " CrazyEnchantments raised the multiplier of rage until it passed 2, which at the step of"
            + " enchantments/rage.yml takes 5, 3 and 2 hits at levels 1, 2 and 3. The import writes hits only as one"
            + " count, or as one that changes by the same whole number at each level." + HAND);

        files.texts.put("rage", files.text("rage").replace("max-level: 3", "max-level: 2"));
        ImportReport report = run(false);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("enchantments/rage.yml: hits 5 to {base: 5, per-level: -2}");
        assertThat(effect(files.text("rage"))).containsEntry("hits", Map.of("base", 5, "per-level", -2));

        source.set(OPTIONS + "Rage-Increase", 0.1);
        files.texts.put("rage", files.text("rage").replace("step: {base: 0.25, per-level: 0.25}", "step: 0.25"));
        source.set(OPTIONS + "MaxRageLevel", 3);
        assertThat(run(false).imported()).containsExactly("enchantments/rage.yml: hits {base: 5, per-level: -2} to"
            + " 9");

        source.set(OPTIONS + "MaxRageLevel", 0);
        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "MaxRageLevel 0 is not imported. With"
            + " it CrazyEnchantments never raised the damage of a hit. To match, set enabled: false in"
            + " enchantments/rage.yml.");
    }

    @Test
    void theMaxLevelOfTheEnchantmentsFileCountsForTheStepAndTheHits() throws IOException {
        levels.put("rage", 2);
        source.set(OPTIONS + "MaxRageLevel", 2);
        source.set(OPTIONS + "Rage-Increase", 0.25);

        ImportReport report = run(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(
            "enchantments/rage.yml: step {base: 0.1, per-level: 0.05} to {base: 0.25, per-level: 0.25}",
            "enchantments/rage.yml: hits 5 to {base: 5, per-level: -2}");
        assertThat(files.text("rage")).contains("max-level: 3\n");

        files.texts.remove("rage");
        levels.put("rage", 5);
        source.set(OPTIONS + "MaxRageLevel", 4);
        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "Rage-Increase 0.25 is not imported."
            + " CrazyEnchantments added 0.25 times the level to the multiplier for each hit, which is 1.25 at level"
            + " 5, and Glintwork adds at most 1. Set step in enchantments/rage.yml by hand.");
    }

    @Test
    void rageEffectsWithDifferentStepsGetALineOfTheirOwn() throws IOException {
        String shipped = files.text("rage");
        source.set(OPTIONS + "MaxRageLevel", 3);
        files.texts.put("rage", shipped + "  - trigger: melee_hit\n    effects:\n      - type: rage\n"
            + "        step: 0.2\n");

        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "MaxRageLevel 3 is not imported. The"
            + " rage effects of enchantments/rage.yml hold different steps." + HAND);

        files.texts.put("rage", shipped + "  - trigger: melee_hit\n    effects:\n      - type: rage\n"
            + "        step: {base: 0.10, per-level: 0.05, max: 1}\n");
        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "MaxRageLevel 3 is not imported."
            + " CrazyEnchantments raised the multiplier of rage until it passed 3, which at the step of"
            + " enchantments/rage.yml takes 21, 14 and 11 hits at levels 1, 2 and 3. Glintwork counts from 1 to 10"
            + " hits." + HAND);

        files.texts.put("rage", shipped.replace("step: {base: 0.1, per-level: 0.05}", "step: 2"));
        assertThat(run(false).skipped()).containsExactly(SOURCE + OPTIONS + "MaxRageLevel 3 is not imported. The"
            + " step of enchantments/rage.yml is not one that rage reads." + HAND);
    }

    @Test
    void importedRegionsWithTheShippedWorldListsWarnThatTheWorldsStillAllowFlight() throws IOException {
        source.set(OPTIONS + "Wings.Regions", List.of("spawn"));
        source.set(OPTIONS + "Wings.Distance", 40);

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly("enchantments/wings.yml: enemy-radius 25 to 40",
            "enchantments/wings.yml: regions [] to [spawn]");
        assertThat(report.warnings()).containsExactly("CrazyEnchantments let the wearer fly outside its regions"
            + " only in the worlds of Limitless-Flight-Worlds and Whitelisted, which are left as it ships them. In"
            + " Glintwork worlds [world] of enchantments/wings.yml lets the wearer fly anywhere in the worlds it"
            + " names; worlds: [] keeps the flight to the regions.");
        ImportReport again = run(false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.warnings()).isEmpty();
    }

    @Test
    void worldListsLeftBlankOrEmptyImportNoWorld() throws IOException {
        source.set(LIMITLESS, null);
        source.set(WORLDS, null);

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly("enchantments/wings.yml: worlds [world] to []");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(effect(files.text("wings"))).containsEntry("worlds", List.of());

        files.texts.remove("wings");
        source.set(LIMITLESS, List.of());
        source.set(WORLDS, List.of());
        assertThat(run(false).imported()).containsExactly("enchantments/wings.yml: worlds [world] to []");
        assertThat(run(false).imported()).isEmpty();
    }

    @Test
    void aListTheImportWroteInQuotesIsChangedByALaterImport() throws IOException {
        source.set(WORLDS, List.of("hub", "spawn world"));
        assertThat(run(false).imported()).containsExactly("enchantments/wings.yml: worlds [world] to [hub,"
            + " 'spawn world']");

        source.set(WORLDS, List.of("hub"));
        ImportReport report = run(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("enchantments/wings.yml: worlds [hub, spawn world] to [hub]");
        assertThat(files.text("wings")).contains("        worlds: [hub]\n");
    }

    @Test
    void anEffectThatLacksTheKeyOnlyInPartIsNamed() throws IOException {
        files.texts.put("treefeller", files.text("treefeller").replaceFirst("        durability: per_block\n", ""));
        source.set(OPTIONS + "TreeFeller-Full-Durability", false);

        assertThat(run(false).imported()).containsExactly("enchantments/treefeller.yml: durability per_block to"
            + " once, and added as once where an effect lacked it");
    }

    @Test
    void aDefinitionTheOwnerEditedGetsTheValueOverWhatItHoldsAndKeepsTheRest() throws IOException {
        files.texts.put("wings", files.text("wings").replace("worlds: [world]", "worlds: [survival] # ours")
            .replace("warning: 3s", "warning: 5s"));
        files.texts.put("blast", files.text("blast").replace("        durability: per_block\n", ""));
        files.texts.put("rage", files.text("rage").replace("display: action_bar", "display:\n          boss_bar"));
        source.set(WORLDS, List.of("hub"));
        source.set(OPTIONS + "Blast-Full-Durability", false);
        source.set(OPTIONS + "Rage-Boss-Bar", true);

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly("enchantments/blast.yml: durability added as once",
            "enchantments/wings.yml: worlds [survival] to [hub]");
        assertThat(files.text("wings")).contains("worlds: [hub] # ours", "warning: 5s");
        assertThat(files.text("blast")).contains("type: area_break\n        durability: once\n");
        assertThat(report.skipped()).isEmpty();

        files.texts.put("rage", files.text("rage").replace("display:\n          boss_bar", "display: none"));
        files.texts.put("wings", files.text("wings").replace("worlds: [hub] # ours", "worlds:\n          - sky"));
        report = run(false);

        assertThat(report.imported()).containsExactly("enchantments/rage.yml: display none to boss_bar");
        assertThat(report.skipped()).containsExactly("enchantments/wings.yml: worlds could not be set to [hub]."
            + " The file writes it in a form the import does not change. Set it by hand.");
    }

    @Test
    void aMissingBrokenOrEffectlessDefinitionIsNamedAndASwitchedOffOneIsWrittenWithAWarning() throws IOException {
        source.set(WORLDS, List.of("hub"));
        source.set(OPTIONS + "Wings.Regions", List.of("spawn"));
        source.set(OPTIONS + "Rage-Boss-Bar", true);
        source.set(OPTIONS + "TreeFeller-Full-Durability", false);
        source.set(OPTIONS + "Blast-Full-Durability", false);
        files.texts.put("wings", null);
        files.texts.put("rage", "max-level: [3\n");
        files.texts.put("treefeller", files.text("treefeller").replace("max-level: 5", "enabled: false\nmax-level: 5"));
        files.texts.put("blast", files.text("blast").replace("type: area_break", "type: vein_break"));

        ImportReport report = run(false);

        assertThat(report.imported()).containsExactly("enchantments/treefeller.yml: durability per_block to once");
        assertThat(report.skipped()).containsExactly(
            SOURCE + OPTIONS + "Rage-Boss-Bar is not imported. enchantments/rage.yml has errors. Fix it, then"
                + " import again.",
            SOURCE + OPTIONS + "Blast-Full-Durability is not imported. enchantments/blast.yml has no area_break"
                + " effect.",
            SOURCE + OPTIONS + "Wings.Regions and " + WORLDS + " are not imported. enchantments/wings.yml does"
                + " not exist.");
        assertThat(report.warnings()).containsExactly("enchantments/treefeller.yml has enabled: false, so what the"
            + " import wrote to it takes effect once it is switched on.");
        assertThat(files.texts.get("wings")).isNull();
    }

    @Test
    void aFileThatChangedDuringTheImportOrCannotBeReadIsNamed() {
        source.set(OPTIONS + "Rage-Boss-Bar", true);
        files.stale = true;

        ImportReport report = run(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("enchantments/rage.yml changed while the import ran, so"
            + " nothing was written to it. Import again.");

        ImportReport.Builder failed = ImportReport.builder();
        new CeOptionImport(CeConfigFixture.DEFAULTS).run(source.getConfigurationSection("Settings"),
            id -> OptionalInt.empty(), new CeEnchantmentImport.Store() {
                @Override
                public @Nullable String read(String id) throws IOException {
                    throw new IOException("locked");
                }

                @Override
                public boolean write(String id, String before, String after) {
                    return false;
                }
            }, false, failed);
        assertThat(failed.build().skipped()).containsExactly(SOURCE + OPTIONS + "Rage-Boss-Bar is not imported."
            + " enchantments/rage.yml could not be read or written: locked");
    }

    @Test
    void theDefaultFilesOfBothReleasesChangeNothing() {
        ImportReport report = run(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(files.reads).isZero();
        assertThat(CeConfigFixture.DEFAULTS.paths(CeConfigFixture.FILE)).filteredOn(path ->
            path.startsWith(OPTIONS + "Wings.") || path.contains("Rage") || path.endsWith("-Full-Durability"))
            .allSatisfy(path -> assertThat(CeConfigFixture.DEFAULTS.defaults(CeConfigFixture.FILE, path))
                .as(path).hasSize(1));
    }
}
