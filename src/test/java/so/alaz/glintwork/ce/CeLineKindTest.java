package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeLineKindTest {

    private static String noted(String file, String path, Object value) {
        return CeConfigImport.noted(CeConfigImport.SOURCE, CeKeys.rule(file, path).orElseThrow(), path, value);
    }

    private static CeLineKind skipped(String line) {
        return CeLineKind.of(true, line);
    }

    @Test
    void eachLineOfTheStepsGetsItsHeading() {
        assertThat(skipped(noted(CeKeys.CONFIG, "Settings.BlackSmith.Transaction.Costs.Power-Up", 7)))
            .isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped("config.yml of CrazyEnchantments: Settings.InvName holds %player%, which gui.shop.title has"
            + " no placeholder for, so it is not imported. Set gui.shop.title in lang/en.yml by hand."))
            .isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped(noted(CeKeys.CONFIG, "Settings.CESuccessOverride", 50))).isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped("config.yml of CrazyEnchantments: Settings.GUISize 50 is not a multiple of 9 from 9 to 54,"
            + " so it is not imported. Set rows in menus/shop.yml by hand.")).isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped("config.yml of CrazyEnchantments: MaxAmountOfEnchantmentsToggle false is not imported, and"
            + " neither is the limit. Glintwork always has a limit: for no limit, set enchanting.limit and"
            + " enchanting.base-limit to 100 by hand.")).isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped("HeadMap.yml of CrazyEnchantments is not imported. CrazyEnchantments 2.9.0 reads every"
            + " number under HeadOdds as 0, so Headless and Decapitation dropped no mob head. Set odds of the entities"
            + " in heads.yml by hand: 100 drops the head each time the enchantment hits."))
            .isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped("groups.yml: carved_pumpkin are in the exclude list of helmet. Take them out by hand to add"
            + " them.")).isEqualTo(CeLineKind.BY_HAND);
        assertThat(skipped("enchantments/blast.yml does not break the block group blast_blocks alone, so the block"
            + " list is not imported. Set the blocks of the group it breaks in groups.yml by hand."))
            .isEqualTo(CeLineKind.BY_HAND);
        assertThat(CeLineKind.of(false, CeConfigFixture.UNSOLD)).isEqualTo(CeLineKind.BY_HAND);
        assertThat(CeLineKind.of(false, CeConfigFixture.UNSOLD_ITEMS)).isEqualTo(CeLineKind.BY_HAND);

        assertThat(skipped(noted(CeKeys.CONFIG, "Settings.Slot_Crystal.Slot", 5))).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(skipped(noted(CeKeys.CONFIG, "Settings.Prefix", "x"))).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(skipped("Viper: the chance 10/5 is not imported. The Glintwork enchantment has no single chance to"
            + " set.")).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(skipped("3 kit cooldowns belong to kits that are not kits of Glintwork and are not imported: Villain"
            + " and Warrior.")).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(skipped("1 entry is no player id or no end time and is not imported."))
            .isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(skipped("Kit Scout, Items line 1: \"Hulk:1\" names hulk, which the Enchantments.yml of"
            + " CrazyEnchantments does not hold. The option is left out.")).isEqualTo(CeLineKind.NOT_IMPORTED);
        assertThat(skipped("BlockList.yml of CrazyEnchantments: DIAMOND_SWORD is an item and no block, so it is left"
            + " out.")).isEqualTo(CeLineKind.NOT_IMPORTED);

        assertThat(skipped("groups.yml changed while the import ran, so nothing was written to it. Import again."))
            .isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("Viper: Categories names Epic, which categories.yml does not have. Add it there, then"
            + " import again.")).isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("Types.Wand: this type is not a CrazyEnchantments default and groups.yml has no item group"
            + " wand, so it is not imported. To use it, add to groups.yml:  wand: {materials: [stick]}  then import"
            + " again.")).isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("lang/fr.yml does not exist, so no name or description is imported. Create it, or set"
            + " locale.default to a language that has a file in lang, then import again."))
            .isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("Data.yml holds 2 running kit cooldowns. The kit cooldown store is not open, so none is"
            + " imported. Fix it and import again.")).isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("Data.yml holds 1 running kit cooldown to import. It could not be saved: disk I/O error."
            + " Fix it and import again.")).isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("Data.yml holds 2 running kit cooldowns. The kit cooldown store did not answer in time, so"
            + " none is imported. Import again.")).isEqualTo(CeLineKind.AGAIN);
        assertThat(skipped("Data.yml holds 2 running kit cooldowns to import. The kit cooldown store did not answer in"
            + " time, so they may not be saved. Import again: a later import takes only what is not saved."))
            .isEqualTo(CeLineKind.AGAIN);

        assertThat(CeLineKind.of(false, "Messages.yml of CrazyEnchantments is not imported. Glintwork words its"
            + " messages in the files of its lang folder.")).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.of(false, CeConfigImport.MONEY)).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.of(false, CeTinkerImport.MONEY)).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.of(false, "GKitz.yml of CrazyEnchantments holds no kits.")).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.of(false, "Data.yml holds 2 kit cooldowns that have ended. They are not imported."))
            .isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.of(false, "Data.yml holds 2 running kit cooldowns that end no later than the waits"
            + " Glintwork holds for those players and kits. They are not imported, so those waits stay."))
            .isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.of(false, CeKitCooldowns.STANDBY)).isEqualTo(CeLineKind.NOTE);
        assertThat(CeLineKind.open(CeKitCooldowns.STANDBY)).isFalse();
    }

    @Test
    void aNoteThatNamesAKeyToSetIsSetByHandAndOneThatSaysGlintworkHasNoneIsNot() {
        int byHand = 0;
        int none = 0;
        for (String file : List.of(CeKeys.CONFIG, CeKeys.TINKER)) {
            for (CeKeys.Rule rule : CeKeys.all(file)) {
                if (rule.kind() != CeKeys.Kind.NOTED || rule.note() == null) {
                    continue;
                }
                String note = rule.note();
                boolean names = note.contains("Set ") || note.contains(" set ") || note.startsWith("To ");
                CeLineKind kind = skipped(CeConfigImport.noted(CeConfigImport.SOURCE, rule, rule.pattern(), "x"));
                if (names) {
                    assertThat(kind).as(note).isEqualTo(CeLineKind.BY_HAND);
                    byHand++;
                } else if (note.startsWith("Glintwork has no")) {
                    assertThat(kind).as(note).isEqualTo(CeLineKind.NOT_IMPORTED);
                    none++;
                }
            }
        }
        assertThat(byHand).isPositive();
        assertThat(none).isPositive();
    }

    @Test
    void anImportedLineIsImportedWhateverItSays() {
        String line = "config.yml: note Set it by hand, then import again.";
        CeReport report = new CeReport(List.of(new CeSection("config.yml", true,
            ImportReport.builder().imported(line).build(), CeSection.NOTHING)));

        String text = CeReportText.file(new CeReportText.Head(true, Instant.EPOCH, ZoneOffset.UTC, "1"), report,
            CeItemSample.UNKNOWN);

        assertThat(text).contains("== config.yml ==\nImported:\n  + " + line + "\n\n== Items ==")
            .doesNotContain("Set by hand:").doesNotContain("Fix, then import again:");
        assertThat(List.of(CeLineKind.values())).extracting(CeLineKind::heading).containsExactly("Imported:",
            "Set by hand:", "Fix, then import again:", "Not imported:", "Notes:");
        assertThat(List.of(CeLineKind.values())).extracting(CeLineKind::mark).containsExactly("+", "-", "-", "-", "!");
    }

    @Test
    void aLineThatNamesAnErrorOrAnotherImportIsOpen() {
        assertThat(CeLineKind.open("Viper: enchantments/viper.yml has errors. Fix it, then import again.")).isTrue();
        assertThat(CeLineKind.open("Enchantments.yml of CrazyEnchantments has errors, so no enchantment is imported:"
            + " while parsing a flow sequence")).isTrue();
        assertThat(CeLineKind.open("groups.yml changed while the import ran, so nothing was written to it. Import"
            + " again.")).isTrue();
        assertThat(CeLineKind.open("groups.yml could not be read or written: Access is denied")).isTrue();
        assertThat(CeLineKind.open("Viper: Categories names Epic, which categories.yml does not have. Add it there,"
            + " then import again.")).isTrue();
        assertThat(CeLineKind.open(noted(CeKeys.CONFIG, "Settings.Prefix", "x"))).isFalse();
        assertThat(CeLineKind.open("Messages.yml of CrazyEnchantments is not imported. Glintwork words its messages in"
            + " the files of its lang folder.")).isFalse();
        assertThat(CeLineKind.open("kits/scout.yml could not be written: Access is denied. Fix it and import again."))
            .isTrue();
        assertThat(CeLineKind.open("received-kits.txt could not be read: Access is denied. No kit is imported. Fix it"
            + " and import again.")).isTrue();
        assertThat(CeLineKind.open("Kit Scout was imported before and kits/scout.yml is gone, so the kit stays"
            + " deleted. To take it once more, remove the line scout.yml from received-kits.txt, then run the"
            + " import.")).isFalse();
    }
}
