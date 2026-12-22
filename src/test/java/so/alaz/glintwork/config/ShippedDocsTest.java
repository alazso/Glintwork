package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDeathEvent;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.drop.DeathEffects;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.glintwork.engine.AreaDamage;
import so.alaz.glintwork.engine.AreaPush;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Condition;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineType;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.glintwork.engine.IntervalTickets;
import so.alaz.glintwork.engine.MotionTracker;
import so.alaz.glintwork.engine.Nearby;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.engine.TraceLog;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.engine.bukkit.WornSweep;
import so.alaz.glintwork.hook.ProbeCache;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyLines;
import so.alaz.glintwork.mechanic.AllyServer;
import so.alaz.glintwork.mechanic.AllyStats;
import so.alaz.glintwork.mechanic.ArmorWear;
import so.alaz.glintwork.mechanic.Aura;
import so.alaz.glintwork.mechanic.AuraFire;
import so.alaz.glintwork.mechanic.AuraPotion;
import so.alaz.glintwork.mechanic.AuraStats;
import so.alaz.glintwork.mechanic.CombatLines;
import so.alaz.glintwork.mechanic.CropBreak;
import so.alaz.glintwork.mechanic.CropGrow;
import so.alaz.glintwork.mechanic.Disarm;
import so.alaz.glintwork.mechanic.Flight;
import so.alaz.glintwork.mechanic.FlightStats;
import so.alaz.glintwork.mechanic.HotbarShuffle;
import so.alaz.glintwork.mechanic.MovementLines;
import so.alaz.glintwork.mechanic.MultiArrow;
import so.alaz.glintwork.mechanic.PvpStats;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.Repair;
import so.alaz.glintwork.mechanic.RepairStats;
import so.alaz.glintwork.mechanic.SeedPlant;
import so.alaz.glintwork.mechanic.SoilTill;
import so.alaz.glintwork.mechanic.StickyWeb;
import so.alaz.glintwork.mechanic.Summon;
import so.alaz.glintwork.mechanic.WebLedger;
import so.alaz.glintwork.mechanic.XpSteal;
import so.alaz.glintwork.mechanic.bukkit.BukkitFlightView;
import so.alaz.glintwork.mechanic.bukkit.BukkitRageView;
import so.alaz.taffy.platform.DiagnosticReport;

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
    void theConfigSaysHowTheAllyCapsCount() throws IOException {
        assertThat(comments("src/main/resources/config.yml"))
            .contains("per-player counts one player's allies from every enchantment together.")
            .contains("per-chunk counts every player's allies by the chunk where each was called: no square of 3 by 3"
                + " chunks holds more allies called from it.");
        assertThat(read("src/main/resources/config.yml")).contains("  allies:",
            "    per-player: " + EngineSettings.DEFAULTS.alliesPerPlayer(),
            "    per-chunk: " + EngineSettings.DEFAULTS.alliesPerChunk());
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
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("Armor enchantments that"
            + " lessen, cancel or heal a hit, such as Savior and SystemReboot, answer the damage Boom and Lightning"
            + " deal to the entities around the one struck. What the projectile struck takes its damage inside the"
            + " projectile's own hit, whose cause is `projectile`, so only a defence that answers a `projectile` hit"
            + " answers that damage, and the shipped ones, which need `entity_attack` or `entity_sweep_attack`, do"
            + " not.");
    }

    @Test
    void noShippedDefenceAnswersAProjectileHitAsTheReadmeSays() throws IOException {
        Set<String> defences = Set.of("damage_reduce", "damage_cancel", "damage_add", "damage_multiply", "heal");
        List<String> answering = new ArrayList<>();
        for (String id : shipped()) {
            YamlConfiguration file;
            try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve(id + ".yml"))) {
                file = YamlConfiguration.loadConfiguration(reader);
            }
            for (Map<?, ?> trigger : file.getMapList("triggers")) {
                List<?> effects = trigger.get("effects") instanceof List<?> list ? list : List.of();
                List<?> conditions = trigger.get("conditions") instanceof List<?> list ? list : List.of();
                boolean defends = "damage_taken".equals(trigger.get("trigger")) && effects.stream()
                    .anyMatch(effect -> defences.contains(((Map<?, ?>) effect).get("type")));
                boolean projectile = conditions.stream().map(condition -> (Map<?, ?>) condition)
                    .filter(condition -> "damage_cause".equals(condition.get("type")))
                    .allMatch(condition -> ((List<?>) condition.get("causes")).contains("projectile"));
                if (defends && projectile) {
                    answering.add(id);
                }
            }
        }
        assertThat(answering).isEmpty();
    }

    @Test
    void theReadmeSaysAnEnchantmentOnSeveralItemsCountsOnce() throws IOException {
        assertThat(section(prose("README.md"), "### When effects run")).contains("An enchantment on several items,"
            + " such as Savior on four armor pieces, counts once per trigger, at its highest level: one chance roll,"
            + " one cooldown and one run. Its conditions are tested on the item that holds that level, the first of"
            + " head, chest, legs, feet, main hand and off hand when several do. `/glintwork explain` shows how many"
            + " items hold it.");
    }

    @Test
    void theReadmeSaysKillAndDeathEffectsWaitForTheDeathToStand() throws IOException {
        assertThat(section(prose("README.md"), "### When effects run"))
            .contains("On `melee_hit`, `projectile_launch`, `projectile_hit`, `damage_taken`, `block_break`,"
                + " `block_drop`, `block_use`, `interact`, `sneak`, `move_block`, `fish`, `kill` and `death`, other"
                + " plugins can still cancel the hit, the shot, the landing, the break, the drop, the use, the click,"
                + " the sneak, the move, the reel or the death after Glintwork has seen it, so the effects of these"
                + " triggers run in two parts:")
            .contains("A click counts as cancelled when a plugin denied the use of the item, so `interact` acts on a"
                + " click in the air")
            .contains("A plugin that cancels a death brings the entity back, as a mob stacker or a minigame that"
                + " revives players does, so the waiting effects of `kill` and `death` run only for a death that"
                + " stands. An armor stand or a mannequin starts neither `kill` nor `death`. An entity that kills"
                + " itself, such as with its own arrow, starts no `kill` and is not the `attacker` of its death, and a"
                + " killer that is already dead starts no `kill`.")
            .contains("When the hit, the shot, the landing, the break, the drop, the use, the click, the sneak, the"
                + " move, the reel or the death ends cancelled,"
                + " the enchantment does nothing else and its cooldown is not used");
    }

    @Test
    void theReadmeFileTableNamesHeadsYml() throws IOException {
        assertThat(read("README.md")).contains("| `heads.yml` | The heads Headless and Decapitation drop, by the"
            + " entity killed, with their odds |");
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
        assertThat(added).containsExactlyInAnyOrder("acidrain", "angel", "battlecry", "beekeeper", "blizzard", "boom",
            "charge", "commander", "decapitation", "demonforged", "disarmer", "disorder", "doctor", "guards",
            "headless", "hellforged", "implants", "infestation", "inquisitive", "intimidate", "leadership", "lightning",
            "multiarrow", "necromancer", "nursery", "paralyze", "radiant", "rage", "recover", "revenge", "sandstorm",
            "selfdestruct", "skillswipe", "sticky_shot", "stormcaller", "tamer", "wings");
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
    void theReadmeSaysParalyzeAndStormCallerBoltsAreALookOnly() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("Paralyze and StormCaller are on main for 0.3.0: a sword hit may slow its victim"
            + " and strike the hostile mobs and players within 2 blocks with a lightning look, and armor hit in melee"
            + " may strike the attacker and the hostile mobs and players within 2 blocks of it with a lightning"
            + " look.");
        assertThat(section(readme, "### Lightning and pushes")).contains("The bolt of Paralyze and StormCaller is"
            + " only a look: it sets no fire, powers no lightning rod and scrapes no copper, and no creeper, pig,"
            + " villager or mooshroom changes. Players nearby still hear its thunder; set `look: none` in the file to"
            + " show no bolt.")
            .contains("The victim takes the 5 as part of its own hit, with one knockback, when it is a player, a mob"
                + " attacking the holder or, for a player holder, a hostile mob, also when it is named, leashed or a"
                + " friend.")
            .contains("deal 5 damage to it, knocked away from the wearer, and to the hostile mobs and players within"
                + " 2 blocks of it, knocked away from the attacker.");
        assertThat(comments("src/main/resources/enchantments/paralyze.yml")).contains("The bolt is only a look: it"
            + " sets no fire and changes no mob.");
        assertThat(comments("src/main/resources/enchantments/stormcaller.yml")).contains("The bolt is only a look:"
            + " it sets no fire and changes no mob.");
    }

    @Test
    void theReadmeSaysBattleCryPushesTheFoesAroundTheHolderAsKnockbackOneDoes() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is BattleCry: an axe hit may push the hostile mobs and players within 3 blocks"
            + " away.");
        assertThat(section(readme, "### Lightning and pushes")).contains("An axe hit may push the hostile mobs and"
            + " players within 3 blocks of the holder away from the holder at 0.7 blocks a tick and 0.4 up, about as"
            + " far as a hit with Knockback I. The victim is pushed too, without asking protection plugins, when it is"
            + " a player, a mob attacking the holder or, for a player holder, a hostile mob, also when it is named,"
            + " leashed or a friend.")
            .contains("Every entity it pushes besides the victim is pushed only when protection allows moving it (see"
                + " [Protection](#protection)), and takes one of `engine.budget.targets`.");
        assertThat(comments("src/main/resources/enchantments/battlecry.yml")).contains("away from the one who hit,"
            + " about as far as a hit with Knockback I.");
    }

    @Test
    void theReadmeSaysLeadershipCountsOnlyTheFriendsNearTheWearer() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Leadership: armor that may add a quarter heart to the wearer's hit for each"
            + " friend nearby.");
        assertThat(section(readme, "### Friends nearby")).contains("On armor, a melee hit by the wearer may deal 0.5"
            + " more damage (a quarter heart) for each friend within 8 blocks of the wearer, counting at most 8"
            + " friends, so at most 4 more (2 hearts).")
            .contains("so for a player on no team Leadership adds nothing, and `/glintwork explain` says why.")
            .contains("What Leadership adds is not multiplied by `damage_multiply` or `rage`, as with `damage_add`.");
        assertThat(comments("src/main/resources/enchantments/leadership.yml")).contains("A melee hit by the wearer may"
            + " deal a quarter heart more for each friend within 8 blocks, counting at most 8 friends, so at most 2"
            + " hearts more.");
    }

    @Test
    void theReadmeSaysHeadlessAndDecapitationDropOneHeadThatJoinsTheDrops() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So are Headless and Decapitation: a kill with a sword or an axe may drop the head"
            + " `heads.yml` lists for the mob or player killed.");
        String kills = section(readme, "### Kills and deaths");
        assertThat(kills).contains("A sword kill may drop the head of the mob or player killed: 10% of the kills at"
            + " level I and 10% more with each level, so half of them at level V.")
            .contains("A wither skeleton drops its skull at `odds: 25`, a quarter of the chance, so in 12.5% of the"
                + " kills at level V.")
            .contains("A death drops at most one head, also when two enchantments ask for one, and none when its drops"
                + " already hold that head")
            .contains("The head joins the drops at the HIGH priority of the death event, so a graves plugin that"
                + " collects the drops later keeps it with the rest, and one that collects them earlier leaves it at"
                + " the body. Under keepInventory it still drops at the body.");
        YamlConfiguration heads = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/heads.yml").toFile());
        assertThat(heads.getConfigurationSection("heads").getKeys(false)).isNotEmpty()
            .allSatisfy(entity -> assertThat(kills).contains(" " + entity.replace('_', ' ')));
        for (String file : List.of("headless.yml", "decapitation.yml")) {
            assertThat(comments(ENCHANTMENTS.resolve(file).toString())).contains("One head per death at most, none"
                + " when the drops already hold that head, and never for armor stands or mannequins.");
        }
    }

    @Test
    void theReadmeSaysInquisitiveMultipliesTheXpOfAMobUpToTheCap() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Inquisitive: a sword kill may multiply the XP a mob drops.");
        assertThat(section(readme, "### Kills and deaths")).contains("A sword kill may make a mob drop more XP: twice"
            + " as much at level I and once more with each level, so six times as much at level V.")
            .contains("Inquisitive adds at most 1000 points to one death, so a drop of 500 points becomes 1500 at level"
                + " V, not 3000. A player killed drops their usual XP; set `players: true` in the file to multiply it"
                + " too.");
        Map<?, ?> inquisitive = firstEffect("inquisitive");
        assertThat(inquisitive.get("most")).isEqualTo(1000);
        assertThat(inquisitive.get("players")).isEqualTo(false);
        assertThat(comments(ENCHANTMENTS.resolve("inquisitive.yml").toString())).contains("at most 1000 points more"
            + " per death. Players killed drop their usual XP. To multiply what players drop too, set players: true.");
    }

    @Test
    void theReadmeSaysRecoverGivesItsPotionsOnceTheKillStands() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Recover: armor that gives the wearer Absorption and Regeneration for each"
            + " kill.");
        assertThat(section(readme, "### Kills and deaths")).contains("On armor, every kill gives the wearer Absorption"
            + " I (2 hearts) for 10 seconds and Regeneration II for 5 seconds, whether a mob or a player was killed."
            + " On several pieces it gives them once per kill.")
            .contains("They give their potion effects only once the death stands: a plugin that cancels the death, as"
                + " a mob stacker or a minigame that revives players does, leaves everyone without them. Destroying an"
                + " armor stand or a mannequin gives nothing.");
        assertThat(comments(ENCHANTMENTS.resolve("recover.yml").toString())).contains("gives the wearer 2 hearts of"
            + " Absorption for 10 seconds and Regeneration II for 5 seconds, once the kill stands. Destroying an armor"
            + " stand or a mannequin gives nothing. Worn on several pieces, it gives them once.");
    }

    @Test
    void theReadmeSaysChargeAndRevengeGiveFriendsButNeverTheVictimOrTheKiller() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So are Charge and Revenge: on a sword, killing a player gives the killer and their"
            + " friends nearby Speed, and dying gives the friends nearby Speed, Regeneration and Haste.");
        assertThat(section(readme, "### Kills and deaths")).contains("On a sword, killing a player gives the killer and"
            + " their friends within 8 blocks Speed II for 5 seconds at level I and 2 seconds more with each level, so"
            + " 13 seconds at level V. Killing a mob gives nothing.")
            .contains("On a sword, the death of the holder, from any cause, gives their friends within 8 blocks of"
                + " where they fell Speed I, Regeneration I and Haste I for 10 seconds. The holder and the killer get"
                + " nothing.");
        assertThat(section(readme, "### Friends nearby")).contains("For a player on no team, Charge speeds up the"
            + " killer alone and Revenge gives nothing, and `/glintwork explain` says why. They never give to the"
            + " player killed or to the killer of the holder, even a friend.");
        assertThat(comments(ENCHANTMENTS.resolve("charge.yml").toString())).contains("Killing a mob gives nothing.");
        assertThat(comments(ENCHANTMENTS.resolve("revenge.yml").toString()))
            .contains("The killer gets nothing, even as a friend.");
    }

    @Test
    void theReadmeSaysSelfDestructSparesItemsAndBlocks() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is SelfDestruct: armor that, when a player kills the wearer, sets off a blast"
            + " that hurts the hostile mobs and players within 3 blocks and leaves every item and block alone.");
        assertThat(section(readme, "### Kills and deaths")).contains("On armor, when a player kills the wearer, a"
            + " blast where the wearer fell deals 5 damage (2.5 hearts) to the hostile mobs and players within 3"
            + " blocks, the killer too when within 3 blocks, at every level. On several pieces it blasts once.")
            .contains("with the wearer in place of the shooter: statues, the wearer's pets and mount, friends,"
                + " whatever stands behind a block, and villagers, animals, other players' pets and named or leashed"
                + " mobs are spared, a friend who killed the wearer included. Mobs that were attacking the wearer get"
                + " no exception, since the server stops reporting what a mob attacks once the wearer has died.")
            .contains("Every entity it reaches takes real damage with the wearer as the attacker, so protection"
                + " plugins decide for it, and takes one of `engine.budget.targets`. The blast is only a look: it"
                + " breaks no block, starts no fire and leaves every item, dropped or in a frame, where it lies. A"
                + " death from damage an enchantment deals on its own, such as Cactus, Paralyze or Boom around the"
                + " entity struck or another blast, sets off no blast, so blasts never chain; damage an enchantment"
                + " adds to the killing hit, such as the share of Paralyze or Boom on the entity struck, counts as that"
                + " hit.");
        assertThat(comments(ENCHANTMENTS.resolve("selfdestruct.yml").toString())).contains("It breaks no block, starts"
            + " no fire, leaves every item where it lies, and spares friends, armor stands, mannequins, the wearer's"
            + " pets and mount, whatever stands behind a block, and named and leashed mobs, also ones that were"
            + " attacking the wearer, since the server stops reporting what a mob attacks once the wearer has died.")
            .contains("A death from damage an enchantment deals on its own, such as Cactus, Paralyze or Boom around"
                + " the entity struck or another blast, sets off no blast, so blasts never chain; damage an"
                + " enchantment adds to the killing hit, such as the share of Paralyze or Boom on the entity struck,"
                + " counts as that hit.");
        Map<?, ?> blast = firstEffect("selfdestruct");
        assertThat(List.of(blast.get("amount"), blast.get("radius"), blast.get("look"), blast.get("foes")))
            .containsExactly(5, 3, "explosion", "hostile");
    }

    @Test
    void theReadmeSaysDisarmerNeverDropsOrLosesAnItem() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Disarmer: a sword hit on a player may move one of their armor pieces into"
            + " their inventory, and with no room nothing moves.");
        assertThat(section(readme, "### Hits on players")).contains("A sword hit on a player may move one of the"
            + " armor pieces they wear, picked at random, into a free slot of their inventory: 5% of the hits at level"
            + " I and 1% more with each level, so 7% at level III.")
            .contains("The piece goes into the first empty slot of the main inventory, then of the hotbar, never into"
                + " the slot in the player's hand, where a right click would put it straight back on. With no free"
                + " slot the piece stays on, so Disarmer never drops or loses an item.")
            .contains("Disarmer leaves alone a hit a shield blocks, a hit that would kill, a player in creative or"
                + " spectator mode, a player with a container open or an item on the cursor or in the crafting grid,"
                + " a non-player character such as a Citizens shopkeeper, and every entity that is no player, armor"
                + " stands and mannequins included.");
        assertThat(section(readme, "## Combat enchantments")).contains("`disarm` loads under `melee_hit` and"
            + " `projectile_hit` only and never runs with `on-generated: true`. It acts only on the player the hit"
            + " struck, and only once the hit stands")
            .contains("With no such slot it moves nothing. A piece with Curse of Binding and the item a gliding player"
                + " glides with are never taken.");
        assertThat(comments(ENCHANTMENTS.resolve("disarmer.yml").toString())).contains("With no free slot the piece"
            + " stays on, so nothing is dropped or lost.")
            .contains("Only the armor item group counts, so a carved pumpkin, a head or an elytra stays on, and so does"
                + " a piece with Curse of Binding.");
        assertThat(firstEffect("disarmer").get("pieces")).isEqualTo(List.of("armor"));
    }

    @Test
    void theReadmeSaysDisorderShufflesOnlyTheHotbarAndLeavesTheOffHand() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Disorder: a sword hit on a player may shuffle their hotbar.");
        assertThat(section(readme, "### Hits on players")).contains("A sword hit on a player may shuffle their"
            + " hotbar, on 1% of the hits: each of the nine slots takes the item of another, the slot in their hand"
            + " included, so what they hold changes unless the slot it takes from is empty too or holds the same"
            + " item.")
            .contains("Disorder leaves the off hand as it is, so a shield or a totem there keeps working, and the slot"
                + " the player holds stays selected. Drawing a bow, loading a crossbow, eating or anything else done"
                + " with the main hand stops, as when the player picks another slot. Nothing is dropped, lost or"
                + " copied.")
            .contains("so a hit that would kill shuffles nothing and a totem in the main hand still saves the"
                + " player.");
        assertThat(section(readme, "## Combat enchantments")).contains("`hotbar_shuffle` loads, acts and leaves"
            + " players alone as `disarm` does")
            .contains("It gives each of the nine hotbar slots the item of another slot, in a random order that leaves"
                + " no item where it was, while the slot the player holds stays selected, so the item in the hand"
                + " changes unless the held slot takes from a slot that is empty too or holds the same item.")
            .contains("When the hotbar changed after the hit it moves nothing, so no item is dropped, lost or"
                + " copied.");
        assertThat(comments(ENCHANTMENTS.resolve("disorder.yml").toString())).contains("The off hand stays as it is.")
            .contains("Nothing is lost or copied.")
            .contains("a hit that would kill");
        assertThat(firstEffect("disorder")).isEqualTo(Map.of("type", HotbarShuffle.ID));
    }

    @Test
    void theReadmeSaysDemonForgedWearsAsTheServerDoesAndNeverPicksAnUnbreakablePiece() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is DemonForged: an axe hit on a player may wear down one of their armor"
            + " pieces.");
        assertThat(section(readme, "### Hits on players")).contains("An axe hit on a player may wear down one of the"
            + " armor pieces they wear, picked at random: 5 durability at level I and 5 more with each level, so 25 at"
            + " level V, on 10% of the hits at level I and 5% more with each level, so 30% at level V.")
            .contains("DemonForged wears the piece as the server wears armor, so Unbreaking lessens the wear as it does"
                + " for any hit, and a piece worn out breaks as from any wear. An unbreakable piece is never picked")
            .contains("It moves no item, so it also wears a player with a container open, and a hit that would kill"
                + " still wears the piece.");
        assertThat(section(readme, "## Combat enchantments")).contains("`armor_wear` loads, acts and leaves players"
            + " alone as `disarm` does, except that it moves no item")
            .contains("A piece without durability, an unbreakable piece and the item a gliding player glides with are"
                + " never picked.");
        assertThat(comments(ENCHANTMENTS.resolve("demonforged.yml").toString())).contains("before Unbreaking, as the"
            + " server wears armor.")
            .contains("an unbreakable piece is never picked.");
        assertThat(firstEffect("demonforged")).isEqualTo(Map.of("type", ArmorWear.ID, "amount", Map.of("base", 5,
            "per-level", 5), "pieces", List.of("armor")));
    }

    @Test
    void theReadmeSaysSkillSwipeMovesPointsAndMakesNone() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is SkillSwipe: a sword hit on a player may move some of their experience"
            + " points to the attacker.");
        assertThat(section(readme, "### Hits on players")).contains("A sword hit on a player may move 5 of their"
            + " experience points to the attacker at level I and one more with each level, so 9 at level V, on 5% of"
            + " the hits at level I and 5% more with each level, so 25% at level V.")
            .contains("SkillSwipe moves points and makes none: the attacker gains exactly what the other player loses,"
                + " counted as the game counts them, and a player with fewer points gives what they have.")
            .contains("The points go onto the attacker's bar, never into Mending")
            .contains("The attacker must be a player in survival or adventure mode, so a mob, a creative player and a"
                + " non-player character move nothing.");
        assertThat(section(readme, "## Combat enchantments")).contains("`xp_steal` loads, acts and leaves players"
            + " alone as `armor_wear` does, and asks more of the holder")
            .contains("never through the server's way of giving experience, so Mending repairs nothing with the"
                + " points.");
        assertThat(comments(ENCHANTMENTS.resolve("skillswipe.yml").toString())).contains("Points are moved, never"
            + " made: the attacker gains exactly what the other player loses, on the bar, not into Mending.")
            .contains("who must be a player in survival or adventure mode");
        assertThat(firstEffect("skillswipe")).isEqualTo(Map.of("type", XpSteal.ID, "points", Map.of("base", 5,
            "per-level", 1)));
    }

    @Test
    void theReadmeSaysRageShowsAboveTheHotbarAndNeverInChat() throws IOException {
        String readme = prose("README.md");
        assertThat(readme).contains("So is Rage: each sword hit that lands builds a multiplier for the later hits,"
            + " shown above the hotbar and never in chat.");
        assertThat(section(readme, "### Rage")).contains("On a sword, every hit that stands and hurts a foe builds"
            + " rage, and each later hit deals more damage: 10% more for each hit built at level I, 15% at level II and"
            + " 20% at level III, for up to 5 hits, so 1.5, 1.75 or 2 times the damage from the sixth hit on.")
            .contains("Hits on armor stands, mannequins, the holder's pets and mount, and villagers, animals and golems"
                + " that do not attack the holder neither use nor build rage")
            .contains("It ends 5 seconds after the last hit that built it, when damage another entity deals takes"
                + " health or absorption from the holder")
            .contains("Fall, fire, lava, poison and damage the holder causes themselves leave it")
            .contains("Rage shows above the hotbar after each hit that builds it, such as `Rage x1.1 (1/5)` after the"
                + " first hit at level I")
            .contains("Rage never writes in chat.");
        assertThat(comments(ENCHANTMENTS.resolve("rage.yml").toString())).contains("It shows above the hotbar and"
            + " never in chat; display: boss_bar shows a bar at the top of the screen instead, and display: none shows"
            + " nothing.")
            .contains("10% more for each hit built at level I, 15% at level II and 20% at level III, for up to 5 hits,"
                + " so at most 1.5, 1.75 or 2 times the damage.");
        assertThat(firstEffect("rage")).isEqualTo(Map.of("type", Rage.ID, "step", Map.of("base", 0.1, "per-level",
            0.05), "hits", 5, "idle", "5s", "foes", "hostile", "reset", Rage.ATTACKED, "display", Rage.ACTION_BAR));
    }

    @Test
    void theReadmeSaysNurseryAndImplantsActOnlyWhileTheWearerMoves() throws IOException {
        assertThat(prose("README.md")).contains("Nursery and Implants are on main for 0.3.0: while the wearer walks,"
            + " runs, swims or glides, armor may heal half a heart and a helmet may restore food points, on a chance"
            + " rolled once a second. Neither acts at full health or on a full food bar, riding or being carried by"
            + " water does not count as moving, and the check runs only for players who wear one.");
        assertThat(comments(ENCHANTMENTS.resolve("nursery.yml").toString())).contains("It does nothing at full"
            + " health.")
            .contains("Riding a horse, a boat or a minecart and being carried by water do not count.");
        assertThat(comments(ENCHANTMENTS.resolve("implants.yml").toString())).contains("It does nothing on a full"
            + " food bar and gives no saturation.");
        assertThat(entries("nursery", "conditions")).containsExactly(Map.of("type", "moving"),
            Map.of("type", "health_below", "percent", 100));
        assertThat(entries("implants", "conditions")).containsExactly(Map.of("type", "moving"),
            Map.of("type", "food_below", "food", 20));
    }

    @Test
    void theReadmeSaysHellForgedNeedsNoOtherEnchantmentAndRepairsNoOtherItem() throws IOException {
        assertThat(prose("README.md")).contains("So is HellForged: while the wearer moves, each worn or held item that"
            + " carries it may regain durability by the level that item holds; it needs no other enchantment, and no"
            + " other item is repaired.");
        assertThat(comments(ENCHANTMENTS.resolve("hellforged.yml").toString())).contains("Items without HellForged"
            + " are not repaired, nor are unbreakable items, and nothing is repaired in creative or spectator mode. It"
            + " needs no other enchantment.");
        assertThat(entries("hellforged", "conditions")).containsExactly(Map.of("type", "moving"),
            Map.of("type", "repairable"));
        assertThat(firstEffect("hellforged")).isEqualTo(Map.of("type", Repair.ID, "amount", Map.of("base", 1,
            "per-level", 1)));
    }

    @Test
    void theReadmeSaysCommanderAndAngelGiveOnlyFriendsAndNeverTheWearer() throws IOException {
        assertThat(prose("README.md")).contains("So are Commander and Angel: a helmet and armor that give the friends"
            + " within 5 blocks of the wearer, one block more with each level, Haste and Regeneration, kept topped up"
            + " while they stay near; the wearer gets none, and a player without friends gives nothing.");
        for (Map.Entry<String, String> key : Map.of("commander", "haste", "angel", "regeneration").entrySet()) {
            String id = key.getKey();
            assertThat(comments(ENCHANTMENTS.resolve(id + ".yml").toString())).as(id).contains("topped up only once"
                + " 11 seconds or less are left").contains("The wearer gets nothing, and a player without friends"
                + " gives nothing.");
            assertThat(firstEffect(id)).as(id).isEqualTo(Map.of("type", BuiltInEffects.FRIENDS_POTION, "potions",
                List.of(key.getValue()), "level", 1, "duration", "16s", "renew", "11s", "radius", Map.of("base", 5,
                "per-level", 1)));
        }
    }

    @Test
    void theReadmeSaysBlizzardAndIntimidateReachOnlyPlayersInSightWhoAreNotFriends() throws IOException {
        assertThat(prose("README.md")).contains("So are Blizzard and Intimidate: armor that gives the players within 3"
            + " blocks of the wearer who are not friends Slowness and Weakness for a few seconds, at most once every 5"
            + " seconds; only players in clear sight of the wearer are reached, protection plugins decide for each of"
            + " them, and mobs, villagers, animals and armor stands are never reached.");
        for (Map.Entry<String, String> key : Map.of("blizzard", "slowness", "intimidate", "weakness").entrySet()) {
            String id = key.getKey();
            assertThat(comments(ENCHANTMENTS.resolve(id + ".yml").toString())).as(id).contains("at most once every 5"
                + " seconds. When no one is reached, the wait is not used. Only players in clear sight of the wearer"
                + " are reached").contains("protection plugins decide for every other player, so no one in a region"
                + " that denies PvP is reached. Mobs, villagers, animals, pets, armor stands and mannequins are never"
                + " reached.");
            Map<?, ?> trigger = firstTrigger(id);
            assertThat(trigger.get("trigger")).as(id).isEqualTo(BuiltInTriggers.INTERVAL);
            assertThat(trigger.get("cooldown")).as(id).isEqualTo("5s");
            assertThat(trigger.containsKey("chance")).as(id).isFalse();
        }
        assertThat(firstEffect("blizzard")).isEqualTo(Map.of("type", AuraPotion.ID, "potions", List.of("slowness"),
            "level", 1, "duration", "3s", "radius", 3));
        assertThat(firstEffect("intimidate")).isEqualTo(Map.of("type", AuraPotion.ID, "potions", List.of("weakness"),
            "level", 1, "duration", "3s", "duration-per-level", "1s", "radius", 3));
    }

    @Test
    void theReadmeSaysAcidRainAndSandStormRollOnceASecondAndThePoisonNeverKills() throws IOException {
        assertThat(prose("README.md")).contains("So are AcidRain and SandStorm: armor that may give the same players"
            + " Poison and Blindness, on a chance rolled once a second; the poison never kills.");
        assertThat(comments(ENCHANTMENTS.resolve("acidrain.yml").toString())).contains("Each second, a chance of 5%,"
            + " 5% more with each level, to give the players within 3 blocks of the wearer who are not friends Poison I"
            + " for 4 seconds, which takes 1.5 hearts and never kills; at most once every 5 seconds.")
            .contains("the undead take no poison.");
        assertThat(comments(ENCHANTMENTS.resolve("sandstorm.yml").toString())).contains("Each second, a chance of 5%"
            + " to give the players within 3 blocks of the wearer who are not friends Blindness for 3 seconds, at most"
            + " once every 5 seconds.");
        for (Map.Entry<String, Object> key : Map.<String, Object>of("acidrain", Map.of("base", 5, "per-level", 5),
            "sandstorm", 5).entrySet()) {
            String id = key.getKey();
            assertThat(comments(ENCHANTMENTS.resolve(id + ".yml").toString())).as(id).contains("When no one is"
                + " reached, the wait is not used. Only players in clear sight of the wearer are reached").contains(
                "protection plugins decide for every other player, so no one in a region that denies PvP is reached.");
            Map<?, ?> trigger = firstTrigger(id);
            assertThat(trigger.get("trigger")).as(id).isEqualTo(BuiltInTriggers.INTERVAL);
            assertThat(trigger.get("chance")).as(id).isEqualTo(key.getValue());
            assertThat(trigger.get("cooldown")).as(id).isEqualTo("5s");
        }
        assertThat(firstEffect("acidrain")).isEqualTo(Map.of("type", AuraPotion.ID, "potions", List.of("poison"),
            "level", 1, "duration", "4s", "radius", 3));
        assertThat(firstEffect("sandstorm")).isEqualTo(Map.of("type", AuraPotion.ID, "potions", List.of("blindness"),
            "level", 1, "duration", "3s", "radius", 3));
    }

    @Test
    void theReadmeSaysRadiantFireIsShortenedByFireProtectionAndNeverSpreadsToBlocks() throws IOException {
        assertThat(prose("README.md")).contains("So is Radiant: armor that sets the same players on fire for 2"
            + " seconds, 1 second more with each level; Fire Protection shortens the fire, and it never spreads to"
            + " blocks.");
        assertThat(comments(ENCHANTMENTS.resolve("radiant.yml").toString())).contains("at most once every 5 seconds."
            + " Fire Protection shortens the fire as it shortens any fire, and a player with Fire Resistance or in"
            + " water, rain or powder snow, which put fire out, is left alone. When no one is set on fire, the wait is"
            + " not used. The fire never spreads to blocks.")
            .contains("protection plugins decide for every other player, so no one in a region that denies PvP is"
                + " reached.");
        Map<?, ?> trigger = firstTrigger("radiant");
        assertThat(trigger.get("trigger")).isEqualTo(BuiltInTriggers.INTERVAL);
        assertThat(trigger.get("cooldown")).isEqualTo("5s");
        assertThat(trigger.containsKey("chance")).isFalse();
        assertThat(firstEffect("radiant")).isEqualTo(Map.of("type", AuraFire.ID, "duration", "2s",
            "duration-per-level", "1s", "radius", 3));
    }

    /** What the file of every ally enchantment says of its {@code kind} of allies. */
    private static String allyTail(String kind) {
        return "The " + kind + " fight only the wearer's foes: the attacker, whoever else hurts the wearer or the "
            + kind + ", and players and hostile mobs the wearer hits. They never attack the wearer, friends, the"
            + " wearer's pets, armor stands, NPCs or the allies of the wearer and of friends, and protection plugins"
            + " decide for every player, pet or other mob that is not hostile. The wearer and friends cannot hurt"
            + " them. They drop nothing, change no block, ride nothing, and go when the wearer leaves, dies, changes"
            + " world or goes into creative or spectator mode, and at a restart.";
    }

    /** Checks the trigger every ally enchantment shares, and gives its effects. */
    @SuppressWarnings("unchecked")
    private static List<Object> allyEffects(String id) throws IOException {
        Map<?, ?> trigger = firstTrigger(id);
        assertThat(trigger.get("trigger")).isEqualTo(BuiltInTriggers.DAMAGE_TAKEN);
        assertThat(trigger.get("cooldown")).isEqualTo("30s");
        assertThat(trigger.containsKey("chance")).isFalse();
        assertThat((List<Object>) trigger.get("conditions")).containsExactly(Map.of("type", "damage_cause", "causes",
            List.of("entity_attack", "entity_sweep_attack", "projectile")));
        return (List<Object>) trigger.get("effects");
    }

    @Test
    void theReadmeSaysTamerWolvesAreWildAndOnlyFightFoes() throws IOException {
        assertThat(prose("README.md")).contains("calls wolves")
            .contains("They fight only the wearer's foes, drop nothing and are gone when the wearer leaves.");
        assertThat(comments(ENCHANTMENTS.resolve("tamer.yml").toString())).contains("1 wolf, 1 more with each level,"
            + " comes to fight the attacker for 30 seconds, at most once every 30 seconds. When no wolf comes, the"
            + " wait is not used. The wolves are wild and angry, never tamed, so no one can sit, feed, breed or keep"
            + " them.").contains(allyTail("wolves"));
        assertThat(allyEffects("tamer")).containsExactly(Map.of("type", Summon.ID, "mob", "wolf", "count",
            Map.of("base", 1, "per-level", 1)));
    }

    @Test
    void theReadmeSaysGuardsGolemsAreNotPlayerMade() throws IOException {
        assertThat(prose("README.md")).contains("iron golems");
        assertThat(comments(ENCHANTMENTS.resolve("guards.yml").toString())).contains("1 iron golem, 1 more with each"
            + " level, comes to fight the attacker for 30 seconds, at most once every 30 seconds. When no golem comes,"
            + " the wait is not used. The golems are not the kind players build, so they fight players who are foes;"
            + " like every iron golem, they never attack creepers. They need room 3 blocks high next to the wearer.")
            .contains(allyTail("golems"));
        assertThat(allyEffects("guards")).containsExactly(Map.of("type", Summon.ID, "mob", "iron_golem", "count",
            Map.of("base", 1, "per-level", 1)));
    }

    @Test
    void theReadmeSaysInfestationSilverfishEnterNoBlocks() throws IOException {
        assertThat(prose("README.md")).contains("endermites and silverfish");
        assertThat(comments(ENCHANTMENTS.resolve("infestation.yml").toString())).contains("3 endermites and 3"
            + " silverfish, 3 more of each with each level, come to fight the attacker for 30 seconds, at most once"
            + " every 30 seconds. When none comes, the wait is not used; on Peaceful difficulty none comes. The"
            + " silverfish never enter or break blocks.").contains(allyTail("endermites and silverfish"));
        assertThat(allyEffects("infestation")).containsExactly(
            Map.of("type", Summon.ID, "mob", "endermite", "count", Map.of("base", 3, "per-level", 3)),
            Map.of("type", Summon.ID, "mob", "silverfish", "count", Map.of("base", 3, "per-level", 3)));
        assertThat(Files.readString(Path.of("src/main/resources/lang/en.yml"))).contains("description: \"When you are"
            + " hit, 3 endermites and 3 silverfish fight your attacker for 30 seconds, 6 each at level II.\"");
    }

    @Test
    void theReadmeSaysNecromancerZombiesBreakNoDoors() throws IOException {
        assertThat(prose("README.md")).contains("zombies");
        assertThat(comments(ENCHANTMENTS.resolve("necromancer.yml").toString())).contains("2 zombies, 2 more with each"
            + " level, come to fight the attacker for 30 seconds, at most once every 30 seconds. When no zombie comes,"
            + " the wait is not used; on Peaceful difficulty none comes. The zombies are adults that do not burn in"
            + " daylight, break no doors, pick up nothing and never drown into drowned.")
            .contains(allyTail("zombies"));
        assertThat(allyEffects("necromancer")).containsExactly(Map.of("type", Summon.ID, "mob", "zombie", "count",
            Map.of("base", 2, "per-level", 2)));
    }

    @Test
    void theReadmeSaysBeeKeeperBeesStingOnce() throws IOException {
        assertThat(prose("README.md")).contains("or bees to fight the attacker");
        assertThat(comments(ENCHANTMENTS.resolve("beekeeper.yml").toString())).contains("1 bee, 1 more with each"
            + " level, comes to sting the attacker, at most once every 30 seconds. When no bee comes, the wait is not"
            + " used. Each bee stings once, poisoning on Normal and Hard difficulty as bees do, and is gone right"
            + " after; one that has not stung goes after 30 seconds. The bees enter no hive, grow no crops and call no"
            + " other bee.").contains(allyTail("bees"));
        assertThat(allyEffects("beekeeper")).containsExactly(Map.of("type", Summon.ID, "mob", "bee", "count",
            Map.of("base", 1, "per-level", 1)));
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
            + " Doctor's `projectile_friend` (see [Doctor and friends](#doctor-and-friends)).")
            .contains("Doctor heals the friends an arrow or trident reaches; see"
                + " [Doctor and friends](#doctor-and-friends).");
        assertThat(section(readme, "## Projectile enchantments")).contains("### Doctor and friends")
            .contains("Doctor follows each of its arrows and heals every friend the arrow flies through, once per"
                + " friend and shot, so the three arrows of Multishot and the extra arrows of MultiArrow heal a friend"
                + " once.")
            .contains("under the default, those players have no friends, and Doctor does nothing for them;"
                + " `/glintwork explain` says so.")
            .contains("Only players heal players. The heal is a regain-health event other plugins can change.")
            .contains("A Doctor that is switched off or denied lets the arrow hit as it would without it.");
        assertThat(section(readme, "## Write an enchantment")).contains("`projectile_launch`, `projectile_hit` and"
            + " `projectile_friend` also take `per`")
            .contains("Whatever `per` says, the projectiles of one shot reach each friend once. See"
                + " [Once per shot](#once-per-shot) for what the shipped files use.");
        assertThat(comments("src/main/resources/config.yml")).contains("Effects that harm an entity other than the"
            + " one hit spare friends, the friendly condition holds for them, and Doctor heals the friends an arrow"
            + " reaches.");
    }

    @Test
    void theProjectileSectionOfTheReadmeNamesEveryOptionOfTheProjectileEffectsWithItsDefault() throws IOException {
        String projectiles = section(read("README.md"), "## Projectile enchantments");
        EngineTypes types = ShippedTypes.of(Set.of());
        for (String id : List.of(AreaDamage.ID, MultiArrow.ID, StickyWeb.ID)) {
            assertThat(projectiles).contains("| `" + id + "` |");
            for (Option<?> option : types.effects().find(id).orElseThrow().options().options()) {
                assertThat(line(projectiles, "| `" + option.name() + "` |")).as(option.name())
                    .contains("| `" + id + "` | `" + shown(option.fallback()) + "` |");
            }
        }
        assertThat(projectiles).contains("| `radius` | `area_damage` | `3` | How far from the centre it reaches, from"
            + " 1 to " + OptionTypes.plain(Nearby.WIDEST) + " blocks |")
            .contains("| `duration` | `cobweb` | `5s` | How long a web stays, from 1 to "
                + WebLedger.LONGEST.toSeconds() + " seconds |");
    }

    @Test
    void theCombatSectionOfTheReadmeNamesEveryOptionOfTheCombatEffectsWithItsDefault() throws IOException {
        String combat = section(read("README.md"), "## Combat enchantments");
        EngineTypes types = ShippedTypes.of(Set.of());
        assertThat(combat).contains("### Combat effects");
        for (String id : List.of(AreaPush.ID, BuiltInEffects.FRIENDS_POTION, BuiltInEffects.DAMAGE_PER_FRIEND,
            DeathEffects.HEAD, DeathEffects.XP, Rage.ID, Disarm.ID, HotbarShuffle.ID, ArmorWear.ID, XpSteal.ID)) {
            assertThat(combat).contains("| `" + id + "` |");
            for (Option<?> option : types.effects().find(id).orElseThrow().options().options()) {
                assertThat(line(combat, "| `" + option.name() + "` | `" + id + "` |")).as(id + " " + option.name())
                    .contains(option.required() ? "| required |" : option.fallback() == null ? "| the duration |"
                        : "| `" + shown(option.fallback()) + "` |");
            }
        }
    }

    @Test
    void theReadmeSaysFriendsPotionReachesOnlyFriendsAndNeverTheAttackerOrTheVictim() throws IOException {
        assertThat(section(prose("README.md"), "## Combat enchantments")).contains("`area_push` spares friends around"
            + " its centre, while `friends_potion` and `damage_per_friend` count only friends; [Friends](#friends)"
            + " says who counts as one.")
            .contains("Only friends count, so for a player on no team it reaches no one besides the holder, and"
                + " `/glintwork explain` says why.")
            .contains("It never gives them to the attacker or the victim of the trigger, even a friend, so a killer who"
                + " is a friend gains nothing from a `death` trigger.")
            .contains("Each friend it gives a potion to takes one of `engine.budget.targets`; a friend who still has"
                + " enough of it, as `renew` says, takes none, and the holder takes none.")
            .contains("a harmful or neutral one, and `instant_health`, which hurts the undead, is refused when the"
                + " file loads.");
    }

    @Test
    void theReadmeSaysDamagePerFriendAddsToTheHitForEachFriendUpToMost() throws IOException {
        assertThat(section(prose("README.md"), "## Combat enchantments")).contains("`damage_per_friend` adds `amount`"
            + " to the hit for each friend within `radius` of the holder, counting at most `most` friends, so by"
            + " default a hit gains at most 4 (2 hearts). It finds friends as `friends_potion` does and never counts"
            + " the attacker or the victim of the trigger.")
            .contains("It changes the hit when the trigger fires, as `damage_add` does, so `damage_multiply` does not"
                + " multiply what it adds.");
        assertThat(section(prose("README.md"), "### When effects run")).contains("The effects that change the event"
            + " itself run when the trigger fires: `damage_multiply`, `damage_add`, `damage_per_friend`,"
            + " `damage_reduce` and `damage_cancel` on a hit");
    }

    @Test
    void theReadmeSaysDropHeadAndKillXpChangeTheDeathWhenTheKillFires() throws IOException {
        assertThat(section(prose("README.md"), "### When effects run")).contains("`smelt_drops` and `pickup_drops` on"
            + " a drop, `drop_head` and `kill_xp` on a kill.");
        assertThat(section(prose("README.md"), "## Combat enchantments")).contains("`drop_head` and `kill_xp` load"
            + " under `kill` only, `on-generated: true` included. They change the death when the trigger fires, so a"
            + " plugin that cancels the death undoes them with it.")
            .contains("It adds at most one head to a death, and none when the drops already hold that head")
            .contains("Two uses on one death do not add up: the one that gives the most XP wins. The XP of a player"
                + " killed stays as it is unless `players` is `true`.");
    }

    @Test
    void theReadmeNamesEveryDisplayOfRageAndSaysTheBossBarHidesWhenRageEnds() throws IOException {
        assertThat(line(section(read("README.md"), "## Combat enchantments"), "| `display` | `" + Rage.ID + "` |"))
            .contains("`" + Rage.ACTION_BAR + "`", "`" + Rage.BOSS_BAR + "`", "`" + Rage.NONE + "`", "Never in chat");
        assertThat(section(prose("README.md"), "## Combat enchantments")).contains("`display: boss_bar` shows that"
            + " line instead as the title of a red bar at the top of the screen, which fills as hits build rage, is"
            + " full at `hits` and hides when rage ends. `display: none` shows nothing.")
            .contains("It never writes in chat, and a mob holder is shown nothing.");
    }

    @Test
    void theReadmeSaysWhatEndsRage() throws IOException {
        assertThat(section(prose("README.md"), "## Combat enchantments")).contains("It ends `idle` after the last hit"
            + " that built it, when the holder dies or changes world, and when the holder leaves the server or, for a"
            + " mob, is removed. Damage to the holder that takes health or absorption ends it as `reset` says: with"
            + " `reset: " + Rage.ATTACKED + "`, damage another entity deals, such as a hit, an arrow, an explosion or"
            + " Thorns, while fall, fire, poison and damage the holder causes themselves leave it; with `reset: "
            + Rage.ANY + "`, any damage. A hit a shield or full resistance stops and damage a plugin cancels end"
            + " nothing.")
            .contains("When damage ends rage under `display: " + Rage.ACTION_BAR + "`, `" + BukkitRageView.LOST
                + "` shows above the hotbar.");
    }

    @Test
    void theReadmeNamesEveryLabelOfTheCombatDiagnostics() throws IOException {
        String diagnostics = section(prose("README.md"), "### Diagnostics");
        assertThat(diagnostics).contains("`/glintwork diagnostics` has a Combat section after the Projectiles section,"
            + " with these lines in order:");
        int from = 0;
        for (DiagnosticReport.Line line : CombatLines.of(new DeathStats(), new PvpStats(), new RageStore(() -> 0L),
            () -> 0)) {
            int at = diagnostics.indexOf(line.label(), from);
            assertThat(at).as(line.label()).isNotNegative();
            from = at + line.label().length();
        }
        assertThat(section(prose("README.md"), "### Protection and Folia")).contains("Its area damage counts every run"
            + " of `area_damage`, Paralyze, StormCaller and SelfDestruct included.");
    }

    @Test
    void theReadmeNamesEveryLabelOfTheMovementDiagnostics() throws IOException {
        String diagnostics = section(prose("README.md"), "### Movement and aura diagnostics");
        assertThat(diagnostics).contains("`/glintwork diagnostics` has a Movement and auras section after the Combat"
            + " section, with these lines in order:");
        int from = 0;
        for (DiagnosticReport.Line line : MovementLines.of(new IntervalStats(), () -> 0, new RepairStats(),
            new AuraStats(), new FlightStats(), () -> 0)) {
            int at = diagnostics.indexOf(line.label(), from);
            assertThat(at).as(line.label()).isNotNegative();
            from = at + line.label().length();
        }
        String plugin = read("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        int combat = plugin.indexOf(".section(\"Combat\", this::combatLines)");
        int movement = plugin.indexOf(".section(\"Movement and auras\", this::movementLines)");
        assertThat(combat).isNotNegative();
        assertThat(movement).isGreaterThan(combat).isLessThan(plugin.indexOf(".section(\"Metrics\""));
        assertThat(plugin.substring(combat + 1, movement)).doesNotContain(".section(");
    }

    @Test
    void theAllySectionDescribesEachAllyEnchantment() throws IOException {
        String allies = section(prose("README.md"), "## Ally summons");
        assertThat(allies).contains("- **Tamer.** 1 wolf, 1 more with each level, so 5 at level V, fights the attacker"
            + " for 30 seconds. The wolves are wild and angry, not tamed")
            .contains("- **Guards.** 1 iron golem, 1 more with each level, so 3 at level III, fights the attacker"
                + " for 30 seconds. They are not player-made golems, so they also fight players who are foes.")
            .contains("- **Infestation.** 3 endermites and 3 silverfish, 3 more of each with each level, so 6 and 6 at"
                + " level II, fight the attacker for 30 seconds. The silverfish never enter or break blocks. On"
                + " Peaceful difficulty none comes.")
            .contains("- **Necromancer.** 2 zombies, 2 more with each level, so 6 at level III, fight the attacker for"
                + " 30 seconds. They are adults that do not burn in daylight, break no doors, pick up nothing and never"
                + " turn into drowned.")
            .contains("- **BeeKeeper.** 1 bee, 1 more with each level, so 2 at level II, stings the attacker once.")
            .contains("their known limits are listed under [Ally known limits](#ally-known-limits).")
            .contains("Only a player in survival or adventure mode calls allies: a mob, an armor stand or a mannequin"
                + " wearing these calls none, also with `engine.mobs` on.");
        assertThat(prose("README.md")).contains("are gone when the wearer leaves. See [Ally summons](#ally-summons).");
    }

    @Test
    void theAllySectionSaysWhomAlliesFightAndWhenTheyGo() throws IOException {
        String allies = section(prose("README.md"), "## Ally summons");
        assertThat(Allies.FOE_TIME).isEqualTo(Duration.ofSeconds(30));
        assertThat(section(allies, "### Who allies fight")).contains("Allies fight only the wearer's foes. The"
            + " attacker whose hit called them is one. So, for 30 seconds, is each player, hostile mob or mob that has"
            + " the wearer as its target that hurts the wearer or one of the wearer's allies, or that the wearer hits.")
            .contains("the wearer, the wearer's own pets, the mount the wearer rides and the others on it;")
            .contains("friends (see [Friends](#friends)), and the allies of the wearer and of friends;")
            .contains("armor stands, mannequins and non-player characters")
            .contains("The wearer, friends and the animals either of them tamed cannot hurt allies");
        assertThat(section(allies, "### When allies go")).contains("It goes sooner, on the next tick, when the wearer"
            + " leaves the server, dies, goes to another world or goes into creative or spectator mode")
            .contains("its death starts no `kill` or `death` trigger")
            .contains("`engine.allies.per-player` (" + EngineSettings.DEFAULTS.alliesPerPlayer() + ") caps the allies"
                + " one player has out")
            .contains("`engine.allies.per-chunk` (" + EngineSettings.DEFAULTS.alliesPerChunk() + ") the allies of every"
                + " player called from any square of 3 by 3 chunks")
            .contains("`per-player` takes 1 to 64 and `per-chunk` 1 to 256; another value is a mistake in"
                + " `config.yml`, which keeps what it had in effect.");
        assertThat(section(allies, "### Allies and player builds")).contains("A silverfish enters no stone and wakes"
            + " no infested block, a bee grows no crop, and a zombie breaks no door.")
            .contains("An ally appears on one of " + AllyServer.SPOTS + " spots 2 blocks around the wearer")
            .contains("A refused spot is skipped for the next, and when no spot is left, no ally comes and the wait is"
                + " not used.");
    }

    @Test
    void theAllySectionNamesEveryOptionOfSummonWithItsDefault() throws IOException {
        String allies = section(read("README.md"), "## Ally summons");
        Effect type = ShippedTypes.of(Set.of()).effects().find(Summon.ID).orElseThrow();
        assertThat(type.options().options()).extracting(Option::name)
            .containsExactlyInAnyOrder("mob", "count", "lifetime", "target");
        for (Option<?> option : type.options().options()) {
            assertThat(line(allies, "| `" + option.name() + "` | `" + type.id() + "` |"))
                .as(option.name())
                .contains(option.required() ? "| required |" : "| `" + shown(option.fallback()) + "` |");
        }
        assertThat(type.triggers()).containsExactlyInAnyOrder("damage_taken", "melee_hit", "projectile_hit");
        assertThat(type.onGenerated()).isFalse();
        assertThat(allies.replaceAll("\\s+", " ")).contains("It loads under `damage_taken`, `melee_hit` and"
            + " `projectile_hit` only, never runs with `on-generated: true`");
    }

    @Test
    void theAllySectionListsItsKnownLimits() throws IOException {
        assertThat(section(section(prose("README.md"), "## Ally summons"), "### Ally known limits"))
            .contains("The ally enchantments have these limits:")
            .contains("Allies do not follow the wearer")
            .contains("Guards golems never attack creepers, as no iron golem does.")
            .contains("On Peaceful, Necromancer and Infestation call nothing")
            .contains("Kills by allies are not the wearer's")
            .contains("Under the default `protection.unhooked-pvp-check: probe`, each player, pet or other mob that is"
                + " not hostile an ally goes for is checked with a zero-damage probe from the wearer")
            .contains("While CrazyEnchantments is on the server, Glintwork stands by and no ally is called.");
    }

    @Test
    void theProtectionAndFriendsSectionsNameTheAllies() throws IOException {
        String readme = prose("README.md");
        String protection = section(read("README.md"), "\n## Protection\n").replaceAll("\\s+", " ");
        assertThat(protection).contains("| Calls allies that attack it | Each ally appears where the player may build,"
            + " through the server's spawn event, and attacks only when the rules below let an aura of the player"
            + " reach the target |")
            .contains("Tamer, Guards, Infestation, Necromancer and BeeKeeper spawn their allies only where the player"
                + " may build, and through the server's spawn event, which WorldGuard's `mob-spawning` and"
                + " `deny-spawn` flags can stop; a refused spot is skipped for the next. An ally attacks a player,"
                + " another player's pet or a mob that is not hostile only when the rules above and"
                + " `protection.unhooked-pvp-check` let an aura of its owner reach it, since region plugins see an"
                + " untamed mob and not its owner.");
        assertThat(section(readme, "## Friends")).contains("Allies that Tamer, Guards, Infestation, Necromancer and"
            + " BeeKeeper call never attack friends or their allies, and friends cannot hurt them (see"
            + " [Who allies fight](#who-allies-fight)).");
    }

    @Test
    void theReadmeNamesEveryLabelOfTheAllyDiagnostics() throws IOException {
        String diagnostics = section(prose("README.md"), "### Ally summons diagnostics");
        assertThat(diagnostics).contains("`/glintwork diagnostics` has an Ally summons section after the Movement and"
            + " auras section, with these lines in order:");
        int from = 0;
        AllyStats stats = new AllyStats();
        for (DiagnosticReport.Line line : AllyLines.of(new Allies(() -> 0L, stats), stats)) {
            int at = diagnostics.indexOf(line.label(), from);
            assertThat(at).as(line.label()).isNotNegative();
            from = at + line.label().length();
        }
        String plugin = read("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        int movement = plugin.indexOf(".section(\"Movement and auras\", this::movementLines)");
        int allies = plugin.indexOf(".section(\"Ally summons\", () -> AllyLines.of(allies, allyStats))");
        assertThat(movement).isNotNegative();
        assertThat(allies).isGreaterThan(movement).isLessThan(plugin.indexOf(".section(\"Metrics\""));
        assertThat(plugin.substring(movement + 1, allies)).doesNotContain(".section(");
    }

    @Test
    void theReadmeSaysNoTaskRunsForAPlayerWhoWearsNone() throws IOException {
        assertThat(IntervalTickets.PERIOD).isEqualTo(Duration.ofSeconds(1));
        assertThat(WornSweep.RECHECK).isEqualTo(Duration.ofSeconds(2));
        assertThat(section(prose("README.md"), "### Checked each second")).contains("`interval` fires once a second"
            + " for each player who wears or holds, in a slot where it counts, an item with an enchantment that answers"
            + " it")
            .contains("A player who wears or holds none has no check and costs nothing.")
            .contains("What a player wears is read again on join, on respawn, on a change of world, on every change of"
                + " equipment, durability included, after `/glintwork reload`, and within two seconds after a deny"
                + " permission changes, and each read starts the check or stops it. The check stops when the last such"
                + " item comes off, when its enchantment is switched off or removed at a reload, when"
                + " `glintwork.deny.<id>` withholds it, when the player leaves, and when Glintwork stands by")
            .contains("A check skips a player who is dead or in spectator mode. Mobs, armor stands and mannequins never"
                + " run `interval`, also with `engine.mobs` on.")
            .contains("When every effect of an attempt changed nothing, such as an aura that reached no one or"
                + " Commander with no friend near, its cooldown is not used")
            .contains("After the attempts it shows, under Checked each second, the latest check of each `interval`"
                + " trigger of that enchantment, and the last check that fired when that came before it.");
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        assertThat(lang.getString("command.explain.checks")).contains("Checked each second");
        assertThat(line(read("README.md"), "| `/glintwork explain <player> <enchantment>` |"))
            .contains("and for one checked each second its latest check and the last that fired |");
        assertThat(section(prose("README.md"), "## Write an enchantment")).contains("`interval` has no event: it fires"
            + " once a second for a player who wears or holds the item in a slot where it counts. See"
            + " [Checked each second](#checked-each-second).");
    }

    @Test
    void theMovementSectionSaysWhatMovingMeans() throws IOException {
        Condition moving = ShippedTypes.of(Set.of()).conditions().find("moving").orElseThrow();
        assertThat(moving.triggers()).containsExactly(BuiltInTriggers.INTERVAL);
        assertThat(section(prose("README.md"), "### Moving")).contains("`moving` holds when the wearer moved on their"
            + " own since the check a second before:")
            .contains("They moved at least `blocks`, " + shown(fallback(moving, "blocks")) + " by default, from where"
                + " they stood at that check, climbing and falling included.")
            .contains("They steered: a movement key or jump was pressed at the check, they sprinted, glided or swam, or"
                + " they turned the view by half a degree or more since the check before.")
            .contains("They ride nothing: a horse, a boat, a minecart, a pig and a strider all count as riding.")
            .contains("They turned the view within `turned-within`, " + ((Duration) fallback(moving, "turned-within"))
                .toMinutes() + " minute by default.")
            .contains("They moved no more than " + OptionTypes.plain(MotionTracker.TELEPORT) + " blocks, since a"
                + " longer move counts as a teleport, in the same world.")
            .contains("So walking, running, swimming, climbing and gliding count, while standing still, riding, being"
                + " carried by a water stream or a bubble column without steering, and a key held down by a weight for"
                + " more than a minute do not.");
        for (String id : List.of("nursery", "implants", "hellforged")) {
            assertThat(entries(id, "conditions")).as(id).contains(Map.of("type", "moving"));
        }
    }

    @Test
    void theReadmeSaysHellForgedRepairsOnlyItsCarriers() throws IOException {
        YamlConfiguration file;
        try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve("hellforged.yml"))) {
            file = YamlConfiguration.loadConfiguration(reader);
        }
        assertThat(file.getInt("max-level")).isEqualTo(4);
        assertThat(file.getStringList("groups")).containsExactly("damaged_items");
        assertThat(firstTrigger("hellforged").get("chance")).isEqualTo(Map.of("base", 5, "per-level", 5));
        String movement = section(prose("README.md"), "## Movement and auras");
        assertThat(section(movement, "### Nursery, Implants and HellForged")).contains("**HellForged.** On any item"
            + " that wears out, while the wearer moves, each check may give durability back to every worn or held item"
            + " that carries it in a slot where it counts: 1 point at level I and 1 more with each level, each item at"
            + " the level it holds itself. The chance is 5% of the checks at level I and 5% more with each level, so"
            + " 20% at level IV, rolled once a check at the highest level the player has.")
            .contains("HellForged repairs only the items that carry it: an item without it is never repaired, whatever"
                + " else the player wears, and it needs no other enchantment, Angel included. It leaves alone an"
                + " unbreakable item, an item that has lost no durability and the items of a player in creative or"
                + " spectator mode, and it gives an item at most what it has lost.")
            .contains("so an item another plugin put in the slot in between is left alone. An armor stand, a mannequin"
                + " or an item frame holding a HellForged item repairs nothing.");
        assertThat(section(movement, "### Movement and aura known limits")).contains("HellForged repairs only the"
            + " items that carry it, so the rest of a kit wears down as usual.");
    }

    @Test
    void theReadmeWingsSectionMatchesTheShippedFileAndLines() throws IOException {
        Map<?, ?> flight = entries("wings", "effects").getFirst();
        assertThat(flight.get("type")).isEqualTo(Flight.ID);
        assertThat(flight.get("worlds")).isEqualTo(List.of("world"));
        assertThat(flight.get("regions")).isEqualTo(List.of());
        assertThat(flight.get("enemy-radius")).isEqualTo(25);
        assertThat(flight.get("warning")).isEqualTo("3s");
        assertThat(firstTrigger("wings").keySet().stream().map(String::valueOf).toList())
            .doesNotContain("chance", "cooldown", "conditions");
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        assertThat(lang.getString(BukkitFlightView.WARNING)).isEqualTo("<red>An enemy is near. Your flight ends in"
            + " <seconds>s.");

        String wings = section(prose("README.md"), "## Wings");
        assertThat(wings).contains("As shipped, Wings flies in the world named `world` only",
            "within 25 blocks and in clear sight", "`An enemy is near. Your flight ends in 3s.`",
            "the flight ends 3 seconds later", "`" + BukkitFlightView.WARNING + "`", "`" + BukkitFlightView.ENDED + "`",
            "`" + BukkitFlightView.LEFT + "`", "`" + Flight.BYPASS + "`", "takes no `chance`, `cooldown` or"
                + " `conditions`");
    }

    @Test
    void theReadmeSaysAurasReachPlayersOnlyAndSpareFriends() throws IOException {
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        List<String> auras = new ArrayList<>();
        for (String id : shipped()) {
            List<Map<?, ?>> effects = entries(id, "effects");
            if (effects.stream().anyMatch(effect -> List.of(AuraPotion.ID, AuraFire.ID).contains(effect.get("type")))) {
                auras.add(lang.getString("enchant." + id + ".name"));
                for (Map<?, ?> effect : effects) {
                    assertThat(effect.containsKey("foes")).as(id).isFalse();
                    assertThat(effect.get("radius")).as(id).isEqualTo(3);
                }
                assertThat(firstTrigger(id).get("cooldown")).as(id).isEqualTo("5s");
            }
        }
        assertThat(auras).containsExactlyInAnyOrder("AcidRain", "Blizzard", "Intimidate", "Radiant", "SandStorm");
        EngineTypes types = ShippedTypes.of(Set.of());
        for (String id : List.of(AuraPotion.ID, AuraFire.ID)) {
            assertThat(fallback(types.effects().find(id).orElseThrow(), "foes")).as(id).isEqualTo(Aura.PLAYERS);
        }
        String reach = section(prose("README.md"), "### Who auras reach");
        assertThat(reach).contains("Blizzard, Intimidate, AcidRain, SandStorm and Radiant are armor that acts on the"
            + " players within 3 blocks of the wearer who are not friends, at most once every 5 seconds:")
            .contains("With the shipped `foes: " + Aura.PLAYERS + "`, an aura reaches players only: every other entity"
                + " is passed over before anything about it is read, so a mob farm, a trading hall or an animal pen"
                + " next to a wearer costs nothing.")
            .contains("| Players in clear sight of the wearer who are not friends | yes | yes | yes |")
            .contains("| Villagers, animals, golems and other players' pets | no | no | yes |")
            .contains("| Friends (see [Friends](#friends)), players in creative or spectator mode, and players the"
                + " wearer cannot see | no | no | no |")
            .contains("| Non-player characters, such as a Citizens shopkeeper, and players with `" + Aura.BYPASS
                + "` | no | no | no |")
            .contains("| Armor stands and mannequins | no | no | no |")
            .contains("a WorldGuard region that denies PvP stops it on a player inside the region, and on every player"
                + " while the wearer stands inside it.")
            .contains("A player who already has as much of an aura is passed over before anything is asked")
            .contains("Each entity an aura reaches takes one of `engine.budget.targets` and gives it back when nothing"
                + " changed, so players passed over never use up the budget of others.");
        assertThat(section(prose("README.md"), "### When effects run")).contains("`repair` reports it when it repairs"
            + " nothing, and `aura_potion` and `aura_fire` when they reach no one");
    }

    @Test
    void theMovementSectionNamesEveryOptionOfTheMovementEffectsWithItsDefault() throws IOException {
        String movement = section(read("README.md"), "## Movement and auras");
        EngineTypes types = ShippedTypes.of(Set.of());
        for (EngineType type : List.<EngineType>of(types.conditions().find("moving").orElseThrow(),
            types.conditions().find("food_below").orElseThrow(), types.effects().find(Repair.ID).orElseThrow(),
            types.effects().find(AuraPotion.ID).orElseThrow(), types.effects().find(AuraFire.ID).orElseThrow())) {
            assertThat(type.options().options()).as(type.id()).isNotEmpty();
            for (Option<?> option : type.options().options()) {
                assertThat(line(movement, "| `" + option.name() + "` | `" + type.id() + "` |"))
                    .as(type.id() + " " + option.name())
                    .contains(option.required() ? "| required |" : "| `" + shown(option.fallback()) + "` |");
            }
        }
        assertThat(types.conditions().find(Repair.REPAIRABLE).orElseThrow().options().options()).isEmpty();
        assertThat(movement.replaceAll("\\s+", " ")).contains("`repairable` has no options")
            .contains("`repair` gives each such item `amount` at the level that item holds, at most what it has lost,"
                + " and loads under `interval` only.");
        assertThat(movement).contains("| `radius` | `aura_potion` | `3` | How far from the wearer it reaches, from 1"
            + " to " + OptionTypes.plain(Nearby.WIDEST) + " blocks |")
            .contains("| `duration` | `aura_fire` | required | How long the fire lasts, "
                + BuiltInEffects.LONGEST_FIRE.toMinutes() + " minutes at most; Fire Protection shortens it as it"
                + " shortens any fire |");
    }

    @Test
    void theMovementSectionListsItsKnownLimits() throws IOException {
        String movement = section(prose("README.md"), "## Movement and auras");
        assertThat(movement).contains("Their known limits are listed under"
            + " [Movement and aura known limits](#movement-and-aura-known-limits).");
        long held = ProbeCache.AURA_DENIED_HELD.toSeconds();
        assertThat(section(movement, "### Movement and aura known limits"))
            .contains("The movement and aura enchantments have these limits:")
            .contains("`moving` needs a turn of the view within the last minute by default")
            .contains("Riding never counts as moving, horses included")
            .contains("The chances are rolled once a second, not on each step as in CrazyEnchantments")
            .contains("Only players run these enchantments: a mob, an armor stand or a mannequin wearing them does"
                + " nothing, also with `engine.mobs` on.")
            .contains("Under the default `protection.unhooked-pvp-check: probe`, each player an aura reaches is checked"
                + " with a zero-damage probe (see [Protection](#protection)), which combat-tag plugins may count as a"
                + " hit between the wearer and that player each time the aura acts.")
            .contains("A cancelled probe for an aura is kept for " + held + " seconds, so the message comes about once"
                + " every " + held + " seconds for each such player near the wearer, and an aura can stay off a player"
                + " for up to " + held + " seconds after they leave the region.")
            .contains("whether that flag stops an aura between two connected players is untested")
            .contains("With `protection.unhooked-pvp-check: allow`, auras reach players in regions that deny PvP")
            .contains("The probe answers of every effect share " + ProbeCache.MOST + " places, and a cancelled answer"
                + " for an aura keeps its place for " + held + " seconds")
            .contains("On Folia, the auras, Commander and Angel never reach a player in a part of the world another"
                + " thread runs")
            .contains("Commander's Haste and Angel's Regeneration last up to 16 seconds after a friend walks away.")
            .contains("Members of a scoreboard team with friendly fire on are not friends by default, so auras reach"
                + " them; `relations.scoreboard-teams: all` makes every team friends")
            .contains("Radiant's fire hurts as any fire does")
            .contains("Implants sets the food level directly, as FeedMe and Nutrition do, so no food level change event"
                + " fires")
            .contains("only its latest check and the last that fired, for at most " + TraceLog.CHECKED + " such"
                + " triggers a player.")
            .contains("While CrazyEnchantments is on the server, Glintwork stands by and no check runs");
        assertThat(read("src/main/resources/config.yml")).contains("  unhooked-pvp-check: probe",
            "  scoreboard-teams: friendly-fire-off");
        assertThat(firstEffect("commander").get("duration")).isEqualTo("16s");
    }

    @Test
    void theProtectionSectionNamesWhatAurasAsk() throws IOException {
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        List<String> potions = new ArrayList<>();
        List<String> fires = new ArrayList<>();
        for (String id : shipped()) {
            for (Map<?, ?> effect : entries(id, "effects")) {
                if (AuraPotion.ID.equals(effect.get("type"))) {
                    potions.add(lang.getString("enchant." + id + ".name"));
                } else if (AuraFire.ID.equals(effect.get("type"))) {
                    fires.add(lang.getString("enchant." + id + ".name"));
                }
            }
        }
        assertThat(potions).containsExactlyInAnyOrder("AcidRain", "Blizzard", "Intimidate", "SandStorm");
        assertThat(fires).containsExactly("Radiant");
        assertThat(ProbeCache.ALLOWED_HELD).isEqualTo(Duration.ofSeconds(1));
        assertThat(ProbeCache.DENIED_HELD).isEqualTo(Duration.ofSeconds(5));
        String protection = section(read("README.md"), "## Protection\n").replaceAll("\\s+", " ");
        assertThat(protection).contains("The first three rules also stop fire on another entity before its event"
            + " fires, and for the fire of an aura, such as Radiant's, `protection.unhooked-pvp-check` decides next,"
            + " before the event.")
            .contains("an allowed answer is kept for one second and a cancelled one for five. A cancelled answer for an"
                + " aura is kept for " + ProbeCache.AURA_DENIED_HELD.toSeconds() + " seconds, apart from the answers"
                + " for other effects between the same two, which keep their five.")
            .contains("Blizzard, AcidRain, SandStorm and Intimidate ask the rules above for each player they reach, and"
                + " Radiant asks them and then fires the server's fire event for each; see"
                + " [Who auras reach](#who-auras-reach). Nursery, Implants, HellForged, Commander and Angel act only on"
                + " the wearer, the wearer's own items or friends, and give only what helps, so none of them asks.");
    }

    @Test
    void theCombatSectionOfTheReadmeSaysWhatEachKeyReachesAndSpares() throws IOException {
        for (String id : List.of("paralyze", "stormcaller", "battlecry", "selfdestruct", "rage")) {
            List<Object> foes = new ArrayList<>();
            for (Map<?, ?> effect : entries(id, "effects")) {
                if (effect.containsKey("foes")) {
                    foes.add(effect.get("foes"));
                }
            }
            assertThat(foes).as(id).containsExactly(AreaDamage.HOSTILE);
        }
        for (String id : List.of("disarmer", "disorder", "demonforged", "skillswipe")) {
            assertThat(entries(id, "conditions")).as(id)
                .containsExactly(Map.of("type", "target_type", "types", List.of("player")));
        }
        String combat = section(prose("README.md"), "## Combat enchantments");
        assertThat(section(combat, "### Lightning and pushes")).contains("the holder, statues, the holder's pets and"
            + " mount, friends, whatever stands behind a block, and villagers, animals, other players' pets and named"
            + " or leashed mobs that do not attack the holder are spared. With `foes: all` in the file they reach"
            + " villagers and animals too.")
            .contains("Around the holder, BattleCry pushes whom Paralyze and StormCaller strike around the victim or"
                + " the attacker, and leaves whom they spare. With `foes: all` in the file it pushes villagers and"
                + " animals too.");
        assertThat(section(combat, "### Kills and deaths")).contains("With `foes: all` in the file it reaches"
            + " villagers and animals too.");
        assertThat(section(combat, "### Rage")).contains("with `foes: all` in the file villagers and animals count"
            + " too.");
        assertThat(section(combat, "### Hits on players")).contains("Disarmer, Disorder, DemonForged and SkillSwipe act"
            + " only on the player a hit struck, and only once the hit stands: never on an armor stand, a mannequin, a"
            + " mob, a villager or a non-player character such as a Citizens shopkeeper, and never on anyone nearby.")
            .contains("Protection plugins decide on the hit itself: a hit that a plugin or a region cancels changes"
                + " nothing, and a hit that stands is not checked again for the player it struck (see"
                + " [Protection](#protection)). Friends are not spared.")
            .contains("None of the four ever drops an item: Disarmer and Disorder move items only inside the player's"
                + " own inventory, DemonForged wears a piece down as the server wears armor, and SkillSwipe moves"
                + " points from one bar to the other.")
            .contains("A mob that holds a Disarmer, Disorder or DemonForged weapon while `engine.mobs` is on uses it on"
                + " players too; SkillSwipe needs a player holder.");
        assertThat(prose("README.md")).contains("Each entity Boom and Lightning reach besides the one struck is a"
            + " damage event from the player, as a hit is. So is each entity Paralyze and StormCaller reach besides the"
            + " one a hit struck, and each entity the blast of SelfDestruct reaches, with the holder as the attacker."
            + " BattleCry asks the rules above before it pushes each entity besides the one a hit struck. Disarmer,"
            + " Disorder, DemonForged and SkillSwipe act only on the player a hit that stands struck, and Rage,"
            + " Leadership, Headless, Decapitation, Inquisitive, Recover, Charge and Revenge only change a hit or the"
            + " drops of a death or give helpful potion effects, so none of them asks.");
    }

    @Test
    void theReadmeSaysAFarKillerChangesNoDropOnFolia() throws IOException {
        String readme = prose("README.md");
        assertThat(section(readme, "### Kills and deaths")).contains("On Folia, a killer in a part of the world"
            + " another thread runs gets the kill on its own thread once the death stands, and is not the `attacker`"
            + " of the death. Recover and Charge give their potion effects then, but Headless, Decapitation and"
            + " Inquisitive change no drop and no XP, since the death has dropped them by then, and"
            + " `/glintwork explain` says so. SelfDestruct still blasts around the wearer and never reaches that"
            + " killer. A killer who died or left the server first gets nothing.");
        assertThat(section(readme, "### Known limits")).contains("On Folia, a killer in a part of the world another"
            + " thread runs changes no drop and no XP, so Headless, Decapitation and Inquisitive do nothing for that"
            + " kill; see [Kills and deaths](#kills-and-deaths).");
        assertThat(new DeathStats().lines()).extracting(DiagnosticReport.Line::label)
            .contains("Kills handled after the death", "Far kills lost");
        assertThat(section(readme, "### Diagnostics")).contains("Kills handled after the death counts the kills of a"
            + " killer in another part of the world on Folia, Far kills lost those whose killer left or died first");
    }

    @Test
    void theReadmeNamesTheDeathLimitsOfStackersAndGraves() throws NoSuchMethodException, IOException {
        EventPriority death = TriggerListener.class.getMethod("onDeath", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class).priority();
        assertThat(section(prose("README.md"), "### Known limits")).contains("A mob stacker that cancels a death and"
            + " drops the loot itself, as for one mob of a stack, leaves that death without a head, extra XP and the"
            + " effects of `kill` and `death` when it cancels before Glintwork handles the death, at the " + death
            + " priority of the death event. One that cancels later and drops the loot and XP the event holds drops"
            + " the head and the extra XP Glintwork added, while the waiting effects of `kill` and `death` do not run,"
            + " and `/glintwork diagnostics` counts the death under Deaths revived after a change. A stacker that"
            + " multiplies the drops of a death after Glintwork added a head may multiply the head too.")
            .contains("A graves plugin that empties the inventory of a player who died before Glintwork handles the"
                + " death, at the " + death + " priority of the death event, leaves nothing for `death` to read, so"
                + " Revenge and SelfDestruct do nothing, and a head Headless or Decapitation adds for that death drops"
                + " at the body instead of going into the grave. Whether common graves plugins do so is untested.")
            .contains("Under keepInventory a head still drops where the player died, while the rest of the inventory"
                + " is kept.")
            .contains("SelfDestruct cannot tell which mobs were attacking the wearer, since the server stops reporting"
                + " what a mob attacks once the wearer has died, so it spares a named or leashed mob, an iron golem"
                + " or a tamed wolf that was attacking the wearer, as it spares them when they were not.");
    }

    @Test
    void theCombatSectionOfTheReadmeListsItsKnownLimits() throws IOException {
        String combat = section(prose("README.md"), "## Combat enchantments");
        assertThat(combat).contains("Their known limits are listed under [Known limits](#known-limits).");
        assertThat(section(combat, "### Known limits")).contains("The combat enchantments have these limits:")
            .contains("An enchantment on several items tests its conditions only on the item that holds its highest"
                + " level, so a condition only another of those items meets does not count")
            .contains("BattleCry's push takes the place of the sideways knockback of the hit, so a sprinting hit, or"
                + " Knockback another plugin put on the axe, knocks the victim no farther than the push, and knockback"
                + " resistance does not lessen it.")
            .contains("StormCaller worn in an AFK spot of a mob farm kills the mobs with the wearer's credit, so they"
                + " drop the XP and the loot of a player kill, as with Thorns, up to `engine.budget.targets` mobs a"
                + " strike.")
            .contains("An entity hurt in the last half second, such as an attacker the wearer just hit, takes from"
                + " Paralyze, StormCaller and SelfDestruct only the part of their 5 damage above what it took then")
            .contains("Each entity BattleCry pushes besides the victim is checked, under the default"
                + " `protection.unhooked-pvp-check: probe`, with a zero-damage probe (see [Protection](#protection)),"
                + " which combat-tag plugins may count as a hit between the holder and a player pushed.")
            .contains("The lightning bolt of Paralyze and StormCaller is only a look but still thunders for the players"
                + " nearby, often in a busy fight or a mob farm. `look: none` in the file shows no bolt and plays no"
                + " thunder.")
            .contains("Leadership, Charge and Revenge find friends only through scoreboard teams, and Glintwork reads"
                + " no party, clan or faction plugin.")
            .contains("On Folia, the entities and friends near a fight in a part of the world another thread runs are"
                + " left out, and `/glintwork explain` says so.")
            .contains("Disorder moves an item another plugin keeps in a hotbar slot, such as a lobby compass or a menu"
                + " item, as it moves any other.")
            .contains("A piece Disarmer moves still protects against the hit that moved it, because the server counted"
                + " the armor before Glintwork acts, and it takes none of that hit's wear.")
            .contains("SkillSwipe writes the level and the bar directly, so no experience change event fires. The"
                + " server fires its level change event on the player's next tick when the level changed")
            .contains("Only Curse of Binding keeps a piece from Disarmer; a datapack enchantment that keeps armor on"
                + " the same way is not read.")
            .contains("A mob that holds a Disarmer, Disorder, DemonForged or Rage weapon while `engine.mobs` is on"
                + " reaches players in a WorldGuard region that denies `pvp` but lets mobs hurt players")
            .contains("A player on a modified client who fights with a container open is never disarmed or"
                + " shuffled; a vanilla client cannot attack with a container open.")
            .contains("Two enchantments of your own that both use `rage` on one weapon each multiply the hit and each"
                + " build rage.")
            .contains("Damage another plugin deals as the player's own attack, such as a skill of a skills plugin,"
                + " starts `melee_hit` as a hit does, so Rage multiplies it and it builds rage")
            .contains("A foe's Thorns, or Cactus on its armor, ends the holder's rage when it hurts the holder, as"
                + " damage another entity deals does under `reset: " + Rage.ATTACKED + "`.")
            .contains("Rage counts every hit that hurts a foe, charged or not, so quick clicks across a crowd of mobs"
                + " build it to the full " + firstEffect("rage").get("hits") + " hits in five clicks.")
            .contains("takes turns with the rage line there; set `display: " + Rage.BOSS_BAR + "` or `display: "
                + Rage.NONE + "` in the file.")
            .contains("Whether an ender dragon kill drops its head, where the head lands and whether Inquisitive"
                + " multiplies its XP is untested.");
        assertThat(read("src/main/resources/config.yml")).contains("  mobs: true", "  unhooked-pvp-check: probe");
        assertThat(read("src/main/resources/heads.yml")).contains("  ender_dragon: {head: dragon_head}");
    }

    @Test
    void theFriendsSectionNamesTheKeysThatCountFriends() throws IOException {
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        List<String> counting = new ArrayList<>();
        for (String id : shipped()) {
            if (entries(id, "effects").stream().anyMatch(effect -> List.of(BuiltInEffects.FRIENDS_POTION,
                BuiltInEffects.DAMAGE_PER_FRIEND).contains(effect.get("type")))) {
                counting.add(lang.getString("enchant." + id + ".name"));
            }
        }
        assertThat(counting).containsExactlyInAnyOrder("Angel", "Charge", "Commander", "Leadership", "Revenge");
        String friends = section(prose("README.md"), "## Friends");
        assertThat(friends).contains("Leadership, Charge, Revenge, Commander and Angel count only friends: Leadership"
            + " adds to the wearer's hit for each friend nearby, Charge gives the killer and the killer's friends"
            + " nearby Speed, Revenge gives potion effects to the friends near a holder who died, Commander gives the"
            + " friends near the wearer Haste, and Angel gives them Regeneration. For a player without friends, such"
            + " as one on no team, Charge speeds up the killer alone and the others do nothing, and `/glintwork"
            + " explain` says why; see [Friends nearby](#friends-nearby) and"
            + " [Commander and Angel](#commander-and-angel).")
            .contains("fire, pushes such as BattleCry's, pulls, launches,")
            .contains("BattleCry pushes and spares as area damage does.");
        assertThat(firstEffect("battlecry").get("type")).isEqualTo(AreaPush.ID);
    }

    @Test
    void theProjectileSectionOfTheReadmeNamesEveryValueOfPerAndItsDefaults() throws IOException {
        String projectiles = section(read("README.md"), "## Projectile enchantments");
        for (Option<String> per : List.of(BuiltInTriggers.PER_HIT, BuiltInTriggers.PER_LAUNCH,
            BuiltInTriggers.PER_FRIEND)) {
            assertThat(per.type().expected().split(", | or ")).isNotEmpty()
                .allSatisfy(value -> assertThat(projectiles).contains("| `" + value + "` |"));
        }
        assertThat(BuiltInTriggers.PER_FRIEND.fallback()).isEqualTo(BuiltInTriggers.PER_HIT.fallback());
        assertThat(line(projectiles, "| `" + BuiltInTriggers.PER_HIT.fallback() + "` |"))
            .contains("| `projectile_hit`, `projectile_friend` (the default there) |");
        assertThat(line(projectiles, "| `" + BuiltInTriggers.PER_LAUNCH.fallback() + "` |"))
            .contains("`projectile_launch` (the default there) |");
        assertThat(line(projectiles, "| `shot` |")).contains("| all three |");
        assertThat(prose("README.md")).contains("Boom, Lightning, Sticky-Shot and MultiArrow act at most once per"
            + " shot, and only for the projectile the shot began with, which is the middle arrow of Multishot");
    }

    @Test
    void theProjectileSectionOfTheReadmeGivesTheNumbersOfTheShippedFiles() throws IOException {
        String projectiles = section(prose("README.md"), "## Projectile enchantments");
        Map<?, ?> boom = firstEffect("boom");
        Map<?, ?> lightning = firstEffect("lightning");
        double hearts = ((Number) boom.get("amount")).doubleValue() / 2;
        assertThat(lightning.get("amount")).isEqualTo(boom.get("amount"));
        assertThat(List.of(boom.get("foes"), lightning.get("foes"))).containsOnly("hostile");
        assertThat(projectiles).contains("may deal " + boom.get("amount") + " damage (" + OptionTypes.plain(hearts)
            + " hearts) to what it struck and to the hostile mobs and players within " + boom.get("radius")
            + " blocks of where it struck")
            .contains("**Lightning.** The same within " + lightning.get("radius") + " blocks")
            .contains("| Entity | `foes: hostile` (shipped) | `foes: all` |")
            .contains("may leave a cobweb for " + Duration.parse("PT" + firstEffect("sticky_shot").get("duration"))
                .toSeconds() + " seconds")
            .contains("fanned out " + firstEffect("multiarrow").get("spread") + " degrees apart");
    }

    @Test
    void theProjectileSectionOfTheReadmeSaysWhatTheEntityStruckTakesAndThatNeutralMobsCount() throws IOException {
        String table = section(read("README.md"), "### Who Boom and Lightning reach");
        assertThat(line(table, "| What the projectile struck")).isEqualTo("| What the projectile struck, also when it"
            + " is kept or a friend | yes, when this column reaches its kind, unless it is the shooter | yes, unless a"
            + " statue, the shooter or the shooter's own |");
        assertThat(line(table, "| Friends ")).startsWith("| Friends (see [Friends](#friends)) besides the one struck,");
        assertThat(line(table, "| Hostile mobs")).startsWith("| Hostile mobs, neutral ones such as zombified piglins,"
            + " piglins, endermen and spiders included |");
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("The first row is what the"
            + " projectile struck, which takes the damage as part of its hit; the other rows are the entities around"
            + " it.")
            .contains("A neutral mob the damage reaches turns on the shooter as after a hit, and zombified piglins and"
                + " piglins call the others near them.")
            .contains("Hostile mobs include neutral ones such as spiders, which an extra arrow angers as any arrow"
                + " does; an enderman teleports away from it as from any arrow.")
            .doesNotContain("endermen and spiders, which an extra arrow angers")
            .contains("A web holds a mob or a player that falls into it, and its fall starts again below the web, so a"
                + " mob falling down a farm's drop shaft through a web takes only the fall below it.");
        assertThat(comments("src/main/resources/enchantments/boom.yml")).contains("Hostile mobs include zombified"
            + " piglins, piglins, endermen and spiders, which it angers as a hit does.");
        assertThat(comments("src/main/resources/enchantments/lightning.yml")).contains("It reaches and angers the mobs"
            + " boom.yml names and spares what boom.yml spares.");
    }

    @Test
    void theReadmeSaysWhereAreaDamageFindsItsCentreAndWhatReachesTheEntitiesAroundAFriend() throws IOException {
        String projectiles = section(read("README.md"), "## Projectile enchantments");
        assertThat(line(projectiles, "| `at` | `area_damage` |")).isEqualTo("| `at` | `area_damage` | `place` | The"
            + " centre: `place`, or a target: `self`, `victim` or `attacker`. `place` is the victim of `melee_hit`,"
            + " where the projectile is under `projectile_hit` and `projectile_friend`, and the victim of `kill` or"
            + " `fish`. The entity at the centre is knocked away from the holder, the others away from the centre |");
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("`area_damage` loads under any"
            + " trigger, but it needs a centre. Under a trigger with no place and no victim, such as `damage_taken` or"
            + " `block_break`, `at: place` does nothing and `/glintwork explain` says so; use `at: self` there, or"
            + " `at: attacker` under `damage_taken`.")
            .contains("A harmful effect on the friend leaves them unharmed, because friends are spared, but"
                + " `area_damage`, and `lightning` with a `radius`, still reach the foes around them.");
        assertThat(prose("README.md")).contains("Around their target or centre, neither reaches the entities listed"
            + " under [Friends](#friends), which also says what the entity a hit struck takes. `lightning` with a"
            + " `radius` reaches every other living entity around its target, villagers and animals included, as"
            + " `area_damage` does with `foes: all`.");
        assertThat(section(prose("README.md"), "## Friends")).contains("Around their centre, lightning and area damage"
            + " never reach armor stands, mannequins, the player's own pets, the mount they ride or the others on it,"
            + " or an entity with a block between it and the centre. They leave mobs there that are named, leashed,"
            + " in a boat or a minecart, converting, or hostile and kept from despawning, unless the mob attacks the"
            + " player. Lightning strikes the entity a hit struck when it is the target, and area damage reaches a"
            + " friend or such a mob that a hit struck when `foes` reaches its kind.");
    }

    @Test
    void theProjectileSectionOfTheReadmeSaysWhatProtectionDoes() throws IOException {
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("With WorldGuard, a spot where"
            + " the player may not build (not a member of the region, or its `build` flag) gets no web and no"
            + " message.")
            .contains("Where the player may build, a `block-place` deny flag stops the web through WorldGuard's own"
                + " event, which shows its message.")
            .contains("A spot under spawn protection gets no web.")
            .contains("A web that protection refuses costs nothing from `engine.budget.blocks`.")
            .contains("Every entity besides the one struck takes real damage with the shooter as the attacker, so"
                + " WorldGuard's flags, claim plugins and combat-tag plugins decide as for a hit")
            .contains("On Folia, a hit starts nothing when another thread runs the part of the world the shooter is"
                + " in; `/glintwork diagnostics` counts it as a hit far from the shooter in its Projectiles section");
        assertThat(new ProjectileStats().lines()).extracting(DiagnosticReport.Line::label)
            .contains("Shots", "Hits far from the shooter", "Landings", "Turns", "Extra arrows", "Area damage", "Webs",
                "Friends");
    }

    @Test
    void theProjectileSectionOfTheReadmeKeepsWebsAwayFromChorusPlantsAndPistonHeads() throws IOException {
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("never beside a cactus, which"
            + " would break, never above, below or beside a chorus plant or a chorus flower, which could break with the"
            + " part of the plant above it, never in front of an observer, which would pulse, and never beside a"
            + " piston, a sticky piston, a piston head, a dispenser or a dropper, which a web placed or removed beside"
            + " it could fire.");
        assertThat(comments("src/main/resources/enchantments/sticky_shot.yml")).contains("never above farmland or a"
            + " dirt path, beside a cactus, a chorus plant or a chorus flower, in front of an observer or beside a"
            + " piston, a sticky piston, a piston head, a dispenser or a dropper");
    }

    @Test
    void theProjectileSectionOfTheReadmeSaysWebsAreAlwaysRemovedAndDropNothing() throws IOException {
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("Every web is removed after"
            + " its time. Its record is kept in the chunk itself, so a web whose chunk unloaded, or one that was there"
            + " when the server stopped or crashed, is removed when its chunk loads again")
            .contains("Glintwork removes a web only while it is still a cobweb and still its own: a cobweb a player"
                + " placed where a web was, and a block that took its place, stay.")
            .contains("A web never drops string or a cobweb: not when a player breaks it, and not when a piston,"
                + " water, lava, a wither or a command in `destroy` mode destroys it.")
            .contains("While " + WebLedger.MOST + " webs wait, no new web is placed.");
    }

    @Test
    void theProjectileSectionOfTheReadmeSaysMultiArrowsExtraArrowsPassThroughBuilds() throws IOException {
        assertThat(section(prose("README.md"), "## Projectile enchantments")).contains("they strike only foes:"
            + " players who are not friends, hostile mobs nobody keeps and mobs attacking the shooter")
            .contains("They fly through everything else: the shooter, friends, villagers, animals, golems, pets,"
                + " zombified piglins that are not angry and piglins that do not attack the shooter (a hit would turn"
                + " them and the others near them on the shooter), named and leashed mobs, mobs in a boat or a"
                + " minecart, converting mobs (such as a zombie villager being cured or a skeleton freezing into a"
                + " stray), hostile mobs kept from despawning (such as one that picked up an item), armor stands,"
                + " mannequins, item frames, paintings, leash knots, end crystals, boats and minecarts.")
            .contains("On a block they stick without effect: no TNT is primed, no campfire or candle lit, no decorated"
                + " pot or chorus flower broken, no bell rung and no target block powered. No sculk sensor, sculk"
                + " shrieker or warden hears them land.")
            .contains("They vanish one tick after they stick, and one left in a block when its chunk unloaded or the"
                + " server stopped in that tick vanishes on its first tick once its chunk loads again.");
    }

    @Test
    void theProjectileSectionOfTheReadmeSaysHowAnExistingServerWidensTheBowEnchantments() throws IOException {
        String projectiles = section(prose("README.md"), "## Projectile enchantments");
        assertThat(projectiles).contains("### Crossbows and tridents on an existing server")
            .contains("Glintwork writes each of its files once, so a server that ran an earlier build keeps its own"
                + " and these five stay on bows until you change their line to groups: [bow, crossbow, trident] and"
                + " run `/glintwork reload`.")
            .contains("delete it and its line in `plugins/Glintwork/" + Catalog.RECEIVED + "`; the next start"
                + " writes the new one.");
        for (String id : List.of("venom", "icefreeze", "sniper", "piercing", "pull")) {
            assertThat(projectiles).contains("`" + id + ".yml`");
        }
    }

    @Test
    void everyLinkToASectionOfTheReadmeNamesOneOfItsHeadings() throws IOException {
        Set<String> anchors = new TreeSet<>();
        boolean code = false;
        for (String line : Files.readAllLines(Path.of("README.md"))) {
            if (line.startsWith("```")) {
                code = !code;
            } else if (!code && line.matches("#{1,6} .+")) {
                anchors.add(line.replaceFirst("^#+ ", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 _-]", "")
                    .replace(' ', '-'));
            }
        }
        Matcher link = Pattern.compile("\\]\\(#([^)]+)\\)").matcher(read("README.md"));
        List<String> links = new ArrayList<>();
        while (link.find()) {
            links.add(link.group(1));
        }
        assertThat(links).contains("once-per-shot", "doctor-and-friends", "who-boom-and-lightning-reach", "webs",
            "multiarrows-extra-arrows");
        assertThat(anchors).containsAll(links);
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

    /**
     * The part of {@code text} from {@code heading}, never from inside a deeper heading that holds it, up to the next
     * heading of the same level.
     */
    private static String section(String text, String heading) {
        int start = text.indexOf(heading);
        while (start > 0 && text.charAt(start - 1) == '#') {
            start = text.indexOf(heading, start + 1);
        }
        assertThat(start).as("the heading %s", heading).isNotNegative();
        int end = text.indexOf("## ", start + heading.length());
        while (end >= 0 && text.charAt(end - 1) == '#') {
            end = text.indexOf("## ", end + 3);
        }
        return end < 0 ? text.substring(start) : text.substring(start, end);
    }

    /** The first line of {@code text} that starts with {@code start}. */
    private static String line(String text, String start) {
        return text.lines().filter(each -> each.startsWith(start)).findFirst()
            .orElseThrow(() -> new AssertionError("no line starts with " + start));
    }

    /** {@code value}, the default of an option, as a definition file writes it. */
    private static String shown(Object value) {
        return switch (value) {
            case Scaled scaled when scaled.perLevel() == 0 -> OptionTypes.plain(scaled.base());
            case Scaled scaled -> "{base: " + OptionTypes.plain(scaled.base()) + ", per-level: "
                + OptionTypes.plain(scaled.perLevel()) + "}";
            case Double number -> OptionTypes.plain(number);
            case Duration duration -> duration.toSeconds() + "s";
            default -> value.toString();
        };
    }

    /** The default of the option {@code name} of {@code type}. */
    private static Object fallback(EngineType type, String name) {
        return type.options().options().stream().filter(option -> option.name().equals(name)).findFirst()
            .orElseThrow(() -> new AssertionError(type.id() + " has no option " + name)).fallback();
    }

    /** The first effect of the first trigger of the shipped enchantment {@code id}. */
    private static Map<?, ?> firstEffect(String id) throws IOException {
        return (Map<?, ?>) ((List<?>) firstTrigger(id).get("effects")).getFirst();
    }

    /** The first trigger of the shipped enchantment {@code id}. */
    private static Map<?, ?> firstTrigger(String id) throws IOException {
        YamlConfiguration file;
        try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve(id + ".yml"))) {
            file = YamlConfiguration.loadConfiguration(reader);
        }
        return file.getMapList("triggers").getFirst();
    }

    /** The maps under {@code key}, such as the effects, in every trigger of the shipped enchantment {@code id}. */
    private static List<Map<?, ?>> entries(String id, String key) throws IOException {
        YamlConfiguration file;
        try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve(id + ".yml"))) {
            file = YamlConfiguration.loadConfiguration(reader);
        }
        List<Map<?, ?>> entries = new ArrayList<>();
        for (Map<?, ?> trigger : file.getMapList("triggers")) {
            if (trigger.get(key) instanceof List<?> list) {
                for (Object entry : list) {
                    entries.add((Map<?, ?>) entry);
                }
            }
        }
        return entries;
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
