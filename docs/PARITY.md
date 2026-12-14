# CrazyEnchantments parity

What Glintwork must match, read from the CrazyEnchantments source at tag `v2.9.0` (2026-11-29) on 2026-12-14. Paths are under `paper/src/main/java/com/badbones69/crazyenchantments/paper/` unless stated. Nothing here was run on a server: every behaviour is a code read, and rows marked "code read" are differences that still need a live reproduction before anyone repeats them in public.

This replaces `enchantment-research/03_CE_PARITY_INVENTORY.md`, whose 105 rows were all "unverified".

## 1. What the audit confirmed and corrected

- The key list is right: `Enchantments.yml` at `v2.9.0` has exactly the 105 keys in the inventory, and each maps to one entry of the `CEnchantments` enum (`api/enums/CEnchantments.java`). No key is without a code path.
- Key history: 104 keys at `v2.5.2`, TreeFeller added by `v2.8.1`, no change at `v2.9.0` or on `origin/main`.
- 2.9.0 is a platform release (Minecraft 26.3, Towny restored, messages to MiniMessage). No enchantment changed.
- The 4.0.0 labels on open CE issues point at branch `origin/ver/5.0.0` (`plugin_version = 4.0.0`): a rewrite with per-enchantment files that implements two enchantments and has had no commit since 2026-04-13. `origin/main` keeps shipping 2.x. Glintwork competes with 2.x.
- The inventory's `Color` and `BookColor` fields are not read at 2.9.0.
- Effect sizes, durations, radii and ally stats are hardcoded in CE. A server cannot have changed them, so the importer has nothing to carry over per enchantment beyond the fields in section 5.
- Crossbow, trident, mace, shield, elytra and copper gear are in no CE item type. Only arrows from a bow are handled.

## 2. Item data formats

All keys are `NamespacedKey(plugin, "<Key>")` with plugin name `CrazyEnchantments` (`api/enums/pdc/DataKeys.java`). Bukkit lowercases both parts, so the stored form is expected to be `crazyenchantments:<key lowercased>`. GW-15 confirms this on a real item.

The enchantment, book and dust value classes have the same fields at `v2.0.0`, `v2.2.8`, `v2.5.2`, `v2.8.1` and `v2.9.0`, written with a plain `Gson`. `v2.0.0` (2023-07-25) is the first tag that stores anything outside lore.

| Item | CE key | Stored type and value |
| --- | --- | --- |
| Enchanted item | `CrazyEnchants` | String, JSON `{"enchants":{"<CE key>":<level>}}`. The map key is the config key (`OverLoad`, `Sticky-Shot`), never the display name. Removed when the last enchantment is removed. |
| Enchantment book | `Stored_Enchantments` | String, JSON `{"name":"<CE key>","success":<0-100>,"destroy":<0-100>,"level":<int>}` |
| Lost book | `Lost_Book_Type` | String, the category config key |
| Scrambler | `isScrambler` | Byte flag, presence is the test |
| Success, destroy, mystery dust | `Crazy_Dust` | String, JSON `{"name":"SuccessDust"\|"DestroyDust"\|"MysteryDust","min":<int>,"max":<int>,"chance":<int>}` |
| Failed dust | none | A plain item, recognisable only by its configured look |
| Scroll item | `Crazy_Scroll` | String: `BlackScroll`, `WhiteScroll` or `TransmogScroll` |
| White-scroll protected item | `White_Scroll_Protection` | Byte flag (declared as string in the enum), plus a lore line |
| Protection crystal | `is_Protections_Crystal` | Byte flag |
| Crystal-protected item | `isProtected` | Byte flag, plus a lore line |
| Slot crystal | `Slot_Crystal` | Empty string, presence is the test |
| Slot state on an item | `Limit_Reducer` | Integer, slots lost. 2.8.1 and 2.9.0 remove it at zero or below; 2.2.8 to 2.7.0 stored negative values for extra slots |
| Tinkerer XP bottle | `Experience` | String holding the amount |
| Kit items | none | A kit item carries only `CrazyEnchants`; there is no kit marker |

Menu-only keys (`gkit`, `random_number`, `trade_button`, `back_left`, `back_right`) and the firework entity key `no_firework_damage` never sit on a player's item.

Lore: CE writes one line per enchantment (`<display name> <roman level>`) and reads none back. At 2.9.0 an item with only lore lines is not enchanted. The one-item lore conversion command (`/ce updateEnchants`) existed from 2.0.0 to 2.5.2 and is gone from 2.6.0.

## 3. Player data and files

- `Data.yml` is the only persistent store, and holds only kit cooldowns as the epoch millisecond at which the cooldown ends. Through 2.8.1 the path is `Players.<uuid>.GKitz.<kit>`. At 2.9.0 writes go to `<uuid>.GKitz.<kit>` and reads look under `<uuid>.GKitz.GKitz.<kit>` (code read), so an importer reads both of the first two.
- No file has a config version key.
- `GKitz.yml`: `GKitz.<kit>` with `Display`, `Auto-Equip`, `Cooldown` (for example `24h`; the 2.9.0 code reads `Time`, code read), `Items`, `Fake-Items`, `Commands`. An item is one string of `Key:Value` options split on `", "`: `Item`, `Amount`, `Name`, `Lore` (comma separated), `Damage`, `Player`, `Unbreakable-Item`, `Trim-Pattern`, `Trim-Material`, `Item-Model`, then any other key as a vanilla enchantment, a CE key or an item flag, with a value or a `min-max` range.
- `Tinker.yml`: `Tinker.Vanilla-Enchantments.<old Bukkit name>: '<base>, <per level>'`, `Tinker.Crazy-Enchantments.<CE key>.Items` and `.Book` in the same form.
- `BlockList.yml`: the blocks Blast may break. `HeadMap.yml`: per-head drop multipliers.
- `config.yml`: `Settings` (shop menu, book look and lore template, success and failure overrides, lost book, scrambler, crystals, blacksmith costs, dust ranges, scroll options, `EnchantmentOptions` with limits and upgrade rules, item costs) and `Categories`.
- `Messages.yml`: legacy colour codes through 2.8.1, MiniMessage with a `{prefix}` placeholder at 2.9.0. Item names and lore in the other files are still legacy codes at 2.9.0.

Default categories:

| Category | Rarity | Cost | Currency | Success | Destroy | Levels | Lost book cost |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Common | 1 | 20 | XP_Level | 40 to 90 | 0 to 10 | 1 to 2 | 1000 Vault |
| Rare | 2 | 40 | XP_Level | 35 to 70 | 10 to 25 | 2 to 3 | 2000 Vault |
| Legendary | 3 | 60 | XP_Level | 25 to 50 | 15 to 35 | 3 to 5 | 3000 Vault |
| Mythical | 10 | 120 | XP_Level | 1 to 15 | 20 to 95 | 1 to 10 | 10000 Vault |

## 4. Workflows

| CE workflow | CE holds the player's items? | Glintwork card |
| --- | --- | --- |
| Category shop (`/ce`), currencies Vault, XP_Level, XP_Total | No | GW-34, GW-33 |
| Lost book, right click to reveal | No. Refuses when the inventory is full | GW-35 |
| Book onto item by drag and drop. Success and destroy are rolled independently, success checked first | No | GW-26 |
| Success and destroy dust onto a book; mystery dust by right click | No | GW-36 |
| Scrambler onto a book | Yes, during the optional animation (about 110 ticks). A quit loses the book (code read) | GW-38 |
| Black scroll, white scroll, transmog scroll | No | GW-37 |
| Slot crystal, `Limit_Reducer` minus one | No | GW-39 |
| Protection crystal, items returned on respawn | Yes, in memory between death and respawn | GW-40 |
| Blacksmith (`/blacksmith`), 27-slot menu | Yes, two input slots | GW-41 |
| Tinkerer (`/tinkerer`), 54-slot menu | Yes, the left half. With Vault it pays one slot's value, not the sum (code read) | GW-42 |
| GKits (`/gkitz`) | No | GW-68, GW-69, under ADR-010 |
| Info menu (`/ce info`) | No | GW-44 |

Limits: an enchantment may be added when `count < min(base - Limit_Reducer, max)`, with `Default-Limit: 3` and `Default-Base-Limit: 0`, raised by `crazyenchantments.limit.<n>` and `crazyenchantments.base-limit.<n>`. With stock values and no permission the formula gives zero slots (code read). Upgrading an enchantment already on the item skips the limit. Conflicts are checked in one direction only, in the book handler and the blacksmith; only VeinMiner and Blast list a conflict.

Activation rules shared by every enchantment: the enchantment is enabled; a chance is rolled only for the 65 keys whose enum entry declares one; operators always pass the roll; `crazyenchantments.<Key>.deny` blocks it; a cancellable `EnchantmentUseEvent` fires.

Commands (triumph-cmds, root `/crazyenchantments`, aliases `/ce`, `/enchanter`): `help`, `limit`, `info`, `reload`, `debug`, `check`, `migrate`, `add`, `remove`, `book`, `spawn`, `lostbook`, `dust`, `scroll`, `scrambler`, `crystal`, `slotcrystal`, `bottle`; standalone `/blacksmith`, `/tinkerer`, `/gkitz`. Permissions are `crazyenchantments.<subcommand>` plus `bypass.limit`, `bypass.gkitz`, `bypass.protectioncrystal`, `bypass.aura`, `bypass.wings`, `gkitz.<kit>`, `limit.<n>`, `base-limit.<n>`.

Integrations with code behind them at 2.9.0: WorldGuard, PlotSquared, SuperiorSkyblock2, GriefPrevention, Towny, FactionsUUID, Lands, mcMMO parties, Vault, Essentials vanish. Declared and unused: StackMob, YardWatch. ItemsAdder, Oraxen and Nexo appear only as item-model options.

API: no published artifact. Third parties call the plugin's own classes (`CrazyManager`, `EnchantmentBookSettings`) and listen to its Bukkit events. The package moved twice, so a hook built for one line does not link against another. Glintwork offers no facade for it (ADR-002).

## 5. Per-enchantment config fields

`Enchantments.<Key>`: `Enabled`, `Sound`, `Name`, `MaxPower`, `Enchantment-Type`, `Info.Name`, `Info.Description`, `Categories`, `Conflicts`, `Chance-System.Base`, `Chance-System.Increase`. These are what the importer carries across (GW-62).

At 2.9.0 the loader stores `Increase` as the base and drops `Base` (code read; fixed on `origin/main` after the tag in the HellForged fix). The table shows the values as written in the file. Glintwork uses them as written.

## 6. The 105 keys

Group is the CE type. Chance is `Base/Increase` from the default file; "none" means the enchantment always fires. L is the level. Release is the Glintwork release that ships the key. Difference lists where Glintwork follows the description instead of the 2.9.0 code (ADR-008).

### Declarative (60 keys; 57 ship in 0.1.0 with GW-24, three ship in 0.3.0 with GW-54)

| CE key | Glintwork id | Group | Max | Chance | Behaviour | Difference |
| --- | --- | --- | --- | --- | --- | --- |
| Glowing | glowing | helmet | 1 | none | Night Vision while worn | |
| Mermaid | mermaid | helmet | 3 | none | Water Breathing while worn | |
| BurnShield | burnshield | armor | 1 | none | Fire Resistance while worn | |
| OverLoad | overload | armor | 5 | none | Health Boost L while worn | Highest level wins across pieces; health clamps on removal |
| Ninja | ninja | armor | 2 | none | Health Boost and Speed while worn | |
| Hulk | hulk | armor | 2 | none | Strength, Resistance, Slowness while worn | |
| Drunk | drunk | armor | 3 | none | Strength, Mining Fatigue, Slowness while worn | |
| Valor | valor | armor | 2 | none | Resistance L while worn | |
| Cyborg | cyborg | armor | 1 | none | Speed, Strength, Jump Boost while worn | |
| Springs | springs | boots | 5 | none | Jump Boost L while worn | |
| Gears | gears | boots | 3 | none | Speed L while worn | |
| AntiGravity | antigravity | boots | 3 | none | Jump Boost L while worn | One amplifier rule, not two |
| Haste | haste | tool | 3 | none | Haste L for 5s while the tool is used | |
| Oxygenate | oxygenate | tool | 1 | none | Water Breathing for 5s while the tool is used | |
| SlowMo | slowmo | sword | 3 | 5/5 | Hit: Slowness 3s | |
| Blindness | blindness | sword | 2 | 5/1 | Hit: Blindness 3s | |
| Viper | viper | sword | 3 | 10/5 | Hit: Poison 5s | |
| Confusion | confusion | sword | 4 | 15/5 | Hit: Nausea | |
| Snare | snare | sword | 3 | 10/3 | Hit: Slowness and Mining Fatigue 3s | |
| Trap | trap | sword | 2 | 10/5 | Hit: strong Slowness 3s | |
| Wither | wither | sword | 3 | 10/3 | Hit: Wither 2s | |
| Famished | famished | sword | 3 | 10/5 | Hit: Hunger 10s | |
| Paralyze | paralyze | sword | 3 | 15/5 | Hit: Slowness and Mining Fatigue 3s, lightning visual, 5 damage within 2 blocks | Ships in 0.3.0: the area damage needs the protection checks of GW-47 |
| Cursed | cursed | axe | 3 | 10/5 | Hit: Mining Fatigue | |
| Dizzy | dizzy | axe | 3 | 10/5 | Hit: Nausea | |
| Venom | venom | bow | 5 | 10/5 | Arrow hit: Poison 2s | |
| IceFreeze | icefreeze | bow | 1 | 25/10 | Arrow hit: Slowness 5s | |
| Sniper | sniper | bow | 2 | 25/5 | Arrow hit: Poison 5s | |
| LifeSteal | lifesteal | sword | 5 | 15/5 | Hit: heal attacker L | |
| Vampire | vampire | sword | 5 | 5/5 | Hit: heal attacker half the damage | |
| Nutrition | nutrition | sword | 3 | 15/5 | Hit: saturation plus 2L | |
| Execute | execute | sword | 5 | none | Hit: attacker Strength | Applies only when the victim is at low health, as described; CE applies it on every hit (code read) |
| LightWeight | lightweight | sword | 3 | 15/5 | Hit: attacker Haste 5s | |
| FeedMe | feedme | axe | 5 | 10/5 | Hit: food plus 2L | Adds to food; CE sets food from saturation (code read) |
| Berserk | berserk | axe | 3 | 10/1 | Hit: attacker Strength and Mining Fatigue | |
| Blessed | blessed | axe | 3 | 10/5 | Hit: cleanse eight negative effects from attacker | |
| DoubleDamage | doubledamage | sword | 3 | 5/1 | Hit: damage x2 | |
| FastTurn | fastturn | sword | 2 | 5/5 | Hit: damage x4/3 | |
| Rekt | rekt | axe | 3 | 5/1 | Hit: damage x2 | Separate id, same effect as DoubleDamage |
| Piercing | piercing | bow | 3 | 5/5 | Arrow hit: damage x2 | |
| Fortify | fortify | armor | 3 | 10/5 | Damaged: attacker Weakness 5s | |
| Voodoo | voodoo | armor | 3 | 15/5 | Damaged: attacker Weakness 5s | Separate id, same effect as Fortify |
| Freeze | freeze | armor | 2 | 10/5 | Damaged: attacker Slowness 3s | |
| PainGiver | paingiver | armor | 4 | 10/5 | Damaged: attacker Poison 3s | |
| SmokeBomb | smokebomb | armor | 3 | 5/5 | Damaged: attacker Slowness and Blindness 3s | |
| Savior | savior | armor | 5 | 15/5 | Damaged: damage halved | |
| Maneuver | maneuver | armor | 3 | 10/5 | Damaged: hit cancelled | |
| Crouch | crouch | armor | 3 | 10/5 | Damaged while sneaking: damage reduced (10+5L)% | Chance stays as CE has it; the docs say so |
| SystemReboot | systemreboot | armor | 3 | 10/5 | Lethal hit: full heal, hit cancelled | |
| Enlightened | enlightened | armor | 5 | 10/5 | Damaged: heal L | |
| Cactus | cactus | armor | 3 | 25/25 | Damaged: attacker takes L | Generated damage activates no trigger (ADR-007) |
| Molten | molten | armor | 5 | 10/1 | Damaged: attacker on fire 2L s | |
| Insomnia | insomnia | armor | 1 | 10/5 | Worn: Nausea, Mining Fatigue, Slowness. Damaged: attacker takes the hit plus L | The description says double damage; Glintwork ships the reflected-damage reading and lists it |
| StormCaller | stormcaller | armor | 5 | 10/5 | Damaged: lightning on attacker, 5 damage nearby | Ships in 0.3.0: the area damage needs the protection checks of GW-47 |
| Adrenaline | adrenaline | boots | 3 | 15/5 | Damaged at 4 health or less: Speed burst | |
| Obliterate | obliterate | sword | 3 | 15/5 | Hit: victim launched | |
| Pull | pull | bow | 3 | 25/10 | Arrow hit: victim pulled to shooter | |
| Shockwave | shockwave | armor | 3 | 10/5 | Damaged: attacker launched | |
| BattleCry | battlecry | axe | 5 | 10/5 | Hit: enemies within 3 blocks pushed | Ships in 0.3.0: pushing secondary targets needs GW-47. Pushes away from the attacker; CE's vector uses absolute coordinates (code read) |
| Rocket | rocket | boots | 3 | 15/5 | Damaged at 8 health or less: launched away, fall damage cancelled 8s | |

### Built-in mechanics (45 keys, all in 0.3.0)

| CE key | Glintwork id | Group | Max | Chance | Behaviour | Card | Difference |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Blast | blast | pickaxe | 3 | none | Breaks 3x3 by L deep from the block list | GW-50 | Each block through the player break path; block group configurable |
| VeinMiner | veinminer | pickaxe | 6 | none | Breaks connected ores, depth L | GW-50 | Ore set is a group, not 18 fixed types |
| TreeFeller | treefeller | axe | 5 | none | Breaks up to 5L connected logs | GW-50 | The unused yml chance is not imported |
| AutoSmelt | autosmelt | pickaxe | 5 | 25/25 | Smelts ore drops, up to L bonus items | GW-51 | Uses furnace recipes |
| Furnace | furnace | pickaxe | 1 | none | Smelts ore drops | GW-51 | |
| Experience | experience | pickaxe | 3 | 25/25 | Block XP plus (L+2) | GW-51 | |
| Telepathy | telepathy | tool | 1 | none | Drops go to the inventory | GW-51 | Overflow stays at the block; containers untouched |
| GreenThumb | greenthumb | hoe | 3 | 10/10 | Right click grows a crop | GW-52 | Works; the CE grow call does nothing (code read) |
| Harvester | harvester | hoe | 1 | none | Breaks grown crops in 3x3 | GW-52 | Works; CE never breaks the extra crops (code read) |
| Tiller | tiller | hoe | 1 | none | Tills 3x3 | GW-52 | Hydration is not claimed |
| Planter | planter | hoe | 1 | none | Plants from off hand, then hotbar | GW-52 | |
| Boom | boom | bow | 3 | 20/10 | Arrow lands: 5 damage and knockback within 3 blocks | GW-53 | Deletes no item entities |
| Lightning | lightning | bow | 1 | 25/10 | Arrow lands: lightning visual, 5 damage within 2 blocks | GW-53 | |
| Sticky-Shot | sticky_shot | bow | 3 | 10/10 | Cobweb at the landing spot for 5s | GW-53 | Webs removed on disable and after a restart |
| MultiArrow | multiarrow | bow | 5 | 25/10 | L extra arrows | GW-53 | Extra arrows marked for once-per-shot effects |
| Doctor | doctor | bow | 3 | none | Arrow on a friendly player heals 1+L | GW-53 | Works with scoreboard teams |
| Headless | headless | sword | 5 | 10/10 | Kill: drops the head | GW-54 | |
| Decapitation | decapitation | axe | 5 | 10/10 | Kill: drops the head | GW-54 | Separate id, same effect as Headless |
| Inquisitive | inquisitive | sword | 5 | 50/25 | Kill: XP x(L+1) | GW-54 | |
| Charge | charge | sword | 5 | none | Player kill: killer and friends nearby get Speed | GW-54 | |
| Revenge | revenge | sword | 1 | none | Death: nearby friends of the victim get Speed, Regeneration, Haste | GW-54 | Read from the victim's sword, as described; CE reads the killer's (code read) |
| Recover | recover | armor | 1 | none | Kill: killer gets Absorption and Regeneration | GW-54 | Read from the killer's armor, as described; CE reads the victim's (code read) |
| SelfDestruct | selfdestruct | armor | 5 | none | Killed by a player: 5 damage within 3 blocks | GW-54 | Deletes no item entities and clears no drops |
| Disarmer | disarmer | sword | 3 | 5/1 | Hit a player: one armor piece moved to their inventory | GW-54 | Nothing moves when there is no room |
| Disorder | disorder | sword | 1 | 1/1 | Hit a player: hotbar shuffled | GW-54 | |
| DemonForged | demonforged | axe | 5 | 10/5 | Hit a player: extra durability damage to one armor piece | GW-54 | |
| SkillSwipe | skillswipe | sword | 5 | 5/5 | Hit a player: 4+L XP points moved to attacker | GW-54 | |
| Rage | rage | sword | 3 | none | Stacking damage multiplier, reset on idle or damage | GW-54 | Action bar by default, not chat |
| Leadership | leadership | armor | 5 | 10/5 | Damage plus half the friends nearby | GW-54 | Chance read from the wearer; CE checks the victim (code read) |
| Nursery | nursery | armor | 5 | 5/5 | Moving: heal 1 | GW-55 | Each piece read on its own |
| Implants | implants | helmet | 5 | 5/5 | Moving: food plus L | GW-55 | Works with any armor |
| Commander | commander | helmet | 5 | none | Friends within 4+L get Haste | GW-55 | Works with any armor |
| Angel | angel | armor | 5 | none | Friends within 4+L get Regeneration | GW-55 | |
| HellForged | hellforged | damaged_items | 4 | 5/5 | Moving: worn and held items regain L durability | GW-55 | Works with any armor; CE 2.9.0 fails without Angel (fixed upstream after the tag) |
| Blizzard | blizzard | armor | 1 | none | Aura: Slowness on enemies within 3 blocks | GW-55 | |
| AcidRain | acidrain | armor | 3 | 5/5 | Aura: Poison | GW-55 | |
| SandStorm | sandstorm | armor | 1 | 5/5 | Aura: Blindness | GW-55 | |
| Radiant | radiant | armor | 3 | none | Aura: fire | GW-55 | |
| Intimidate | intimidate | armor | 2 | none | Aura: Weakness | GW-55 | |
| Tamer | tamer | armor | 5 | none | Combat: L wolves | GW-56 | Capped per player and chunk |
| Guards | guards | armor | 3 | none | Combat: L iron golems | GW-56 | |
| Infestation | infestation | armor | 2 | none | Combat: 3L endermites and 3L silverfish | GW-56 | |
| Necromancer | necromancer | armor | 3 | none | Combat: 2L zombies | GW-56 | |
| BeeKeeper | beekeeper | armor | 2 | none | Combat: L bees | GW-56 | |
| Wings | wings | boots | 1 | none | Flight in allowed worlds and regions, ended by a nearby enemy | GW-57 | Never removes flight it did not grant |

Counts: 60 declarative plus 45 mechanics is 105. By release: 57 in 0.1.0 and 48 in 0.3.0.

## 7. Not determined

- Stored key casing on a real item (GW-15).
- Any "code read" row, until reproduced on a CE 2.9.0 server.
- Whether CE's admin `add` command, kits or the scrambler enforce conflicts and limits.
- What each CE hook treats as friendly.
- Formats before CE 1.8.
