package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.glintwork.engine.AreaDamage;
import so.alaz.glintwork.engine.AreaPush;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Condition;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineType;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.IntervalTickets;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.engine.bukkit.WornSweep;
import so.alaz.glintwork.hook.ProbeCache;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.ArmorWear;
import so.alaz.glintwork.mechanic.Aura;
import so.alaz.glintwork.mechanic.AuraFire;
import so.alaz.glintwork.mechanic.AuraPotion;
import so.alaz.glintwork.mechanic.Flight;
import so.alaz.glintwork.mechanic.HotbarShuffle;
import so.alaz.glintwork.mechanic.Rage;
import so.alaz.glintwork.mechanic.Repair;
import so.alaz.glintwork.mechanic.Summon;
import so.alaz.glintwork.mechanic.XpSteal;
import so.alaz.glintwork.mechanic.bukkit.BukkitFlightView;
import so.alaz.taffy.platform.DiagnosticReport;

class ShippedDocsTest {

    private static final Path ENCHANTMENTS = Path.of("src/main/resources/enchantments");

    private static String read(String file) throws IOException {
        return Files.readString(Path.of(file));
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
    void noShippedDefenceAnswersAProjectileHit() throws IOException {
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
    void theParalyzeAndStormCallerFilesSayTheBoltIsOnlyALook() throws IOException {
        assertThat(comments("src/main/resources/enchantments/paralyze.yml")).contains("The bolt is only a look: it"
            + " sets no fire and changes no mob.");
        assertThat(comments("src/main/resources/enchantments/stormcaller.yml")).contains("The bolt is only a look:"
            + " it sets no fire and changes no mob.");
    }

    @Test
    void theBattleCryFileSaysItPushesAboutAsFarAsKnockbackOne() throws IOException {
        assertThat(comments("src/main/resources/enchantments/battlecry.yml")).contains("away from the one who hit,"
            + " about as far as a hit with Knockback I.");
    }

    @Test
    void theLeadershipFileSaysItCountsAtMostEightFriendsNearTheWearer() throws IOException {
        assertThat(comments("src/main/resources/enchantments/leadership.yml")).contains("A melee hit by the wearer may"
            + " deal a quarter heart more for each friend within 8 blocks, counting at most 8 friends, so at most 2"
            + " hearts more.");
    }

    @Test
    void theHeadlessAndDecapitationFilesSayADeathDropsOneHeadAtMost() throws IOException {
        for (String file : List.of("headless.yml", "decapitation.yml")) {
            assertThat(comments(ENCHANTMENTS.resolve(file).toString())).contains("One head per death at most, none"
                + " when the drops already hold that head, and never for armor stands or mannequins.");
        }
    }

    @Test
    void theInquisitiveFileCapsTheXpItAddsAndLeavesPlayersOut() throws IOException {
        Map<?, ?> inquisitive = firstEffect("inquisitive");
        assertThat(inquisitive.get("most")).isEqualTo(1000);
        assertThat(inquisitive.get("players")).isEqualTo(false);
        assertThat(comments(ENCHANTMENTS.resolve("inquisitive.yml").toString())).contains("at most 1000 points more"
            + " per death. Players killed drop their usual XP. To multiply what players drop too, set players: true.");
    }

    @Test
    void theRecoverFileSaysItGivesItsPotionsOnceTheKillStands() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("recover.yml").toString())).contains("gives the wearer 2 hearts of"
            + " Absorption for 10 seconds and Regeneration II for 5 seconds, once the kill stands. Destroying an armor"
            + " stand or a mannequin gives nothing. Worn on several pieces, it gives them once.");
    }

    @Test
    void theChargeAndRevengeFilesSayAMobKillAndTheKillerGetNothing() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("charge.yml").toString())).contains("Killing a mob gives nothing.");
        assertThat(comments(ENCHANTMENTS.resolve("revenge.yml").toString()))
            .contains("The killer gets nothing, even as a friend.");
    }

    @Test
    void theSelfDestructFileSaysItSparesItemsAndBlocksAndShipsItsBlast() throws IOException {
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
    void theDisarmerFileSaysItNeverDropsOrLosesAnItem() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("disarmer.yml").toString())).contains("With no free slot the piece"
            + " stays on, so nothing is dropped or lost.")
            .contains("Only the armor item group counts, so a carved pumpkin, a head or an elytra stays on, and so does"
                + " a piece with Curse of Binding.");
        assertThat(firstEffect("disarmer").get("pieces")).isEqualTo(List.of("armor"));
    }

    @Test
    void theDisorderFileSaysItShufflesOnlyTheHotbarAndLeavesTheOffHand() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("disorder.yml").toString())).contains("The off hand stays as it is.")
            .contains("Nothing is lost or copied.")
            .contains("a hit that would kill");
        assertThat(firstEffect("disorder")).isEqualTo(Map.of("type", HotbarShuffle.ID));
    }

    @Test
    void theDemonForgedFileSaysItWearsAsTheServerDoesAndNeverPicksAnUnbreakablePiece() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("demonforged.yml").toString())).contains("before Unbreaking, as the"
            + " server wears armor.")
            .contains("an unbreakable piece is never picked.");
        assertThat(firstEffect("demonforged")).isEqualTo(Map.of("type", ArmorWear.ID, "amount", Map.of("base", 5,
            "per-level", 5), "pieces", List.of("armor")));
    }

    @Test
    void theSkillSwipeFileSaysItMovesPointsAndMakesNone() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("skillswipe.yml").toString())).contains("Points are moved, never"
            + " made: the attacker gains exactly what the other player loses, on the bar, not into Mending.")
            .contains("who must be a player in survival or adventure mode");
        assertThat(firstEffect("skillswipe")).isEqualTo(Map.of("type", XpSteal.ID, "points", Map.of("base", 5,
            "per-level", 1)));
    }

    @Test
    void theRageFileSaysItShowsAboveTheHotbarAndNeverInChat() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("rage.yml").toString())).contains("It shows above the hotbar and"
            + " never in chat; display: boss_bar shows a bar at the top of the screen instead, and display: none shows"
            + " nothing.")
            .contains("10% more for each hit built at level I, 15% at level II and 20% at level III, for up to 5 hits,"
                + " so at most 1.5, 1.75 or 2 times the damage.");
        assertThat(firstEffect("rage")).isEqualTo(Map.of("type", Rage.ID, "step", Map.of("base", 0.1, "per-level",
            0.05), "hits", 5, "idle", "5s", "foes", "hostile", "reset", Rage.ATTACKED, "display", Rage.ACTION_BAR));
    }

    @Test
    void theNurseryAndImplantsFilesSayTheyActOnlyWhileTheWearerMoves() throws IOException {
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
    void theHellForgedFileSaysItNeedsNoOtherEnchantmentAndRepairsNoOtherItem() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("hellforged.yml").toString())).contains("Items without HellForged"
            + " are not repaired, nor are unbreakable items, and nothing is repaired in creative or spectator mode. It"
            + " needs no other enchantment.");
        assertThat(entries("hellforged", "conditions")).containsExactly(Map.of("type", "moving"),
            Map.of("type", "repairable"));
        assertThat(firstEffect("hellforged")).isEqualTo(Map.of("type", Repair.ID, "amount", Map.of("base", 1,
            "per-level", 1)));
    }

    @Test
    void theCommanderAndAngelFilesSayTheyGiveOnlyFriendsAndNeverTheWearer() throws IOException {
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
    void theBlizzardAndIntimidateFilesSayTheyReachOnlyPlayersInSightWhoAreNotFriends() throws IOException {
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
    void theAcidRainAndSandStormFilesSayTheyRollOnceASecondAndThePoisonNeverKills() throws IOException {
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
    void theRadiantFileSaysItsFireIsShortenedByFireProtectionAndNeverSpreadsToBlocks() throws IOException {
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
    void theTamerFileSaysItsWolvesAreWildAndOnlyFightFoes() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("tamer.yml").toString())).contains("1 wolf, 1 more with each level,"
            + " comes to fight the attacker for 30 seconds, at most once every 30 seconds. When no wolf comes, the"
            + " wait is not used. The wolves are wild and angry, never tamed, so no one can sit, feed, breed or keep"
            + " them.").contains(allyTail("wolves"));
        assertThat(allyEffects("tamer")).containsExactly(Map.of("type", Summon.ID, "mob", "wolf", "count",
            Map.of("base", 1, "per-level", 1)));
    }

    @Test
    void theGuardsFileSaysItsGolemsAreNotPlayerMade() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("guards.yml").toString())).contains("1 iron golem, 1 more with each"
            + " level, comes to fight the attacker for 30 seconds, at most once every 30 seconds. When no golem comes,"
            + " the wait is not used. The golems are not the kind players build, so they fight players who are foes;"
            + " like every iron golem, they never attack creepers. They need room 3 blocks high next to the wearer.")
            .contains(allyTail("golems"));
        assertThat(allyEffects("guards")).containsExactly(Map.of("type", Summon.ID, "mob", "iron_golem", "count",
            Map.of("base", 1, "per-level", 1)));
    }

    @Test
    void theInfestationFileSaysItsSilverfishEnterNoBlocks() throws IOException {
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
    void theNecromancerFileSaysItsZombiesBreakNoDoors() throws IOException {
        assertThat(comments(ENCHANTMENTS.resolve("necromancer.yml").toString())).contains("2 zombies, 2 more with each"
            + " level, come to fight the attacker for 30 seconds, at most once every 30 seconds. When no zombie comes,"
            + " the wait is not used; on Peaceful difficulty none comes. The zombies are adults that do not burn in"
            + " daylight, break no doors, pick up nothing and never drown into drowned.")
            .contains(allyTail("zombies"));
        assertThat(allyEffects("necromancer")).containsExactly(Map.of("type", Summon.ID, "mob", "zombie", "count",
            Map.of("base", 2, "per-level", 2)));
    }

    @Test
    void theBeeKeeperFileSaysItsBeesStingOnce() throws IOException {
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
    void theConfigSaysAStickyShotWebTakesOneOfTheBlockBudget() throws IOException {
        assertThat(comments("src/main/resources/config.yml")).contains("the most blocks one Tiller, Planter or"
            + " GreenThumb use changes; a Sticky-Shot web takes one.");
    }

    @Test
    void theConfigSaysDoctorHealsTheFriendsAnArrowReaches() throws IOException {
        assertThat(comments("src/main/resources/config.yml")).contains("Effects that harm an entity other than the"
            + " one hit spare friends, the friendly condition holds for them, and Doctor heals the friends an arrow"
            + " reaches.");
    }

    @Test
    void thePluginPutsTheMovementSectionOfTheDiagnosticsRightAfterTheCombatSection() throws IOException {
        String plugin = read("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        int combat = plugin.indexOf(".section(\"Combat\", this::combatLines)");
        int movement = plugin.indexOf(".section(\"Movement and auras\", this::movementLines)");
        assertThat(combat).isNotNegative();
        assertThat(movement).isGreaterThan(combat).isLessThan(plugin.indexOf(".section(\"Metrics\""));
        assertThat(plugin.substring(combat + 1, movement)).doesNotContain(".section(");
    }

    @Test
    void anAllyKeepsAFoeForThirtySeconds() {
        assertThat(Allies.FOE_TIME).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void summonHasFourOptionsAndLoadsUnderThreeTriggersOnly() {
        Effect type = ShippedTypes.of(Set.of()).effects().find(Summon.ID).orElseThrow();
        assertThat(type.options().options()).extracting(Option::name)
            .containsExactlyInAnyOrder("mob", "count", "lifetime", "target");
        assertThat(type.triggers()).containsExactlyInAnyOrder("damage_taken", "melee_hit", "projectile_hit");
        assertThat(type.onGenerated()).isFalse();
    }

    @Test
    void thePluginPutsTheAllySectionOfTheDiagnosticsRightAfterTheMovementSection() throws IOException {
        String plugin = read("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        int movement = plugin.indexOf(".section(\"Movement and auras\", this::movementLines)");
        int allies = plugin.indexOf(".section(\"Ally summons\", () -> AllyLines.of(allies, allyStats))");
        assertThat(movement).isNotNegative();
        assertThat(allies).isGreaterThan(movement).isLessThan(plugin.indexOf(".section(\"Metrics\""));
        assertThat(plugin.substring(movement + 1, allies)).doesNotContain(".section(");
    }

    @Test
    void theIntervalCheckRunsEachSecondAndTheLangFileNamesItsExplainSection() throws IOException {
        assertThat(IntervalTickets.PERIOD).isEqualTo(Duration.ofSeconds(1));
        assertThat(WornSweep.RECHECK).isEqualTo(Duration.ofSeconds(2));
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        assertThat(lang.getString("command.explain.checks")).contains("Checked each second");
    }

    @Test
    void movingLoadsUnderIntervalOnlyAndTheMovementFilesUseIt() throws IOException {
        Condition moving = ShippedTypes.of(Set.of()).conditions().find("moving").orElseThrow();
        assertThat(moving.triggers()).containsExactly(BuiltInTriggers.INTERVAL);
        for (String id : List.of("nursery", "implants", "hellforged")) {
            assertThat(entries(id, "conditions")).as(id).contains(Map.of("type", "moving"));
        }
    }

    @Test
    void crouchingLoadsUnderIntervalOnlyAndIronStanceUsesIt() throws IOException {
        EngineTypes types = ShippedTypes.of(Set.of());
        assertThat(types.conditions().find("crouching").orElseThrow().triggers())
            .containsExactly(BuiltInTriggers.INTERVAL);
        assertThat(types.conditions().find("has_potion").orElseThrow().triggers()).isEmpty();
        assertThat(types.conditions().find("out_of_fire").orElseThrow().triggers()).isEmpty();
        assertThat(triggers("iron_stance")).hasSize(2).allSatisfy(trigger ->
            assertThat(under(trigger, "conditions")).contains(Map.of("type", "crouching")));
        assertThat(entries("cure", "conditions")).containsExactly(Map.of("type", "has_potion", "potions",
            List.of("poison", "blindness")));
        assertThat(entries("extinguish", "conditions")).containsExactly(
            Map.of("type", "damage_cause", "causes", List.of("fire_tick")),
            Map.of("type", "target_type", "target", "self", "types", List.of("player")),
            Map.of("type", "out_of_fire"));
    }

    @Test
    void theHellForgedFileShipsFourLevelsOnDamagedItemsWithAChancePerLevel() throws IOException {
        YamlConfiguration file;
        try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve("hellforged.yml"))) {
            file = YamlConfiguration.loadConfiguration(reader);
        }
        assertThat(file.getInt("max-level")).isEqualTo(4);
        assertThat(file.getStringList("groups")).containsExactly("damaged_items");
        assertThat(firstTrigger("hellforged").get("chance")).isEqualTo(Map.of("base", 5, "per-level", 5));
    }

    @Test
    void theWingsFileAndItsWarningLineShipTheirDefaults() throws IOException {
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
    }

    @Test
    void theShippedAurasReachPlayersOnlyWithinThreeBlocksOnceEveryFiveSeconds() throws IOException {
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
    }

    @Test
    void theMovementTypesHaveOptionsAndRepairableHasNone() {
        EngineTypes types = ShippedTypes.of(Set.of());
        for (EngineType type : List.<EngineType>of(types.conditions().find("moving").orElseThrow(),
            types.conditions().find("crouching").orElseThrow(), types.conditions().find("has_potion").orElseThrow(),
            types.conditions().find("food_below").orElseThrow(), types.effects().find(Repair.ID).orElseThrow(),
            types.effects().find(AuraPotion.ID).orElseThrow(), types.effects().find(AuraFire.ID).orElseThrow())) {
            assertThat(type.options().options()).as(type.id()).isNotEmpty();
        }
        assertThat(types.conditions().find(Repair.REPAIRABLE).orElseThrow().options().options()).isEmpty();
    }

    @Test
    void theConfigShipsTheProbeCheckAndCommanderLastsSixteenSeconds() throws IOException {
        assertThat(read("src/main/resources/config.yml")).contains("  unhooked-pvp-check: probe",
            "  scoreboard-teams: friendly-fire-off");
        assertThat(firstEffect("commander").get("duration")).isEqualTo("16s");
    }

    @Test
    void theShippedAuraPotionsAndFiresAreKnownAndProbeAnswersAreHeldOneAndFiveSeconds() throws IOException {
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
    }

    @Test
    void theShippedCombatFilesReachHostileFoesAndThePlayerOnlyOnesNeedAPlayerTarget() throws IOException {
        for (String id : List.of("paralyze", "stormcaller", "battlecry", "selfdestruct", "rage")) {
            List<Object> foes = new ArrayList<>();
            for (Map<?, ?> effect : entries(id, "effects")) {
                if (effect.containsKey("foes")) {
                    foes.add(effect.get("foes"));
                }
            }
            assertThat(foes).as(id).containsExactly(AreaDamage.HOSTILE);
        }
        for (String id : List.of("disarmer", "disorder", "demonforged", "skillswipe", "nightfall")) {
            assertThat(entries(id, "conditions")).as(id)
                .containsExactly(Map.of("type", "target_type", "types", List.of("player")));
        }
    }

    @Test
    void theDeathStatsNameTheKillsHandledAfterTheDeathAndTheFarKillsLost() {
        assertThat(new DeathStats().lines()).extracting(DiagnosticReport.Line::label)
            .contains("Kills handled after the death", "Far kills lost");
    }

    @Test
    void theConfigShipsMobsOnAndTheProbeCheckAndTheHeadsFileNamesTheEnderDragon() throws IOException {
        assertThat(read("src/main/resources/config.yml")).contains("  mobs: true", "  unhooked-pvp-check: probe");
        assertThat(read("src/main/resources/heads.yml")).contains("  ender_dragon: {head: dragon_head}");
    }

    @Test
    void theShippedEnchantmentsThatCountFriendsAreKnownAndBattleCryPushes() throws IOException {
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
        assertThat(firstEffect("battlecry").get("type")).isEqualTo(AreaPush.ID);
    }

    @Test
    void projectileFriendSharesTheDefaultOfPerWithProjectileHit() {
        assertThat(BuiltInTriggers.PER_FRIEND.fallback()).isEqualTo(BuiltInTriggers.PER_HIT.fallback());
    }

    @Test
    void boomAndLightningShipTheSameAmountAndReachHostileFoes() throws IOException {
        Map<?, ?> boom = firstEffect("boom");
        Map<?, ?> lightning = firstEffect("lightning");
        assertThat(lightning.get("amount")).isEqualTo(boom.get("amount"));
        assertThat(List.of(boom.get("foes"), lightning.get("foes"))).containsOnly("hostile");
    }

    @Test
    void theBoomAndLightningFilesSayNeutralMobsCountAsHostile() throws IOException {
        assertThat(comments("src/main/resources/enchantments/boom.yml")).contains("Hostile mobs include zombified"
            + " piglins, piglins, endermen and spiders, which it angers as a hit does.");
        assertThat(comments("src/main/resources/enchantments/lightning.yml")).contains("It reaches and angers the mobs"
            + " boom.yml names and spares what boom.yml spares.");
    }

    @Test
    void theProjectileStatsNameEveryLineOfTheirDiagnostics() {
        assertThat(new ProjectileStats().lines()).extracting(DiagnosticReport.Line::label)
            .contains("Shots", "Hits far from the shooter", "Landings", "Turns", "Extra arrows", "Area damage", "Webs",
                "Friends");
    }

    @Test
    void theStickyShotFileKeepsWebsAwayFromChorusPlantsAndPistonHeads() throws IOException {
        assertThat(comments("src/main/resources/enchantments/sticky_shot.yml")).contains("never above farmland or a"
            + " dirt path, beside a cactus, a chorus plant or a chorus flower, in front of an observer or beside a"
            + " piston, a sticky piston, a piston head, a dispenser or a dropper");
    }

    @Test
    void theBowEnchantmentsShipOnCrossbowsAndTridentsAndTheirLinesSayAnArrowOrTrident() throws IOException {
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        for (String id : List.of("venom", "icefreeze", "sniper", "piercing", "pull", "nightfall")) {
            assertThat(Files.readAllLines(ENCHANTMENTS.resolve(id + ".yml"))).as(id)
                .contains("groups: [bow, crossbow, trident]")
                .anyMatch(line -> line.startsWith("# An arrow or trident "));
            assertThat(lang.getString("enchant." + id + ".description")).as(id).startsWith("An arrow or trident ");
        }
    }

    @Test
    void theLuckyCatchTextsSayAMissedBiteCountsAndThatTheWaitEndsWhenTheHolderLeaves() throws IOException {
        assertThat(comments("src/main/resources/enchantments/lucky_catch.yml"))
            .contains("Any reel counts, with or without a catch, and so does a bite the holder misses.")
            .contains("The 2 minutes end when the holder leaves the server.");
        assertThat(description("lucky_catch")).startsWith("A reel or a missed bite gives Luck for 30 seconds, ");
    }

    @Test
    void theLastStandTextsNameAnyProjectileAndSayTheMinuteEndsWhenTheWearerLeaves() throws IOException {
        assertThat(entries("last_stand", "conditions")).first().asString().contains("projectile");
        assertThat(comments("src/main/resources/enchantments/last_stand.yml"))
            .contains("A melee hit, a sweep and a hit by any projectile count, be it an arrow, a trident, a fireball"
                + " or a shulker bullet.")
            .contains("the minute ends when the wearer leaves the server.")
            .doesNotContain("an arrow or trident count");
    }

    @Test
    void theBloodPactTextsSayItGoesOnAHelmetAndThatTheDamageOfAnEnchantmentCounts() throws IOException {
        assertThat(Files.readAllLines(ENCHANTMENTS.resolve("blood_pact.yml"))).contains("groups: [helmet]");
        assertThat(comments("src/main/resources/enchantments/blood_pact.yml"))
            .contains("takes as much more from melee hits and sweeps and from the damage an enchantment deals to"
                + " them, such as what Cactus deals back or the blast of Boom.")
            .contains("Worn items answer a hit from the head down, and the enchantments of one item in the order of"
                + " their ids, so SystemReboot on any armor piece tests the hit as Blood Pact raised it.");
        assertThat(description("blood_pact")).endsWith(" takes as much more from melee hits and enchantments.");
    }

    @Test
    void theFishingRodOriginalsListBothHandsAndTheirTextsSayARodInEitherHandCounts() throws IOException {
        for (String id : List.of("double_catch", "lucky_catch", "spiked_hook")) {
            assertThat(Files.readAllLines(ENCHANTMENTS.resolve(id + ".yml"))).as(id)
                .contains("slots: [main_hand, off_hand]");
            assertThat(comments("src/main/resources/enchantments/" + id + ".yml")).as(id)
                .contains("A rod in either hand counts, whichever of the two is cast.");
        }
    }

    @Test
    void theIronStanceTextsSayWhatCountsAsCrouchingAndThatItAddsToRegeneration() throws IOException {
        assertThat(Files.readAllLines(ENCHANTMENTS.resolve("iron_stance.yml"))).contains("groups: [leggings]");
        assertThat(comments("src/main/resources/enchantments/iron_stance.yml"))
            .contains("holding the key in water counts, while gliding, sprint-swimming, sleeping, riding and creative"
                + " flight do not")
            .contains("It adds to any Regeneration the wearer has")
            .contains("at most every 10 seconds while it goes on");
        assertThat(description("iron_stance")).startsWith("While crouching and hurt,");
    }

    @Test
    void theCureTextsNameWhatItClearsAndWhenTheWaitEnds() throws IOException {
        assertThat(comments("src/main/resources/enchantments/cure.yml"))
            .contains("The 10 seconds start only when it clears them, and end when the wearer leaves the server.")
            .contains("Darkness, Wither, Nausea, Mining Fatigue and the other effects stay.");
    }

    @Test
    void theExtinguishTextsSayTheFirstBurnHurtsAndWhereItCannotHelp() throws IOException {
        assertThat(comments("src/main/resources/enchantments/extinguish.yml"))
            .contains("The burn that starts it still hurts")
            .contains("While the wearer stands in lava, fire, soul fire or a lava cauldron, which light them again at"
                + " once, it waits")
            .contains("Mobs do not use it");
        assertThat(description("extinguish")).contains("away from fire and lava");
    }

    @Test
    void theLineAboveTheHotbarOfAnOriginalStartsWithItsNameAndItsFileSaysHowToHideIt() throws IOException {
        YamlConfiguration lang = YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml")
            .toFile());
        List<String> showing = new ArrayList<>();
        for (String id : shipped()) {
            List<Map<?, ?>> lines = entries(id, "effects").stream()
                .filter(effect -> "message".equals(effect.get("type"))).toList();
            if (lines.isEmpty()) {
                continue;
            }
            showing.add(id);
            String name = lang.getString("enchant." + id + ".name");
            for (Map<?, ?> line : lines) {
                assertThat(line.get("where")).as(id).isEqualTo("action_bar");
                assertThat(String.valueOf(line.get("text")).replaceAll("<[^>]*>", "")).as(id).startsWith(name + " ");
            }
            String hide = id.equals("iron_stance") ? "to show none, delete the second trigger."
                : "to show none, delete the message line.";
            assertThat(comments(ENCHANTMENTS.resolve(id + ".yml").toString())).as(id).contains(hide);
        }

        assertThat(showing).containsExactly("cure", "extinguish", "iron_stance", "nightfall");
        assertThat(under(triggers("iron_stance").get(1), "effects")).singleElement()
            .satisfies(effect -> assertThat(effect.get("type")).isEqualTo("message"));
    }

    @Test
    void theCategoriesFileSaysHowToStopSellingTheOriginalsAndHowToSwitchThemOff() throws IOException {
        assertThat(comments("src/main/resources/categories.yml"))
            .contains("Taking this block out does not take the category away: it then has the numbers the plugin"
                + " ships.")
            .contains("To stop selling its books, remove glintwork under categories in menus/shop.yml.")
            .contains("To switch its enchantments off, set enabled: false in their files or delete the files.");
    }

    @Test
    void thePluginAnnouncesTheNewFilesRightAfterTheHintAndAfterTheLoadsThatCanStopTheStart() throws IOException {
        String plugin = read("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        int stopped = plugin.indexOf("\"The settings could not be read, so the plugin is disabled: \"");
        int hint = plugin.indexOf("Originals.hint(catalog.arrivedOriginals(), ");
        int announced = plugin.indexOf("catalog.announced();");
        assertThat(stopped).isNotNegative();
        assertThat(hint).isGreaterThan(stopped);
        assertThat(announced).isGreaterThan(hint).isEqualTo(plugin.lastIndexOf("catalog.announced();"));
        assertThat(plugin.substring(hint, announced)).containsOnlyOnce(";").doesNotContain("return");
    }

    @Test
    void theKitMenuFileSaysWhatAMistakeDoesAndHowAToggleServesTouchScreens() throws IOException {
        String text = comments("src/main/resources/menus/kits.yml");

        assertThat(text).startsWith("# The layout of the kit menu that /glintwork kits opens")
            .contains("Names and lore are not written here. They are in the lang files under gui.kits and"
                + " gui.kit-preview, and the name and description of each kit under kit.")
            .contains("A left click on a kit claims it and a right click shows what it gives.")
            .contains("by the order key of its kit file, lower first, then by id.")
            .contains("A mistake in this file never disables Glintwork. When the server starts with one, the kit"
                + " menu stays closed until the mistake is fixed and /glintwork reload is run")
            .contains("/glintwork kits give, claim and reset keep working")
            .contains("At a reload, a file with a mistake is not applied and the menus keep their last layout.")
            .contains("for players who cannot right click, such as on a touch screen");
        assertThat(read("src/main/resources/menus/kits.yml").lines())
            .allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(120));
    }

    @Test
    void theConfigSaysPlayersClaimKitsFromTheMenuAndThatGkitzOpensIt() throws IOException {
        String text = comments("src/main/resources/config.yml");

        assertThat(text).contains("Kits: the files of the kits folder, claimed from the kit menu of /glintwork kits.")
            .contains("Whether players can open the kit menu and claim kits, also through /glintwork kits claim.")
            .contains("/gkitz opens the kit menu, /gkitz give claims a kit with every check and /gkitz reset ends"
                + " a wait.");
    }

    @Test
    void thePluginPutsTheAcquisitionSectionOfTheDiagnosticsRightAfterTheKitsSection() throws IOException {
        String plugin = read("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        int kits = plugin.indexOf(".section(\"Kits\"");
        int acquisition = plugin.indexOf(".section(\"Acquisition\", acquisitionStats::lines)");
        assertThat(kits).isNotNegative();
        assertThat(acquisition).isGreaterThan(kits).isLessThan(plugin.indexOf(".section(\"Protection\""));
        assertThat(plugin.substring(kits + 1, acquisition)).doesNotContain(".section(");
    }

    @Test
    void theConfigSaysEverySourceIsOffAndNamesItsPermission() throws IOException {
        String text = comments("src/main/resources/config.yml");
        String section = text.substring(text.indexOf("Vanilla ways to find Glintwork books"),
            text.indexOf("\ninfo:"));

        assertThat(section).contains("is off until you set its enabled to true")
            .contains("a config.yml without this section has every source off")
            .contains("glintwork.player.acquisition.").contains("/glintwork reload")
            .doesNotContain("\u2014").doesNotContain("\u2013");
    }

    @Test
    void theConfigSaysTheTableRollsOnTheThirdButtonAndNeverWritesABook() throws IOException {
        assertThat(comments("src/main/resources/config.yml")).contains("third button")
            .contains("and a book, get a book")
            .contains("While shop.enchanting-table is on, a player reaches the table by sneaking.");
    }

    @Test
    void theConfigSaysAFillWithoutAPlayerGivesNothingAndIdleAnglersDoNotRoll() throws IOException {
        String text = comments("src/main/resources/config.yml");

        assertThat(text).contains("Vanilla ways to find Glintwork books: the enchanting table, chests, fishing and"
                + " librarian trades.")
            .contains("A fill without a player, such as by a hopper or by breaking the chest, gives nothing")
            .contains("Each container rolls once. refills:").contains("plugin-fills:")
            .contains("a player who has not turned the view for longer, such as at an AFK fish farm, does not roll")
            .contains("0s turns that check off").contains("Double Catch never doubles the book.");
    }

    @Test
    void theConfigSaysNoviceTradesNeverChangeAndDiscountsAreOff() throws IOException {
        String text = comments("src/main/resources/config.yml");

        assertThat(text).contains("Novice trades, the ones a new lectern rerolls, never change at min-level 2.")
            .contains("discounts: whether curing a zombie villager and Hero of the Village lower its price.")
            .contains("Trades from before stay as they are.")
            .contains("A player without the permission cannot take a Glintwork book from a villager trade");
        assertThat(YamlConfiguration.loadConfiguration(Path.of("src/main/resources/config.yml").toFile())
            .getBoolean("acquisition.trades.discounts", true)).isFalse();
    }

    /** The description of the enchantment {@code id} in the shipped English language file. */
    private static String description(String id) {
        return YamlConfiguration.loadConfiguration(Path.of("src/main/resources/lang/en.yml").toFile())
            .getString("enchant." + id + ".description");
    }

    /** The text of {@code file} with each comment line joined to the line before it by one space. */
    private static String comments(String file) throws IOException {
        return read(file).replaceAll("\\R[ \\t]*# ", " ");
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
        return triggers(id).getFirst();
    }

    /** The triggers of the shipped enchantment {@code id}, in file order. */
    private static List<Map<?, ?>> triggers(String id) throws IOException {
        try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve(id + ".yml"))) {
            return YamlConfiguration.loadConfiguration(reader).getMapList("triggers");
        }
    }

    /** The maps under {@code key}, such as the effects, in every trigger of the shipped enchantment {@code id}. */
    private static List<Map<?, ?>> entries(String id, String key) throws IOException {
        YamlConfiguration file;
        try (Reader reader = Files.newBufferedReader(ENCHANTMENTS.resolve(id + ".yml"))) {
            file = YamlConfiguration.loadConfiguration(reader);
        }
        List<Map<?, ?>> entries = new ArrayList<>();
        for (Map<?, ?> trigger : file.getMapList("triggers")) {
            entries.addAll(under(trigger, key));
        }
        return entries;
    }

    /** The maps under {@code key}, such as the conditions, in {@code trigger} of a shipped enchantment file. */
    private static List<Map<?, ?>> under(Map<?, ?> trigger, String key) {
        List<Map<?, ?>> entries = new ArrayList<>();
        if (trigger.get(key) instanceof List<?> list) {
            for (Object entry : list) {
                entries.add((Map<?, ?>) entry);
            }
        }
        return entries;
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
