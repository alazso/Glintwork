package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.mechanic.CropBreak;
import so.alaz.glintwork.mechanic.CropGrow;
import so.alaz.glintwork.mechanic.SeedPlant;
import so.alaz.glintwork.mechanic.SoilTill;

class ShippedDocsTest {

    private static final Path ENCHANTMENTS = Path.of("src/main/resources/enchantments");

    private static String read(String file) throws IOException {
        return Files.readString(Path.of(file));
    }

    @Test
    void theReadmeRollsTheRatesOfABookInTheOrderOfCrazyEnchantments() throws IOException {
        assertThat(read("README.md")).contains("## Enchantment books").doesNotContain("shares of all uses");
    }

    @Test
    void theReadmeSaysTheScramblerButtonBuysAtOnce() throws IOException {
        assertThat(read("README.md")).contains("The scrambler button has no page")
            .doesNotContain("the scrambler on pages of their own");
    }

    @Test
    void theConfigSaysTheDestroyPercentCountsOnlyForAFail() throws IOException {
        assertThat(read("src/main/resources/config.yml")).contains("the chance that the fail destroys the item")
            .doesNotContain("up to success plus destroy");
    }

    @Test
    void aFailThatDoesNotDestroyIsNotDescribedAsCostingOnlyTheBook() throws IOException {
        assertThat(comments("src/main/resources/config.yml"))
            .contains("Any other fail uses up the book without destroying the item, and while books.fail-takes-slot"
                + " is on, it also takes one place of the item when the book is for a new enchantment.")
            .contains("destroys the item on 1 and fails without destroying it on 9")
            .contains("a book for a new enchantment that fails without destroying takes one when"
                + " books.fail-takes-slot is on")
            .doesNotContain("only uses up the book")
            .doesNotContain("a failed book takes one");
        assertThat(read("README.md")).doesNotContain("only uses up the book")
            .contains("a book for a new enchantment that fails without destroying also takes one place of the item");
        assertThat(read("CHANGELOG.md")).doesNotContain("only uses up the book");
    }

    @Test
    void theReadmeNamesEveryTriggerConditionEffectAndTarget() throws IOException {
        EngineTypes types = ShippedTypes.of(Set.of());
        String readme = read("README.md");
        assertThat(row(readme, "Triggers")).containsExactlyInAnyOrderElementsOf(types.triggers().ids());
        assertThat(row(readme, "Conditions")).containsExactlyInAnyOrderElementsOf(types.conditions().ids());
        assertThat(row(readme, "Effects")).containsExactlyInAnyOrderElementsOf(types.effects().ids());
        assertThat(row(readme, "Targets")).containsExactlyInAnyOrderElementsOf(types.targets().ids());
    }

    @Test
    void theReadmeSaysWhichDefencesAnswerGeneratedDamage() throws IOException {
        assertThat(section(prose("README.md"), "## Write an enchantment")).contains("Damage, a break or a launch that"
            + " an enchantment causes starts no enchantment unless its trigger sets `on-generated: true`.")
            .contains("One exception: a `damage_taken` trigger whose effects only change the hit (`damage_reduce`,"
                + " `damage_cancel`, `damage_add`, `damage_multiply`) or heal the wearer also answers such damage, so"
                + " Savior, Crouch, Maneuver, SystemReboot and Enlightened work against the damage Boom and Lightning"
                + " deal to the entities around the one struck, and against the damage"
                + " Cactus and Insomnia deal back.");
    }

    @Test
    void theReadmeListsAndCountsTheShippedEnchantments() throws IOException {
        String readme = prose("README.md");
        Matcher lists = Pattern.compile("The shipped enchantments are: ([a-z_, ]+)\\.(?: Added on main for"
            + " 0\\.3\\.0: ([a-z_, ]+)\\.)?").matcher(readme);
        assertThat(lists.find()).as("the lists of shipped enchantments").isTrue();
        List<String> released = ids(lists.group(1));
        List<String> added = lists.group(2) == null ? List.of() : ids(lists.group(2));
        List<String> shipped = shipped();
        assertThat(Stream.concat(released.stream(), added.stream()).toList())
            .containsExactlyInAnyOrderElementsOf(shipped);
        assertThat(released).contains("greenthumb", "harvester", "planter", "tiller");
        assertThat(added).containsExactlyInAnyOrder("boom", "doctor", "lightning", "multiarrow", "sticky_shot");
        assertThat(readme).contains("**" + released.size() + " enchantments**")
            .contains("The " + shipped.size() + " shipped enchantments, white scroll and crystal protection")
            .doesNotContain("the tool enchantments that plant blocks");
    }

    @Test
    void theReadmeSaysBoomAndLightningHurtAsThePlayerOncePerShot() throws IOException {
        assertThat(prose("README.md")).contains("Boom and Lightning are on main for 0.3.0: on a bow, a crossbow"
            + " or a trident, an arrow or trident that lands may hurt the hostile mobs and players within a few blocks"
            + " of where it struck, once per shot.")
            .contains("Each entity Boom and Lightning reach besides the one struck is a damage event from the player,"
                + " as a hit is.");
    }

    @Test
    void theMultiArrowFileSaysItsExtraArrowsStrikeOnlyFoes() throws IOException {
        assertThat(comments("src/main/resources/enchantments/multiarrow.yml")).contains("They strike only players who"
            + " are not friends, hostile mobs nobody keeps and mobs attacking the shooter, fly through everything else"
            + " (zombified piglins that are not angry and piglins included), change no block and vanish once they"
            + " stick.");
    }

    @Test
    void theReadmeSaysMultiArrowsExtraArrowsStrikeOnlyFoesAndChangeNoBlock() throws IOException {
        assertThat(prose("README.md")).contains("MultiArrow is on main for 0.3.0 as well: on a bow or a crossbow, a"
            + " shot may bring extra arrows beside it that take no arrows, cannot be picked up, strike only foes and"
            + " change no block.");
    }

    @Test
    void theReadmeSaysStickyShotWebsArePlacedAsTheShooterAndAlwaysRemoved() throws IOException {
        assertThat(prose("README.md")).contains("So is Sticky-Shot: an arrow or trident that lands may leave a cobweb"
            + " for 5 seconds where it struck, once per shot; every web is removed, also after a restart, and never"
            + " drops string.")
            .contains("Sticky-Shot places its web with the server's place event for the player who shot, holding a"
                + " cobweb, so a region where the player may not build gets no web.");
        assertThat(comments("src/main/resources/config.yml")).contains("the most blocks one Tiller, Planter or"
            + " GreenThumb use changes; a Sticky-Shot web takes one.");
    }

    @Test
    void theReadmeSaysDoctorHealsTheFriendsAnArrowReachesOncePerShot() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Doctor: an arrow or trident that reaches a friend of the player who shot it"
            + " heals the friend instead of hurting them, once per friend and shot; see [Friends](#friends).");
        assertThat(section(readme, "## Friends")).contains("a hit between them starts no enchantment, except"
            + " Doctor's `projectile_friend` (see below).")
            .contains("Doctor follows each of its arrows and heals every friend the arrow flies through, once per"
                + " friend and shot")
            .contains("A Doctor that is switched off or denied lets the arrow hit as it would without it.");
        assertThat(section(readme, "## Write an enchantment")).contains("`projectile_launch`, `projectile_hit` and"
            + " `projectile_friend` also take `per`")
            .contains("Whatever `per` says, the projectiles of one shot reach each friend once.");
    }

    @Test
    void theReadmeSaysTheBowEnchantmentsGoOnCrossbowsAndTridentsWithTheLineTheirFilesShip() throws IOException {
        assertThat(prose("README.md")).contains("Venom, IceFreeze, Sniper, Piercing and Pull also go on a crossbow"
            + " or a trident on main for 0.3.0; a server that already has their files keeps them on bows until you"
            + " change their `groups` line to `[bow, crossbow, trident]` and run `/glintwork reload`.");
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        for (String id : List.of("venom", "icefreeze", "sniper", "piercing", "pull")) {
            assertThat(Files.readAllLines(ENCHANTMENTS.resolve(id + ".yml"))).as(id)
                .contains("groups: [bow, crossbow, trident]")
                .anyMatch(line -> line.startsWith("# An arrow or trident "));
            assertThat(lang.getString("enchant." + id + ".description")).as(id).startsWith("An arrow or trident ");
        }
    }

    @Test
    void theReadmeDescribesEveryShippedBlockGroup() throws IOException {
        YamlConfiguration groups;
        try (Reader reader = Files.newBufferedReader(Path.of("src/main/resources/groups.yml"))) {
            groups = YamlConfiguration.loadConfiguration(reader);
        }
        String readme = read("README.md");
        assertThat(groups.getConfigurationSection("block-groups").getKeys(false)).isNotEmpty()
            .allSatisfy(group -> assertThat(readme).contains("| `" + group + "` |"));
    }

    @Test
    void theFarmingSectionOfTheReadmeNamesEveryOptionOfTheFarmingEffects() throws IOException {
        String farming = section(read("README.md"), "## Farming enchantments");
        EngineTypes types = ShippedTypes.of(Set.of());
        for (String id : List.of(CropBreak.ID, SoilTill.ID, SeedPlant.ID, CropGrow.ID)) {
            assertThat(farming).contains("`" + id + "`");
            assertThat(types.effects().find(id).orElseThrow().options().names())
                .allSatisfy(option -> assertThat(farming).contains("| `" + option + "` |"));
        }
        assertThat(farming).contains("| `farm_crops` |", "| `tillable` |", "| `soil` |");
    }

    @Test
    void theReadmeSaysAWorldGuardDenyFlagStopsARunWithItsMessage() throws IOException {
        String readme = prose("README.md");
        assertThat(section(readme, "## Mining enchantments")).contains("With WorldGuard, blocks where the player may"
            + " not build (not a member of the region, or its `build` flag) are left without a message.")
            .contains("A `block-break` deny flag stops the run at the first such block through WorldGuard's own break"
                + " event, which shows its message.");
        assertThat(section(readme, "## Farming enchantments")).contains("With WorldGuard, blocks where the player"
            + " may not build (not a member of the region, or its `build` flag) are left without a message, and the"
            + " rest of the area is changed.")
            .contains("Where the player may build, a `block-break` deny flag stops Harvester and Tiller, and a"
                + " `block-place` deny flag stops Tiller, Planter and GreenThumb, each at the first such block through"
                + " WorldGuard's own event, which shows its message.")
            .contains("The `crop-growth` deny flag, or `dynamics.disable-crop-growth` in WorldGuard's world"
                + " configuration, stops GreenThumb without a message for every player, region owners included.")
            .contains("Blocks under spawn protection are left, and the rest of the area is changed.")
            .doesNotContain("A `block-place` or `block-break` deny flag stops the use");
    }

    @Test
    void theFarmingSectionOfTheReadmeSaysTillerAndPlanterDoNothingOnAUseFromBelow() throws IOException {
        assertThat(section(prose("README.md"), "## Farming enchantments")).contains("Harvester, Tiller and Planter"
            + " act on the 3 by 3 square at the level of the block the hoe is used on or the crop it breaks, whatever"
            + " face was clicked, except that Tiller and Planter do nothing when the block is used from below.");
    }

    @Test
    void theFarmingSectionOfTheReadmeNamesTheEventsTheExtraBlocksDoNotFire() throws IOException {
        assertThat(section(prose("README.md"), "## Farming enchantments")).contains("Tiller and Planter fire only the"
            + " server's place event for each block they change: no `BlockCanBuildEvent` for a block Planter plants"
            + " and, on Paper 26.3, no `EntityChangeBlockEvent` for a block Tiller tills, so a plugin that refuses"
            + " planting or tilling only through one of those events does not stop them.")
            .contains("Tiller tills the blocks around the clicked one before the server tills it, so a plugin that"
                + " refuses only the server's own till of the clicked block leaves the blocks around it tilled.");
    }

    @Test
    void theFarmingSectionOfTheReadmeSaysWhichBlocksCostNothing() throws IOException {
        assertThat(section(prose("README.md"), "## Farming enchantments")).contains("A block that protection refuses"
            + " or a plugin cancels costs no seed, no durability and nothing from `engine.budget.blocks`.")
            .doesNotContain("A block that is not changed costs");
    }

    /** The text of {@code file} with each comment line joined to the line before it by one space. */
    private static String comments(String file) throws IOException {
        return read(file).replaceAll("\\R[ \\t]*# ", " ");
    }

    /** The text of {@code file} with each run of white space, line breaks included, made one space. */
    private static String prose(String file) throws IOException {
        return read(file).replaceAll("\\s+", " ");
    }

    /** The part of {@code text} from {@code heading} up to the next heading of the same level. */
    private static String section(String text, String heading) {
        int start = text.indexOf(heading);
        assertThat(start).as("the heading %s", heading).isNotNegative();
        int end = text.indexOf("## ", start + heading.length());
        while (end >= 0 && text.charAt(end - 1) == '#') {
            end = text.indexOf("## ", end + 3);
        }
        return end < 0 ? text.substring(start) : text.substring(start, end);
    }

    /** The names in code quotes in the row of the README table of types that starts with {@code kind}. */
    private static Set<String> row(String readme, String kind) {
        Matcher line = Pattern.compile("(?m)^\\| " + kind + " \\| (.+) \\|$").matcher(readme);
        assertThat(line.find()).as("the %s row", kind).isTrue();
        Set<String> names = new TreeSet<>();
        Matcher name = Pattern.compile("`([^`]+)`").matcher(line.group(1));
        while (name.find()) {
            names.add(name.group(1));
        }
        return names;
    }

    /** The ids of a list such as {@code a, b and c}. */
    private static List<String> ids(String list) {
        return Arrays.stream(list.split(",\\s*(?:and\\s+)?|\\s+and\\s+")).map(String::strip).toList();
    }

    /** The ids of the enchantment files the plugin jar lists that are not switched off. */
    private static List<String> shipped() throws IOException {
        List<String> ids = new ArrayList<>();
        for (String file : Files.readAllLines(ENCHANTMENTS.resolve("index.txt"))) {
            if (file.isBlank()) {
                continue;
            }
            try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve(file.strip()))) {
                if (YamlConfiguration.loadConfiguration(reader).getBoolean("enabled", true)) {
                    ids.add(file.strip().replaceFirst("\\.yml$", ""));
                }
            }
        }
        return ids;
    }
}
