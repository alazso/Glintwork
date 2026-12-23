# Changelog

All notable changes to Glintwork are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project follows
[Semantic Versioning](https://semver.org).

## [Unreleased]

### Added
- Five projectile enchantments. Boom (bow, crossbow, trident) may deal 5 damage to the hostile mob or player an
  arrow or trident struck and to the hostile mobs and players within 3 blocks of where it struck, with the look of
  an explosion; it breaks no block and starts no fire. Lightning does the same within 2 blocks, with a lightning
  bolt that is only a look. MultiArrow (bow, crossbow) may add one extra arrow per level, fanned out beside the
  shot; the extra arrows take no arrows, cannot be picked up, strike only foes and vanish once they stick.
  Sticky-Shot (bow, crossbow, trident) may leave a cobweb for 5 seconds where an arrow or trident lands, and removes
  every web it placed, also after a restart. Doctor (bow, crossbow, trident) heals a friend an arrow or trident
  reaches instead of hurting them, 1 heart at level I and half a heart more with each level, once per friend and
  shot.
- An arrow, a spectral arrow or a thrown trident carries the enchantments and levels of the item that shot it, from
  the moment it was shot. A crossbow's firework rockets and anything a dispenser shoots carry nothing.
- `projectile_hit` and `projectile_friend` take `per`: `hit` (the default), `projectile` or `shot`, how often the
  projectiles of one shot may start the enchantment. `projectile_launch` takes `per`: `projectile` (the default) or
  `shot`. Boom, Lightning, MultiArrow and Sticky-Shot use `shot`, so the side arrows of Multishot and the extra
  arrows of MultiArrow never start them. The other shipped files set no `per`, so every hit of every arrow or
  trident may start Venom, IceFreeze, Sniper, Piercing, Pull and Updraft.
- The `area_damage` effect deals damage around a centre, set with `at` (the place, the holder, the victim or the
  attacker), with `amount`, `radius`, `look` and `foes` (`hostile` or `all`). Every entity besides the one struck
  takes real damage with the holder as the attacker, so protection plugins decide for each, and each takes one of
  `engine.budget.targets`.
- The effects `multi_arrow`, with `arrows` and `spread`, under `projectile_launch`, and `cobweb`, with `duration`,
  under `projectile_hit`. A web takes one of `engine.budget.blocks`.
- The `projectile_friend` trigger answers an arrow or trident that flies through or hits a friend of its shooter,
  once per friend and shot.
- `/glintwork diagnostics` has a Projectiles section: shots, landings, extra arrows, turns, area damage, webs and
  friends reached.
- Sixteen combat enchantments. Headless (sword) and Decapitation (axe) may drop the head of the mob or player
  killed, as `heads.yml` lists it. Inquisitive (sword) may make a mob drop more XP. Recover (armor) gives Absorption
  and Regeneration for every kill. Charge (sword) gives Speed to the killer of a player and their friends nearby.
  Revenge (sword) gives Speed, Regeneration and Haste to the holder's friends near where they died. SelfDestruct
  (armor) sets off a blast where the wearer fell when a player kills them. Paralyze (sword) may slow the victim,
  deal 5 damage to the hostile mobs and players within 2 blocks of it and add as much to the hit when the victim is
  a hostile mob or a player, with a lightning bolt that is only a look. StormCaller (armor) may deal 5 damage to a
  melee attacker and to the hostile mobs and players within 2 blocks of the attacker, with the same bolt. BattleCry
  (axe) may push the foes around the holder away. Leadership (armor) may add to the wearer's hits for each friend
  nearby. Disarmer (sword) may move an armor piece of a player struck into their inventory, Disorder (sword) may
  shuffle their hotbar, DemonForged (axe) may wear down one of their armor pieces, and SkillSwipe (sword) may move
  some of their experience points to the attacker. Rage (sword) builds with each hit that lands on a foe and makes
  the later hits stronger, shown above the hotbar.
- `heads.yml` lists the head each entity drops for Headless and Decapitation, with their odds. `/glintwork reload`
  applies it. An entity the server does not have, an armor stand or a mannequin is left out with a warning. With any
  other mistake the file is not applied at a reload, and at startup the plugin does not enable until the file is
  fixed.
- The effects `area_push`, `friends_potion`, `damage_per_friend`, `drop_head`, `kill_xp`, `disarm`,
  `hotbar_shuffle`, `armor_wear`, `xp_steal` and `rage`.
- `rage` takes `display`: `action_bar`, `boss_bar` or `none`. The lines `combat.rage.bar` and `combat.rage.lost` in
  `lang/en.yml` are what it shows.
- `/glintwork diagnostics` has a Combat section: the heads and the XP that kills added to deaths, what `disarm`,
  `hotbar_shuffle`, `armor_wear` and `xp_steal` did on hits on players, and rage.
- Ten movement and aura enchantments. Nursery (armor) may heal half a heart and Implants (helmet) may restore food
  points while the wearer walks, runs, swims or glides, on a chance rolled once a second; neither acts at full
  health or on a full food bar, and riding or being carried by water does not count as moving. HellForged (any item
  that wears out) may give durability back, while the wearer moves, to each worn or held item that carries it, by
  the level that item holds; it needs no other enchantment and repairs no other item. Commander (helmet) gives
  Haste to the friends within 5 blocks of the wearer, one block more with each level, and Angel (armor) gives them
  Regeneration, both kept topped up while the friends stay near; the wearer gets neither. Blizzard (armor) gives
  Slowness to the players within 3 blocks of the wearer who are not friends, and Intimidate (armor) gives them
  Weakness. AcidRain (armor) may give them Poison, which never kills, and SandStorm (armor) may give them
  Blindness, on a chance rolled once a second. Radiant (armor) sets them on fire; Fire Protection shortens the
  fire, and it never spreads to blocks. These five auras act at most once every 5 seconds for each wearer, reach
  only players in clear sight of the wearer, let protection plugins decide for each of them, and never reach mobs,
  villagers, animals or armor stands.
- The `interval` trigger fires once a second, on the player's own thread, for each player who wears or holds, in a
  slot where it counts, an item with an enchantment that answers it. A player who wears or holds none has no check
  and costs nothing, and mobs, armor stands and mannequins never run it. `/glintwork info` says an enchantment with
  an `interval` trigger without a chance always acts while its item is worn or held.
- The conditions `moving`, `food_below` and `repairable`. `moving` holds, under `interval` only, when the wearer
  moved on their own since the check a second before: at least `blocks` (1 by default) and at most 64 blocks, while
  steering, riding nothing and having turned the view within `turned-within` (1 minute by default). `food_below`
  holds while a player's food level is under `food`. `repairable` holds when an item that carries the enchantment,
  in a slot where it counts, has lost durability it can regain.
- The effects `repair`, `aura_potion` and `aura_fire`. `repair` gives each item that carries the enchantment, in a
  slot where it counts, `amount` durability at the level that item holds, at most what it has lost, and loads under
  `interval` only, as `moving` does. `aura_potion` gives harmful potion effects and `aura_fire` sets on fire the
  entities within `radius` of the wearer that `foes` names: `players` by default, `hostile` or `all`. Each player
  an aura reaches asks protection first, through the rules and `protection.unhooked-pvp-check`, and `aura_fire`
  then fires the server's fire event. A cancelled probe for an aura is kept for 30 seconds, apart from the answers
  for other effects between the same two players.
- `friends_potion` gives a potion effect only to a friend, or to the holder with `holder: true`, who has less of it
  left than its duration, at that level or higher, so a stronger or longer effect, such as Haste II from a beacon,
  is kept and not sent again. It takes one of `engine.budget.targets` only for each friend it gives something to.
  `renew` lowers how much may be left: Commander and Angel use `renew: 11s`, so their effects never run out or blink
  while friends stay near.
- The permission `glintwork.bypass.aura`, default false: a player for whom it is set to true is never reached by an
  aura. Operators do not have it unless it is given, while the players of a LuckPerms group with `*` or
  `glintwork.*` have it unless the group is also given `glintwork.bypass.aura` set to false.
- `/glintwork diagnostics` has a Movement and auras section: the checks each second that run and why they stopped,
  repairs, and the entities auras reached, passed over and stopped.
- `/glintwork explain <player> <enchantment>` shows, under Checked each second, the latest check of each `interval`
  trigger of that enchantment and the last check that fired, kept apart from the attempts of other triggers, so an
  enchantment checked every second never pushes the hits of a fight out of the last attempts the command shows.
- Five ally enchantments. Tamer, Guards, Infestation, Necromancer and BeeKeeper (armor) call wolves, iron golems,
  endermites and silverfish, zombies or bees when a mob or a player hits the wearer in melee or with a projectile,
  at most once every 30 seconds per enchantment, and give the wait back when none came. Allies last 30 seconds,
  fight only the wearer's foes and never the wearer, friends, the wearer's pets or each other, and the wearer and
  friends cannot hurt them. They appear only where the wearer may build, through the server's spawn event. They drop
  nothing, change no block, call no other mob, ride nothing, and are gone when the wearer leaves, dies, changes
  world or goes into creative or spectator mode, and after a restart.
- The `summon` effect, with `mob`, `count`, `lifetime` and `target`, under `damage_taken`, `melee_hit` and
  `projectile_hit`.
- `engine.allies.per-player` (16) and `engine.allies.per-chunk` (24) cap the allies out at once, per player and by
  the chunks they were called from.
- Area damage, auras and MultiArrow's extra arrows spare the player's own allies, and an ally of a friend counts as
  a friend.
- `/glintwork diagnostics` has an Ally summons section: the allies out now, those summoned and not summoned and why,
  why allies went, and the targets and hits that were stopped.
- `/glintwork explain` names why a summon called fewer allies than its count, or none.
- Wings (boots) lets a player in survival or adventure fly in the worlds and regions `enchantments/wings.yml` lists,
  the world named `world` as shipped. Another player who is not a friend, within 25 blocks and in clear sight, ends
  the flight 3 seconds after a warning above the hotbar, and the fall damage of that landing is cancelled; so is the
  landing after the boots come off in the air, or after a quit in the air. A flying wearer cannot fly out of the
  area. Flight from creative, spectator or another plugin is never taken away: Glintwork removes only the flight it
  gave.
- The `flight` effect, with `worlds`, `regions`, `enemy-radius` and `warning`, under `interval` only. Its trigger
  takes no `chance`, `cooldown` or `conditions`, so each check runs, and an enchantment holds one `flight` effect at
  most.
- The permission `glintwork.bypass.wings`, default false, keeps a player's flight when an enemy comes near.
  Operators do not have it unless it is given, while the players of a LuckPerms group with `*` or `glintwork.*` have
  it unless the group is also given `glintwork.bypass.wings` set to false.
- The lines `movement.flight.warning`, `movement.flight.ended` and `movement.flight.left` in `lang/en.yml`.
- `/glintwork diagnostics` has Flight lines in the Movement and auras section: the players flying now, the flights
  given, the warnings, the moves stopped at the border, the landings cushioned, and why flights ended.
- `/glintwork import crazyenchantments` lists what an import of the files in `plugins/CrazyEnchantments` would
  change, and `/glintwork import crazyenchantments apply` makes the changes. An apply names what puts them in
  effect: `/glintwork reload` for the changed files, and a restart of the server for `import.ce-aliases`. The files
  of CrazyEnchantments are never changed.
- From `Enchantments.yml` the import carries over the values a server edited: `Enabled`, `MaxPower`,
  `Enchantment-Type`, `Categories`, `Conflicts` and the `Chance-System`, the last as the file writes it. A value
  that equals the CrazyEnchantments default is left alone. It changes one line for each value in the matching file
  of `plugins/Glintwork/enchantments`, keeps comments, and first copies each file it changes to `backups/import`.
- The import also carries over an edited `Name` and an edited description of `Enchantments.yml`, as
  `enchant.<id>.name` and `enchant.<id>.description` in the language file of `locale.default`. Each text is written
  as plain text on one line: colors are not imported, since Glintwork colors a name by its category, and the
  "Found in" lines of a description are left out. `Info.Name` is not imported and is reported when it differs from
  the name. Glintwork recognises the lore of items CrazyEnchantments enchanted by the names of
  `plugins/CrazyEnchantments/Enchantments.yml`, which it remembers at each start: keep that file until Glintwork has
  started with it once.
- The import carries over the items a server added to a type in `Enchantment-Types.yml`, or took out of one, to the
  `materials` and `exclude` lists of the item group of that type in `groups.yml`. A group keeps every item
  CrazyEnchantments never listed, such as copper tools, and a group that includes a changed group gets a line that
  keeps its own items as its type lists them. A type CrazyEnchantments does not ship only adds items, and only to
  an item group that already exists. An entry that is no item of the server is reported and never read as stone.
  The menu items of `Enchantment-Types.yml` are not imported.
- The import carries over the category values a server edited in the `config.yml` of CrazyEnchantments to
  `categories.yml`: `Cost` with `Currency`, `Rarity`, the `SuccessPercent`, `DestroyPercent` and `LvlRange` ranges
  with `MaxLvlToggle`, and the lost book under `lost-book`: `LostBook.InGUI` as `enabled`, and `LostBook.Cost` with
  `LostBook.Currency` as its price. `Vault` becomes `money`, `XP_Level` becomes `xp_levels` and `XP_Total` becomes
  `xp_points`. A category is matched by its name in lower case.
- The import carries over these edited settings of that file to the `config.yml` of Glintwork: `Default-Limit` and
  `Default-Base-Limit` (`enchanting.limit`, `enchanting.base-limit`), `Change-On-Fail`
  (`books.fail-takes-slot`), `IncludeVanillaEnchantments` (`enchanting.count-vanilla`), `Armor-Upgrade.Toggle` and
  `Enchantment-Break` (`books.upgrade`, `books.upgrade-destroy`), `Right-Click-Book-Description`
  (`info.book-right-click`), `Right-Click-Enchantment-Table` (`shop.enchanting-table`), `Scrambler.GUI.Toggle`
  (`scrambler.animation`), `Lose-Protection-On-Death` (`protection-crystals.lose-protection-on-death`),
  `BlackSmith.Transaction.Currency` (`blacksmith.currency`) and a `Toggle-Metrics` of `false`
  (`metrics.enabled`). The base limit is never written above the limit, and with `MaxAmountOfEnchantmentsToggle`
  off no limit is imported.
- A value is written on the line of its key, so comments and the order of both files stay, and only when it differs
  from what the file of Glintwork holds: a second import changes nothing. A value Glintwork does not take, such as
  a negative cost or an unknown currency, is reported and left out, and the other values are still written.
- Every other setting of that `config.yml` that a server edited and the import does not carry over gets one line
  that names the key of Glintwork to set by hand, or says that Glintwork has no such setting. A file at the defaults
  of CrazyEnchantments 2.9.0 or 2.8.1 gives no such line. The import also says where the defaults of the two plugins
  differ: the lost books in the shop, the limits, and the firework and sound of a lost book.
- The import carries over the shop items a server edited in the `config.yml` of CrazyEnchantments to `shop.items` of
  the `config.yml` of Glintwork: `InGUI`, `Costs.<item>.Cost` and `Costs.<item>.Currency` of the scrambler, the two
  crystals, the three scrolls, success dust and destroy dust, written as `enabled`, `cost` and `currency`. `InGUI`
  is carried over only when it is edited, so an item whose cost alone is raised stays on sale. `Cost` and `Currency`
  are read as one price: when one of them is edited, the item gets both as CrazyEnchantments had them, since a cost
  means nothing without its currency, and the line says so when the currency comes along. An item or lost book that
  CrazyEnchantments was set to sell at its default price keeps the price of Glintwork, and the import names the
  difference.
- The import carries over the shop layout a server edited in the `config.yml` of CrazyEnchantments to
  `menus/shop.yml`: `GUISize` as `rows`, and the `Slot` and `Item` of each category, of the blacksmith, the tinkerer
  and the info as `slot` and `material`. Slots are counted from 0 there, so slot 11 becomes 10. One of these buttons
  with `InGUI: false` loses its entry. The `Slot` and `Item` of the scrambler are carried over only while
  CrazyEnchantments sold the scrambler in its shop (`Settings.Scrambler.InGUI: true`), and its button keeps its
  entry. A button whose slot is taken or outside the rows is not moved and gets a line that says why, and the other
  buttons are still written. A category whose button the shop file lacks, such as one the import adds, takes the
  first free slot after its own when another button holds it, counting on from slot 0 after the last slot, and its
  line names that slot and the button that holds its own. With no free slot it gets a line to add it by hand.
- The import adds a category that a server made in the `config.yml` of CrazyEnchantments to `categories.yml`, with
  its cost, currency, rarity, ranges and lost book, gives it a button in `menus/shop.yml` from its `Slot` and
  `Item` and its name in the language file of `locale.default`, and accepts it in the `Categories` of an
  enchantment in the same import. A later import carries over a changed `Name` as well. Its id is the name in
  lower case. A name that cannot be an id, or a value Glintwork does not take, is reported and the category is not
  added. Set `color` for a new category by hand, and restart the server to see its button. One of the four
  categories CrazyEnchantments ships with that `categories.yml` no longer has is not added again.
- The import carries over an edited `SuccessChance` and `DestroyChance` of the black scroll
  (`scrolls.black.success`, `scrolls.black.destroy`) and an edited `Dust-Toggle` of the mystery dust: under
  `dust.mystery`, a dust that is switched off gets the share 0 and the others get equal shares. An edited
  `PercentRange` of success or destroy dust becomes `shop.items.<dust>.percent` when it holds one percent. A wider
  range is reported, since Glintwork sells a dust of one percent.
- `CESuccessOverride`, `CEFailureOverride`, the chance of a protection crystal and the costs of the blacksmith are
  not imported, since they work another way in Glintwork: each gets a line that names what to set by hand. The
  import also names the items CrazyEnchantments did not sell in its shop, the prices that differ, and the lost books
  it sold for another price.
- The import carries over the tinkerer amounts a server edited in `Tinker.yml` to `items.enchantments` of
  `tinkerer.yml`: the amounts under `Vanilla-Enchantments`, by their old names such as `DAMAGE_ALL`, and the `Items`
  amount of each CrazyEnchantments enchantment. `Currency` `Vault` or `XP_Level` sets `currency` and `items.reward`.
  The `Book` amounts are not imported and are reported, since a book of Glintwork is paid by `books`. A key
  CrazyEnchantments never read, such as `SHARPNESS`, is reported with the key to set. `Settings.Tinker-Version`,
  which CrazyEnchantments 2.8.1 writes, gets no line.
- An entry under `enchantments` of `tinkerer.yml` is an amount per level, or `{base: 20, per-level: 1}`: 20 for
  holding the enchantment and 1 more for each of its levels.
- The import carries over an edited `BlockList.yml`: the block group `blast_blocks` of `groups.yml` then holds
  exactly the blocks of the list. A name that is no block is reported and left out. `groups.yml` is written once
  and copied once, also when the item types change it in the same import.
- The import carries over the texts a server edited in the `config.yml` and the `Tinker.yml` of CrazyEnchantments
  to the language file of `locale.default`: the category names, the shop title, the lore of a book, the names and
  lore of the lost book, the scrambler, the crystals, the dusts, the scrolls and the bottle of experience, the two
  protected lines, the count after a name, the Blacksmith, Tinkerer and Info buttons, the price line of the
  blacksmith, the titles of the scrambler, blacksmith and tinkerer menus, and the trade button of the tinkerer.
  Each text is written as plain text and keeps the style its line has in the language file: colors are not
  imported. `%category%`, `%percent%`, `%amount%`, `%cost%`, `%total%`, `%success_rate%`, `%destroy_rate%` and
  `%description%` become the placeholders of Glintwork, each in the text that has it by default. `%total%` is
  carried over only while `Settings.Currency` of `Tinker.yml` is `XP_Total`, and `%percent%` only in the lore of
  success, destroy and mystery dust: Glintwork has no such number in a dust name or in the lore of failed dust. A
  text with a placeholder that has no equal is reported with the key to set by hand. The language file is written
  once and copied once, also when the names of `Enchantments.yml` change it in the same import.
- `HeadMap.yml` is not imported: CrazyEnchantments 2.9.0 never used its numbers. An edited file is reported with
  the key of `heads.yml` to set. `Messages.yml` is not imported, and the import says so.
- Every `/glintwork import crazyenchantments`, preview or apply, also writes its full report to a new file in
  `plugins/Glintwork/imports` and names that file. The report is grouped by the file of CrazyEnchantments: what is
  imported, what to set by hand, what needs a fix before another import, and what is not imported. The 10 previews
  and the 20 applies written last are kept, also when the clocks go back or the time zone of the server changes. A
  preview writes that one file and changes nothing else. The name of the file and its `Time` line give the time in
  the time zone of the server, and the line shows its offset, such as `-08:00`. The copies in `backups/import` keep
  UTC in their names.
- The import reads `GKitz.yml` and `Data.yml` and says how many kits and kit cooldowns they hold, with the names of
  the kits. Kits are not imported in this version. The three kits CrazyEnchantments ships with are a note, and
  edited or added kits count as not imported.
- The import counts the items in the CrazyEnchantments format on the players who are online, as a sample.
  Glintwork reads such an item when it is next used, wherever it is. An item Glintwork has written is not counted.
- Chat shows at most 12 lines of each kind of an import and points to the file for the rest. It shows every line
  when the file cannot be written.
- An import that changes nothing because a file has errors says to fix them and import again.
- The permission `glintwork.admin.import`, for operators.
- The command names of CrazyEnchantments run Glintwork commands when `import.ce-aliases` in `config.yml` is true.
  `/ce`, `/enchanter` and `/crazyenchantments` take `add`, `remove`, `book`, `lostbook` (`lb`), `dust`, `scroll`,
  `crystal`, `scrambler`, `slotcrystal`, `bottle`, `check`, `info`, `limit`, `help` and `reload` with the arguments
  in the order CrazyEnchantments 2.9.0 took them, so a line such as `/ce book Gears 1 1 Steve` works as it did.
  `/tinkerer`, `/tinker`, `/blacksmith`, `/bsmith` and `/bs` open the two menus, also with `-p <player>`. A name
  another plugin has stays with that plugin, `/gkitz` is not taken, and `spawn`, `debug` and `migrate` answer that
  Glintwork has no such command. Each command asks for the Glintwork permission of the command it runs. The
  setting is off in new installs, is read when the server starts, and does nothing while CrazyEnchantments is on
  the server.
- `/glintwork import crazyenchantments apply` sets `import.ce-aliases` to true, and the preview shows the line. An
  apply that turns it on says to restart the server, in chat and in the report file, also when it says to run
  `/glintwork reload` for the other files it changed.
- `/glintwork import crazyenchantments permissions` lists which Glintwork permission stands for each permission
  of CrazyEnchantments 2.9.0. With LuckPerms on the server it lists the LuckPerms commands that give the
  Glintwork permission to every group and player that holds a CrazyEnchantments one, and changes nothing itself.
  `/glintwork import crazyenchantments permissions table` always shows the table. Permissions are not aliased:
  a `crazyenchantments.*` permission gives nothing in Glintwork.
- `/glintwork tinkerer <player>` and `/glintwork blacksmith <player>` open the menu for another player, with
  `glintwork.admin.tinkerer` and `glintwork.admin.blacksmith`, both for operators.
- `/glintwork import finalize` ends the fallback to CrazyEnchantments. It first explains what it does and shows a
  code; `/glintwork import finalize <code>` within 60 seconds, by the player or the console that asked for the
  code, makes it final. A wrong or late code changes nothing and needs a new one. It needs the new permission
  `glintwork.admin.import.finalize`, for operators, and `glintwork.admin.import`. Until then a server that had
  CrazyEnchantments keeps the CrazyEnchantments data of every item Glintwork changes in step, so CrazyEnchantments
  can be put back. It is refused while CrazyEnchantments is on the server.
- After the finalize Glintwork writes no CrazyEnchantments data and removes it from items a few at a time: the
  inventory and ender chest of a player who joins, chests, barrels, shulker boxes, hoppers, dispensers and droppers
  a player opens, and items a player picks up, selects or uses. The item keeps every enchantment, level, slot and
  protection, and every lore line that is not a CrazyEnchantments enchantment or protection line. Books, dust,
  scrolls, crystals and the other items keep their name and lore. Data of an enchantment Glintwork does not know
  stays on the item, as does every value Glintwork cannot read. Only a restore of a server backup brings the
  CrazyEnchantments data back.
- Glintwork remembers the enchantment names of `Enchantments.yml` and the two protection texts of `config.yml` of
  CrazyEnchantments in `crazyenchantments.lore.yml` of its own folder, at each start that finds those files. Once
  the import is applied, the CrazyEnchantments folder can be deleted: the old lore lines are still recognised and
  removed from items.
- Items inside shulker boxes that lie in an inventory, inside bundles, in containers nobody opens, in item frames,
  on armor stands and mobs, on the ground and of players who are offline are not searched. They keep working, since
  Glintwork still reads CrazyEnchantments data, and are converted once a player holds them.
- `/glintwork diagnostics` says whether the import is finalized, how many items were converted and how many were
  left as they were.
- Eight enchantments of Glintwork's own, which CrazyEnchantments does not have, in the new category `glintwork`.
  Last Stand (chestplate) gives its wearer Resistance II and Regeneration II for 4 seconds, 1 second more with each
  level, when a melee hit or any projectile, such as an arrow, a trident, a fireball or a shulker bullet, hits them
  at 3 hearts or less, at most once a minute. Blood Pact (helmet) makes its wearer deal 5% more melee damage with
  each level and take as much more from melee hits and from the damage an enchantment deals to them, such as the
  blast of Boom. Frenzy (sword, axe) gives Haste for 3 seconds on a hit within 3 seconds of the one before, Haste II
  at level II. Blackout (axe) may give a player it hits Darkness for 5 seconds. Tremor (mace), on a hit made after a
  fall of 3 blocks or more, deals 3 damage, 1 more with each level, to the hostile mobs and players within 3 blocks
  of the victim and adds as much to the hit when the victim is a hostile mob or a player, at most once every 5
  seconds; friends are spared and protection plugins decide for each entity around the victim. Updraft (crossbow,
  trident) may give who an arrow or trident hits Levitation II for 1 second, a quarter of a second more with each
  level. Lucky Catch (fishing rod) gives Luck of its level for 30 seconds on reeling in, and on a bite that is
  missed, at most once every 2 minutes. Spiked Hook (fishing rod) poisons a mob or a player the hook reels in for 3
  seconds, 1 second more with each level, where protection plugins allow it. A rod with Lucky Catch or Spiked Hook
  counts in either hand. Each is a file in `enchantments/` that can be edited, switched off with `enabled: false` or
  deleted like any other.
- The waits of Last Stand and Lucky Catch end when the player leaves the server, as every `cooldown` of a definition
  file does.
- The category `glintwork` in `categories.yml` holds these enchantments. Its books cost what legendary books cost
  and have the same success and destroy ranges, with levels 1 to 3, and it sells no lost book. Its button is on slot
  31 of `menus/shop.yml`, and its name is `category.glintwork.name` in the lang files.
- A server that wants none of them sold removes `glintwork` under `categories` in `menus/shop.yml`: the enchantments
  stay loaded and work on items that hold them. Setting `enabled: false` in their files, or deleting the files,
  switches them off. Taking the `glintwork` block out of `categories.yml` does neither: the category then has the
  plugin's numbers.
- A server that updates receives the eight files once, enabled, so they work on items that hold them. Its shop does
  not sell them until `menus/shop.yml` has `glintwork` with a slot and a material under `categories` and
  `/glintwork reload` runs; the log says so once, at the first start that finishes after the files were written. Its
  `categories.yml` is not changed: the category has the plugin's numbers until the file has a category named
  `glintwork`. A file that was deleted does not come back, and a file that exists is not replaced.
- The CrazyEnchantments import leaves the category `glintwork`, its button and its enchantments as they are.
- The `fallen` condition for definition files holds when the holder, or the `target` it names, has fallen at
  least `blocks` blocks since it last stood on the ground.

### Changed
- Venom, IceFreeze, Sniper, Piercing and Pull go on crossbows and tridents in new installs. A server that already
  has their files keeps them on bows until their `groups` line reads `groups: [bow, crossbow, trident]` and
  `/glintwork reload` runs. Their descriptions in a `lang/en.yml` already on the server keep the old text, "An arrow
  may", until they are changed or removed.
- A `damage_taken` trigger whose effects only change the hit or heal the wearer also answers damage an enchantment
  causes, so Savior, Crouch, Maneuver, SystemReboot and Enlightened work against the damage Cactus and Insomnia deal
  back and the damage Boom and Lightning deal around the entity struck.
- An enchantment on several worn or held items makes one attempt per trigger, at its highest level. Savior on four
  pieces no longer halves a hit four times, and Maneuver, Enlightened, Cactus, Insomnia and PainGiver on several
  pieces answer once per hit.
- `projectile_launch` and a projectile landing on a block run their effects only once no plugin cancelled the
  event. A launch or landing that a plugin cancels runs nothing and gives the cooldown back.
- `kill` and `death` run their effects once the death stands, so a death a plugin cancels runs nothing.
  Destroying an armor stand or a mannequin starts neither, and a player who kills themselves starts no `kill`.
- `interact`, `sneak`, `move_block` and `fish` run their effects once the click, the sneak, the move or the reel
  stands, so one a plugin cancels runs nothing and gives the cooldown back. A click counts as cancelled when a
  plugin denied the use of the item, and a move when a plugin cancelled it or sent the player somewhere other than
  the block it went into.
- An enchantment whose effects all changed nothing does not use its cooldown, and `/glintwork explain` shows the
  attempt as `unchanged`, with the reason. An effect whose target the trigger does not have, such as an attacker
  when a fall hurts the holder, counts as unchanged too. Doctor, Enlightened, Lifesteal and Vampire show it when the
  one they heal is at full health, FeedMe when the food bar is full, Nutrition when the saturation is as high as the
  food level and Revenge when no friend is near. SystemReboot still counts as fired, because it stops the hit. Each
  trigger line in the Engine section of `/glintwork diagnostics` counts these attempts as unchanged, apart from
  fired, and the usage statistics count only the attempts that did something.
- `heal` on a target at full health heals nothing and fires no event other plugins see.
- `/glintwork transactions` and the times of the last failure in the Protection and Relations sections of
  `/glintwork diagnostics` are in the time zone of the server with its offset, as the head of the diagnostics file
  is. `transactions.log` keeps UTC.

### Fixed
- `fish` fires when the line is reeled in or when a bite is missed, and no longer also when a fish swims toward the
  bobber, which ran its enchantments twice for one catch.
- Over RCON, a Glintwork command whose answer comes after it ends, such as `/glintwork import crazyenchantments`,
  its `apply` and `permissions`, `/glintwork diagnostics` and the commands that give items or change a held item,
  answers at once that the result shows in the server console, and the result goes there. Players and the console
  get the answer as before.
- `/glintwork info` and the info menu show the chance of an enchantment in one line when two of its triggers
  are the same and have the same chance, and no longer show that line twice.

## [0.2.0] - 2026-12-20

### Added
- Enchantments are read from `plugins/Glintwork/enchantments`, one `<id>.yml` file each. A file with a mistake
  is not loaded, and the console names the file, the key and a fix for each mistake. The other files still load.
- A conflict that names an enchantment that did not load is a warning, and the file that lists it still loads.
- `groups.yml` names the sets of items enchantments apply to. A group lists item ids and vanilla item tags, may
  include other groups and may exclude items. The defaults cover the ten CrazyEnchantments item types and add
  crossbow, trident, mace, spear, shield, elytra, fishing rod and copper gear.
- `categories.yml` holds the tiers: rarity, cost, currency, success, destroy and level ranges, and color. The
  defaults are Common, Rare, Legendary and Mythical with the CrazyEnchantments default numbers.
- A mistake in `groups.yml` or `categories.yml` is named in the console with its key and a fix. At startup the
  plugin does not enable until the file is fixed.
- Enchantments are stored on items in Glintwork's own data, never in lore. An enchantment whose file is missing or
  has `enabled: false` stays on the item and does nothing. An item cleaned of its last enchantment holds no
  Glintwork or CrazyEnchantments data and stacks with a fresh one.
- An enchanted item shows one lore line for each enchantment and the enchanted glint. Lore from other plugins
  keeps its place. `config.yml` sets where the lines go (`lore.position`), their order (`lore.sort`), whether a
  line takes the color of its category (`lore.color-by-category`), whether the level of a one-level enchantment
  is hidden (`lore.hide-level-at-max-one`) and the glint (`lore.glint`).
- `lang/en.yml` holds the lore line templates and the names of enchantments and categories. Renaming an
  enchantment there changes how it is shown and never which enchantment an item holds.
- Enchantments act on fifteen triggers: melee hit, damage taken, projectile launch and hit, block break, block
  mined and block drop, interact, using the item on a block, kill, death, equipment change, sneak, moving to
  another block and fishing. Each trigger has a `chance` and a `cooldown`, and the enchantments of a bow travel
  with its arrow.
- Damage and other events that an enchantment causes activate no enchantment, so two reflecting enchantments end
  after one exchange. A trigger with `on-generated: true` answers such an event once.
- A player with the permission `glintwork.deny.<id>` set gets nothing from that enchantment: no trigger runs and
  nothing it gives while worn applies. Triggers and `/glintwork inspect` read the permission at once; worn effects
  follow within two seconds, without a change of equipment. `/glintwork explain` shows when the worn effects of an
  enchantment were withheld or given again, and the Engine section of `/glintwork diagnostics` shows the check, how
  often it ran, the players watched and the worn enchantments withheld.
- `config.yml` has `engine.budget.targets` and `engine.budget.blocks`, the most one activation may affect, and
  `engine.mobs`, which decides whether mobs use the enchantments on their gear.
- An enchantment gives a potion effect or changes an attribute for as long as its item is worn, with the
  `passive` list of its file. Where two worn items give the same thing, the stronger one counts. Taking the item
  off removes what it gave at once and leaves a potion effect of the same type from another source in place.
- Effects for enchantment files: `potion`, `cleanse`, `heal`, `feed`, `damage`, `damage_multiply`, `damage_add`,
  `damage_reduce`, `damage_cancel`, `ignite`, `extinguish`, `launch`, `push`, `pull`, `lightning`, `message`,
  `sound` and `particle`. An effect acts on the `target` it names: `self`, `victim` or `attacker`.
- Conditions for enchantment files: `damage_cause`, `health_below`, `sneaking`, `target_type`, `world` and
  `item_group`.
- A value outside the range of its option, such as a potion longer than one hour or more than 1024 damage, is an
  error when the file is read, with the range in the message.
- 68 enchantments ship in the `enchantments` folder, with the levels, categories and chances of
  CrazyEnchantments: the potion effects of worn armor, the sword, axe and bow effects on a hit, the armor effects
  on being hit, the mining tools Blast, VeinMiner and TreeFeller, the farming tools GreenThumb, Harvester, Tiller
  and Planter, and the drop tools AutoSmelt, Furnace, Experience and Telepathy. The categories of the mining,
  farming and drop tools are Glintwork's own. Each file is written once. `received-enchantments.txt` lists the
  files a server already got, so a deleted file stays deleted and a later version adds only its new files.
- The effect `mark` and the condition `marked` let an enchantment remember something for a time, as Rocket does
  for its eight seconds without fall damage. The condition `health_at_most` compares with a number of half
  hearts, and `push` and `pull` take `from` to name who the movement is measured from.
- `potion` and `ignite` take `duration-per-level`, and `heal` and `damage` take `hit-percent`, a share of the
  damage of the hit. The condition `lethal` holds when the hit would take the last health of the wearer.
- `enchantments/example.yml` is a commented enchantment to copy from. It ships switched off; `enabled: true`
  turns it on.
- One set of rules decides whether an enchantment may go on an item: the item group, conflicts in either
  direction, the highest level, the limit of `enchanting.limit` (10) and, with `enchanting.require-permission`,
  the permission `glintwork.enchant.<id>`. `enchanting.count-vanilla` makes vanilla enchantments count toward
  the limit. `glintwork.bypass.policy` lets an admin command go past the rules, and each use is written to the log.
- Enchantment books: a book holds an enchantment, a level, a success percent and a destroy percent, and is
  applied by picking it up and clicking it on an item. The success percent is the chance that the enchantment
  goes on, and the destroy percent is the chance that a book that fails destroys the item, rolled in the order
  of CrazyEnchantments: success first, destroy only for a book that fails. Any other fail uses up the book
  without destroying the item.
  The lore of a book and every line that names both of its rates say "destroy if it fails". A refused book is
  not used up. The `books` section of `config.yml` sets whether a book may raise a level, what a destroyed raise
  loses, whether a fail of a new enchantment that does not destroy takes a place of the limit, and whether
  creative mode may apply one. A fail that takes a place tells the player, with the places left.
- `/glintwork` (alias `/gw`): `add` and `remove` change the held item, `book` gives enchantment books, `give`
  hands out an item with an enchantment, `reload` reads every file again, `validate` lists the errors of the
  files without putting anything in effect, and `help` lists what the sender may use. The player comes last and
  defaults to the sender. Each admin subcommand has its permission `glintwork.admin.<name>` (default op), grouped
  under `glintwork.admin.*`; `glintwork.player.*` (default everyone) holds `glintwork.player.help`.
- `/glintwork inspect [player]` lists the enchantments on held and worn items with whether each is active and
  why not. `/glintwork explain <player> <enchantment>` shows the last ten attempts of an enchantment for a player:
  the trigger, the outcome and what decided it. `/glintwork diagnostics` writes a file to the `diagnostics` folder
  with versions, file errors, engine counters, the config files and recent log lines.
- Languages: each file in the `lang` folder is a language, and `locale.default` and `locale.per-player` in
  `config.yml` choose which one a player sees. A key a language lacks is shown in English, and an update adds
  its new keys to `lang/en.yml` without touching the text already there.
- Every enchantment has a description in `lang/en.yml`, shown on its book.
- `metrics.enabled` in `config.yml` is the one switch for pseudonymous usage statistics and error reports, and the
  comment above it lists what is sent. `/glintwork diagnostics` shows whether each service is running.
- Enchantment books cannot be used up by a villager trade, an anvil, a grindstone, an enchanting table, a
  crafting grid, a crafter, a smithing table, a cartography table, a loom, a stonecutter, a brewing stand, a
  furnace, a campfire, a composter or a beacon. In a villager trade, an anvil, a grindstone, a cartography table, a
  loom or a stonecutter whose input holds a book or another Glintwork token, a double click that gathers items to
  the cursor does nothing. Plain books and vanilla enchanted books work as before.
- `enchanting.grindstone-removes` in `config.yml` decides whether a grindstone also removes the Glintwork
  enchantments of an item. It is off by default.
- With CrazyEnchantments on the same server, Glintwork stands by: no enchantment runs, no item is changed, and
  the console and `/glintwork status` say why. `/glintwork inspect` still works. Glintwork runs again after
  CrazyEnchantments is removed and the server restarted. While it stands by, the potion effects and attribute
  changes of worn enchantments are taken off players and mobs.
- `/glintwork reload` handles each enchantment file by itself: a file with a mistake keeps what it had in
  effect, or is left out when it is new, and every other file takes effect. Worn effects follow the new files
  at once.
- Where `glintwork.enchant.<id>` is not set for a player, `glintwork.enchant.*` decides, which every player has
  by default.
- `/glintwork status` says whether Glintwork runs or stands by. Its permission is `glintwork.admin.status`.
- Prices are paid in one of three currencies, named by id: `xp_levels`, `xp_points` (counted exactly as the game
  counts experience) and `money`. The shop is the first thing that charges a price.
- `/glintwork` without a subcommand opens the shop for a player. Each category of `categories.yml` has a button
  that sells one random enabled book of the category for its cost, with a level, a success percent and a destroy
  percent drawn from the ranges of the category. The console, and a player without `glintwork.player.shop`, get
  the list of commands as before.
- `menus/shop.yml` places the buttons of the shop: rows, filler, and the slot and item of each button. It holds
  no text. Every name and lore line of the shop is in `lang/en.yml` under `gui.shop`, and a button shows the
  cost, currency and ranges of its category from `categories.yml`. While `books.fail-takes-slot` is on, a
  category button also says that a book that fails without destroying takes a place, unless it raises a level
  (`gui.shop.category.lore-fail-slot`). `/glintwork reload` applies the file, and a file with a mistake keeps the
  last layout.
- A purchase with a full inventory is refused before the payment. A book that cannot be given after the payment
  is refunded, and the player is told. A category with no enabled enchantment shows as not for sale and charges
  nothing. A double click buys one book. `/glintwork reload` redraws every open shop, and a click on a button
  drawn before its category changed charges nothing.
- `shop.enchanting-table` in `config.yml` makes a right click on an enchanting table open the shop in place of
  the table. It is off by default, and a sneaking player still gets the table.
- The permission `glintwork.player.shop` lets a player open the shop and buy from it. Every player has it by
  default, and `glintwork.player.*` grants it.
- Lost books: a lost book names a category, and a right click with it in the main hand or the off hand turns it
  into one random enabled book of that category, with a level, a success percent and a destroy percent drawn from
  the ranges of the category. A single lost book is replaced in its own slot, so it opens with a full inventory.
  A stack loses one lost book and needs one free slot, and without one the player is told and nothing is taken.
  A lost book of a category that is gone or has no enabled enchantment stays closed and says why.
- A right click with a lost book on a block that answers a click, such as a chest, uses the block and leaves the
  lost book closed. A sneaking click opens the lost book. Two fast clicks open one lost book.
- `/glintwork lostbook <category> [amount] [player]` gives lost books. Its permission is
  `glintwork.admin.lostbook`, which `glintwork.admin.*` grants.
- `lost-books.sound` (on) and `lost-books.firework` (off) in `config.yml` add a sound and a firework to an opened
  lost book. The firework has the color of the category and damages nothing.
- A CrazyEnchantments lost book opens as a Glintwork one when Glintwork has a category with its name. A Glintwork
  lost book cannot be used as a plain book in any station, the same as an enchantment book.
- Dust: success dust raises the success percent of an enchantment book and destroy dust lowers its destroy
  percent, each by the percent of the dust and within 0 to 100. A player picks the dust up and clicks it on a
  single book in their own inventory, and one dust is used up. Success dust on a book at 100 success, destroy
  dust on a book at 0 destroy or at 100 success, which never fails, a stack of books, and failed or mystery dust
  on a book use up nothing and tell the player why.
- Mystery dust turns into success, destroy or failed dust on a right click with it in the main hand or the off
  hand. A single mystery dust is replaced in its own slot, so it opens with a full inventory. A stack loses one
  and needs one free slot. Every failed dust is the same item, so failed dust stacks.
- `dust.mystery` in `config.yml` sets the shares of the three outcomes (`success`, `destroy`, `failed`: 40, 40
  and 20) and the lowest percent of the new dust (`lowest`: 1). The highest is the percent of the mystery dust.
- `/glintwork dust <kind> [percent] [amount] [player]` gives dust. Its permission is `glintwork.admin.dust`,
  which `glintwork.admin.*` grants.
- CrazyEnchantments success, destroy and mystery dust work as Glintwork dust with the percent they hold.
  Glintwork dust cannot be placed, thrown or used up in any station, and no book is applied to a dust, a lost
  book or another CrazyEnchantments item.
- Scrolls: a player picks a scroll up and clicks it on a single item in their own inventory, and one scroll is
  used up. A white scroll protects an item that can hold enchantments: the next book that would destroy it or
  take an enchantment off it uses up the protection instead, and the chat line says which. The item shows one
  protection line until then, which replaces the line of
  CrazyEnchantments, also when the two read the same. A black scroll takes one random enchantment that is known
  and enabled off an item and gives it back as a book at its level, and needs one free slot for the book. A
  transmog scroll puts the enchantment lines of an item in order, leaves the lore of other plugins in its place,
  and shows the number of enchantments after the name. Every later change of the item keeps that number in step,
  and the last enchantment takes it away and gives the item its earlier name back. A name that ends with such a
  number already shows it once, also the own name a CrazyEnchantments transmog scroll wrote, and a transmog scroll
  on it makes Glintwork keep the number in step. A name renamed in the anvil without the number, or cleared, keeps
  no number until the next transmog scroll.
- A scroll that would change nothing uses up nothing and tells the player why: a white scroll on a protected
  item, a black scroll with no room for its book, a transmog scroll on an item that is in order already or whose
  lines another plugin changed, a scroll on a stack or in the creative inventory, and a click while another
  exchange of the player runs. A scroll on a book, a white scroll on an item that cannot hold enchantments, and a
  black or transmog scroll on an item without an enchantment tell the player and leave the click as an ordinary
  click. A scroll on an item in a container or the crafting grid is an ordinary click, and tells the player when
  the item has an enchantment or is protected.
- `scrolls.black.success` (30 to 70) and `scrolls.black.destroy` (5 to 20) in `config.yml` set the ranges the
  rates of the book of a black scroll are drawn from, and a single number sets a fixed rate. A section with
  neither `min` nor `max`, or a `scrolls.black` that is no section, is an error naming the key.
  `lore.white-scroll` and `lore.count` in `lang/en.yml` are the protection line and the count after the name.
- `/glintwork scroll <kind> [amount] [player]` gives white, black or transmog scrolls. Its permission is
  `glintwork.admin.scroll`, which `glintwork.admin.*` grants.
- CrazyEnchantments white, black and transmog scrolls work as Glintwork scrolls. A white scroll sets the
  CrazyEnchantments protection as well where Glintwork keeps the CrazyEnchantments form in step. Glintwork
  scrolls cannot be placed, thrown, handed to an allay or used up in any station, and no book or dust is
  applied to one.
- The scrambler: a player picks it up and clicks it on a single enchantment book in their own inventory. In that
  click one scrambler is used up and the book gets a new success and a new destroy percent, drawn from the ranges
  of the rarest category that offers its enchantment, and keeps its enchantment and level. A stack of books, a
  book whose enchantment is unknown, switched off or in no category, the creative inventory and a click while
  another exchange of the player runs use up nothing and tell the player why. A scrambler on a book, or on
  an item with a Glintwork enchantment or a protection, in a container, or on an item in the player's own
  inventory that is no book and no other Glintwork or CrazyEnchantments item, tells the player and leaves the
  click as an ordinary click.
- After a scrambler is used, a menu shows the book with a few drawn rates and lands on the new ones. The book has
  its new rates before the menu opens, and the menu shows copies only, so closing it, leaving the server or
  stopping the server changes nothing. `scrambler.animation` (on) and `scrambler.animation-ticks` (30, from 2 to
  200) in `config.yml` switch it and set its length. The menu opens only while no chest or other container is
  open, and puts any scramblers left on the cursor back in the inventory first.
- `/glintwork scrambler [amount] [player]` gives scramblers. Its permission is `glintwork.admin.scrambler`,
  which `glintwork.admin.*` grants.
- A CrazyEnchantments scrambler works as a Glintwork scrambler, also on a CrazyEnchantments book, whose
  CrazyEnchantments form follows the new rates where Glintwork keeps that form in step. Glintwork scramblers
  cannot be placed, thrown or used up in any station, and no book, dust or scroll is applied to one.
- Slot limits: the limit of an item is its base plus its item value, at most the maximum and never below 0.
  `enchanting.base-limit` (8) is the base, and `enchanting.limit` (10) is now the maximum. A `config.yml` without
  `enchanting.base-limit` takes `enchanting.limit` as the base, so every item keeps its places, and each load and
  reload warns that the key is missing, which number is used, and that slot crystals add no place until it is set
  below `enchanting.limit`. Places an imported item had above the maximum no longer count. A base above the
  maximum is a warning, and the maximum becomes the base. The permissions `glintwork.base-limit.<n>` and
  `glintwork.limit.<n>` only raise the two numbers for a player, a base above the maximum lifts the maximum to the
  base, the highest number wins, and only a number from 0 to 1000 in digits held with the value true is read.
  Books, commands and slot crystals ask the same rules. `/glintwork add` and `/glintwork give` use the numbers of
  the player whose item it is. The refusal of a full item, `policy.limit`, names the limit, the base, the item value
  and the maximum; a `lang/en.yml` already on the server keeps its old line until it is changed or removed.
- Slot crystals: a player picks one up and clicks it on a single item in their own inventory, and one crystal
  gives the item one more place, first giving back a place a failed book took, up to the maximum of the player.
  When the item still has no place afterwards, the player is told how many more crystals give it one.
  An item at the maximum, an item no item group holds, a book, a stack, the creative inventory and a click while
  another exchange of the player runs use up nothing and tell the player why. Two clicks in one tick use one
  crystal.
- `/glintwork slotcrystal [amount] [player]` gives slot crystals. Its permission is `glintwork.admin.slotcrystal`,
  which `glintwork.admin.*` grants.
- `/glintwork limit [player]` shows the base, the item value, the maximum, the limit and the places used and free
  of the held item, and the config key or permission behind each number, or that the base lifted the maximum.
  `glintwork.player.limit` (everyone) covers the own item and `glintwork.admin.limit` (op) another player's, and
  help shows `[player]` only with the latter. An item with data of a newer Glintwork is named as such.
- A CrazyEnchantments slot crystal works as a Glintwork one, and an item that an older CrazyEnchantments gave
  extra slots with a negative limit reducer keeps them. Glintwork slot crystals cannot be placed, thrown or used up
  in any station, and no book, dust or scroll is applied to one. A `crazyenchants` value Glintwork cannot read is
  kept as it is when Glintwork writes the item.
- Protection crystals (echo shards): a player picks one up and clicks it on a single item in their own
  inventory that an item group holds or that has a Glintwork enchantment. In that click one crystal is used up
  and the item is protected, and it shows the line `lore.protection-crystal` of `lang/en.yml`. A protected
  item, a stack, an item of a newer schema, the creative inventory and a click while another exchange of the
  player runs use up nothing and tell the player why.
- When a player dies, every protected item that would drop stays in the inventory and is there again on
  respawn, and so does a protected item on the cursor or in the crafting grid of the inventory or of an open
  crafting table while the main inventory has a free slot for it after the death. One that finds no free slot
  drops with its protection. The protection lives only on the item and the server saves the kept items with
  the player, so a restart between death and respawn loses nothing. With keepInventory in effect nothing is moved.
  Glintwork moves the items at the `HIGH` priority of the death event, so a graves plugin at `HIGHEST` does not
  take them. A protection is used up only at the `MONITOR` priority once the death stands, so a death another
  plugin cancels, or for which a plugin turns keepInventory on at any priority, uses up no protection. Items
  inside a shulker box or another container, and in the input slots of other menus such as an anvil, are not
  looked at.
- `protection-crystals.success` (100) in `config.yml` is the percent chance that a crystal protects the item:
  a crystal that fails is used up and leaves the item as it was. `protection-crystals.lose-protection-on-death`
  (true) takes the protection and its line off an item when a death that stands keeps it.
- `/glintwork protectioncrystal [amount] [player]` gives protection crystals. Its permission is
  `glintwork.admin.protectioncrystal`, which `glintwork.admin.*` grants.
- A CrazyEnchantments protection crystal works as a Glintwork one, and an item CrazyEnchantments protected is
  kept on death. The CrazyEnchantments protection follows where Glintwork keeps that form in step, and its
  protection line is replaced by Glintwork's. Glintwork crystals cannot be placed, thrown or used up in any
  station, and no book, dust or scroll is applied to one.
- The tinkerer buys enchantment books and enchanted items. `/glintwork tinkerer` and the tinkerer button of the
  shop open it. A click on a stack in the player's own inventory picks it or lets it go and never moves it; the
  menu shows a copy of each pick with its payout, the total in each reward, a sell button and a close button.
  Closing the menu, leaving the server or stopping the server before the sale changes nothing. After a sale, or
  one whose stacks stay taken, the picks leave the menu and a click picks again; after a refusal or a declined
  payout every pick stays picked. Permission:
  `glintwork.player.tinkerer`. The shop shows the tinkerer button only to a player with it.
- A white scroll or protection crystal protection does not stop a sale: the copy in the menu shows its line, and
  the protection goes with the item.
- `tinkerer.yml` sets the payout: for books and for items, the reward (`xp-bottle`, `mystery-dust` for books only,
  or `currency`), a `base`, a `per-level` amount and an amount per level for single enchantments by Glintwork id
  or vanilla key such as `minecraft:mending`. `currency` and `mystery-dust-percent` set what the currency and the
  dust are. `/glintwork reload` applies it, an open tinkerer shows the new payout, and `/glintwork validate`
  checks it. A key under `enchantments` that is neither a Glintwork enchantment nor an enchantment of the server
  is named in the console and by `/glintwork validate`, with the fix for a vanilla name without `minecraft:`.
- A sale is one exchange: every picked slot is checked against the stack it held when it was picked and the room
  for the bottle and the dust is checked, then the stacks are taken, the bottle and the dust are given and the
  currency is paid last. A payout the economy declines puts every stack back in its own slot, or in a free slot
  when that slot was filled in the meantime, and takes back exactly the bottle and the dust it gave; when they
  cannot all be taken back, nothing is, and the sale is listed in `/glintwork transactions`. A payout
  whose result is unknown keeps the stacks taken and is listed in `/glintwork transactions`, where each stack is
  named with its enchantments and levels, its book rates, its custom name and the points of a bottle.
- One sale pays at most one bottle of 1,000,000,000 points, 2,304 mystery dust, 2,147,483,647 levels in
  `xp_levels` and 2,147,604,551 points in `xp_points`. A pick past one of these is refused and the player is told.
- Lost books, dust, scrolls, scramblers, slot crystals, protection crystals, bottles of experience and other
  CrazyEnchantments items cannot be sold, nor can an item without an enchantment or one that pays nothing. The
  player is told which.
- A bottle of experience holds a number of experience points. A right click with it in a hand drinks one bottle
  of the stack and gives its points. Bottles of the same amount stack. A CrazyEnchantments tinkerer bottle is
  read and drunk the same way.
- `/glintwork xpbottle <amount> [count] [player]` gives bottles of experience. Its permission is
  `glintwork.admin.xpbottle`, which `glintwork.admin.*` grants. `glintwork.player.tinkerer` opens the tinkerer;
  every player has it and `glintwork.player.*` grants it.
- While Glintwork stands by, books, lost books, dust, scrolls, scramblers, slot crystals, protection crystals and
  bottles in Glintwork's own format still cannot be placed, thrown, used or fired by a dispenser, so the game does
  not use them up. Items in the CrazyEnchantments format are left to CrazyEnchantments.
- `/glintwork info` opens the enchantment info: the item groups, then the enabled enchantments of a group in
  pages, each with its description, levels, item groups, categories, conflicts and chance at each level from
  the files in effect. An enchantment is listed under the groups its file names and under every group those
  include in `groups.yml`. Its Search button finds enchantments by a part of their name in the player's language or
  of their id, in an anvil, or in chat for Bedrock players. The shop's info button opens the same menu.
- `/glintwork info <enchantment>` prints the details in chat, with Tab completion of the id.
- `/glintwork list [page]` prints every enabled enchantment, ten to a page. A name shows its details when hovered
  and, for a player with `glintwork.player.info`, runs `/glintwork info` when clicked.
- A right click with a Glintwork or CrazyEnchantments book in the hand shows its description in chat and uses
  nothing, or says that its enchantment is unknown or switched off. `info.book-right-click` in `config.yml` (on)
  switches it.
- `menus/info.yml` places the info menu, and `lang/en.yml` holds its texts under `gui.info`, `info` and `group`.
- The permissions `glintwork.player.info` and `glintwork.player.list` default to everyone, and
  `glintwork.player.*` grants them.
- The blacksmith: `/glintwork blacksmith` and the blacksmith button of the shop open a menu in which a player
  clicks two items in their own inventory. A click selects or unselects an item and never moves it. The menu
  shows copies of both, the result, each change with its price, each enchantment left out with the reason, and
  the total. Two equal books (one enchantment, one level) make one book of the next level with the lower success
  of the two and the higher destroy percent of those that can fail (a book of 100 success never fails, so its
  destroy percent is left out). Two items of one kind give the first item each enchantment of the
  second at the higher of the two levels, or at the next level when both hold the same level, as far as the
  enchanting rules allow, and with `books.upgrade: false` without raising an enchantment the first item holds. The
  limit of the first item is that of the player who combines: the base, the item value of the first item and the
  maximum, with the `glintwork.base-limit.<n>` and `glintwork.limit.<n>` permissions, as for books. A level on
  the second item above the highest level of its enchantment counts as the highest level. The second item is used
  up, and the first keeps everything else: its durability, its item value and its protections. One line of the
  menu names what the second item takes with it besides the enchantments that move: its vanilla enchantments,
  white scroll, protection crystal, item value and name. Lost books, dust, scrolls, scramblers, slot crystals,
  protection crystals, bottles of experience and other CrazyEnchantments items are refused.
- A click on a stack of two or more equal books while nothing is selected selects it as a pair, two books of
  the stack. The confirm takes two books of it in one exchange: a stack of two becomes the new book in its slot,
  and from a larger stack the new book goes to a free slot, refused before anything is taken when there is no
  room. Any other stack is refused, and the message says to split it.
- The confirm checks that both slots still hold the selected items and that the result is the one shown, then
  charges the price, puts the result in the slot of the first item and takes the second in one exchange. A
  moved item, two items that do not combine, a price the player cannot pay and a click while another exchange
  runs take nothing and tell the player why. A result that cannot be put in place is undone and the price
  refunded. Closing the menu or leaving the server before the confirm changes nothing. The end of an exchange
  clears the selection of the menu only while it is still the one that was confirmed.
- `blacksmith.currency` (`xp_levels`), `blacksmith.cost.level` (2, the price of each level raised) and
  `blacksmith.cost.enchantment` (5, the price of each enchantment gained, plus `cost.level` for each of its levels
  above I) in `config.yml` set the price. A combination that costs 0 is free. `/glintwork reload` applies them.
  The permission is `glintwork.player.blacksmith`, which every player has and `glintwork.player.*` grants. The
  shop shows the blacksmith button only to a player with it, and a confirm without it says so.
- `economy.provider` in `config.yml` picks the economy behind `money`: `vault` (Vault or VaultUnlocked, also
  when the economy registers late), `playerpoints`, `coinsengine` (ExcellentEconomy, with the currency id in
  `economy.currency`) or `none`. Both keys are read when the server starts. Glintwork stores no balances.
- A payment and what it buys change hands together. When the goods cannot be given after the payment, for
  example because another plugin filled the inventory, the payment is refunded. A server without an economy
  refuses a `money` price and touches nothing.
- A payment whose result is unknown because the economy plugin threw an error, and a refund that failed, are
  written to `transactions.log` with the player, time, currency, amount, items and error. Each warns in the
  console and gives the player a reference.
- `/glintwork transactions` lists those transactions until `/glintwork transactions resolve <reference>` marks
  one resolved. The permission is `glintwork.admin.transactions`.
- `/glintwork diagnostics` shows the state of the economy and how many transactions wait for an admin.
- Not covered: a server crash in the middle of an exchange is not recovered, and an economy that reports
  success without charging is not detected.
- Items from CrazyEnchantments are read where they are: enchantments, white scroll and crystal protection, the
  slot count and the rates of a book, where a rate above 100 or below 0 counts as 100 or 0. No item is scanned or
  converted, and an item Glintwork only reads is not changed. An enchantment Glintwork does not have stays on the
  item and `/glintwork inspect` names it.
- From the first start that finds a `plugins/CrazyEnchantments` folder, every change Glintwork makes to an item
  is also written in the CrazyEnchantments form, so putting CrazyEnchantments back shows the current state.
  `/glintwork diagnostics` says whether this is on. An item CrazyEnchantments changed in between is read from
  the CrazyEnchantments values.
- The lore lines CrazyEnchantments wrote are replaced when Glintwork first changes an item. Their names come
  from `Enchantments.yml` and `config.yml` in the CrazyEnchantments folder.
- CrazyEnchantments dust, scrolls, lost books, scramblers, crystals and tinkerer bottles cannot be used up in
  any of those places either. They also cannot be placed as a block, thrown, fed to an animal, handed to an
  allay, used on a sign or fired by a dispenser, so a scrambler is not lost by a right click, and a tinkerer
  bottle is drunk instead of thrown.
- The shop sells more than books. Its lost books, dust, scrolls and crystals buttons each open a page that lists
  a lost book of each category, success, destroy and mystery dust, the white, black and transmog scrolls, or the
  slot and protection crystals, each with its price. A click buys one. The scrambler button buys one scrambler at
  once. A button that buys ends its lore with a green "Click to buy" line, and a button that opens a page or a
  menu with a yellow "Click to open." line. A purchase is refused, refunded or kept for an admin exactly as a book
  is, and an item switched off or repriced by a reload after the page drew it charges nothing.
- `shop.items` in `config.yml` sets `enabled`, `cost` and `currency` for each item, and the `percent` of each
  dust. An item that is switched off is left out of its page. An unknown item is left out with a warning that
  names the closest one when there is one, a `lost-book` entry gets a warning that its price is in
  `categories.yml`, and an item priced in `money` while `economy.provider` is `none` gets a warning.
- `categories.yml` gives each category an optional `lost-book` key with `enabled`, `cost` and `currency`. A key
  left out takes the value of the book of the category, and the shipped categories leave it out, so a lost book
  costs what its book costs.
- A shop purchase listed in `/glintwork transactions` names the book or item it gives with its enchantments and
  levels, its book rates and its custom name, as a sale of the tinkerer does.
- The permissions `glintwork.player.shop.lost-books`, `glintwork.player.shop.dust`,
  `glintwork.player.shop.scrolls`, `glintwork.player.shop.crystals` and `glintwork.player.shop.scrambler` show
  each button of the shop and let a player buy from it. Every player has them by default, and
  `glintwork.player.*` grants them.
- Effects that reach an entity other than the one an enchantment hit ask first. Damage, lightning included, spares
  a friend and is otherwise real damage from the player that protection plugins can cancel, and fire goes through
  the server's fire event. A harmful potion effect given, a helpful one removed, a push, a pull or a launch on
  another entity stops when the target is invulnerable or a player in creative or spectator mode, or, between two
  players, when PvP is off in the world or both share a team with friendly fire off, or when the target is a
  friend; the same rules stop fire before its event. When none applies,
  `protection.unhooked-pvp-check` in `config.yml` decides: `probe` (default) fires one damage event of 0 for the
  pair at most once a second and follows what protection plugins do with it, `deny` stops the effect and `allow`
  lets it happen. This covers the shipped reflect enchantments Cactus, Insomnia, Fortify, Freeze, Paingiver,
  Smokebomb, Voodoo, Molten and Shockwave.
- The lightning effect leaves out friends of the player, players in spectator mode, players hidden from the player,
  players who cannot see the player when a vanish plugin marks the player as vanished, and the entities near its
  target that another region thread runs. A player in spectator mode strikes no entity nearby.
- `/glintwork explain` names why protection stopped an effect or why a damage effect dealt nothing.
- On the `melee_hit`, `damage_taken`, `block_break` and `block_drop` triggers and `projectile_hit` on an entity, the
  effects that act on the world (potion effects, cleansing, healing, feeding, damage, setting on fire, putting fire
  out, pushes, pulls, launches, lightning, marks, messages, sounds and particles) run after every plugin that may
  cancel the hit, the break or the drop, at any priority up to HIGHEST, and not at all when it ends cancelled. An
  enchantment on a cancelled hit, break or drop uses no cooldown, unless its own `damage_cancel` cancelled the hit.
  The effects that change the event itself (`damage_multiply`, `damage_add`, `damage_reduce` and `damage_cancel` on
  a hit, `block_xp` on a break, `smelt_drops` on a drop) still apply when the trigger fires, and a later cancel
  undoes them with the event. `pickup_drops` marks the drops when the trigger fires and moves them into the
  inventory only once the drop stands. The conditions of every enchantment on one hit, break or drop are tested
  before any of these effects act.
- Haste and Oxygenate give their potion effect only for a break that stands. Experience adds its XP to the break
  when `block_break` fires, and a break another plugin cancels drops none.
- `block_break` and `block_mined` answer no break event of a plugin's own class (a subclass of the server's break
  event), which some plugins fire to test whether a player may break a block, so Experience adds no XP to it, the
  Drops section of `/glintwork diagnostics` counts none, and Haste and Oxygenate give nothing. A plugin that tests
  with the server's own break event cannot be told apart from a real break, so it fires `block_break`, and
  `block_mined` too when it is for the block the player is digging.
- A hit Maneuver dodges runs no other effect of that hit, the attacker's included. SystemReboot still heals the
  wearer whose hit it cancels. An enchantment that cancels a hit with `damage_cancel` asks protection for its other
  effects on the entity it struck.
- `hit-percent` reads the damage a hit lands with after every plugin and enchantment changed it, before shields
  and armor, so Vampire heals half of it and Insomnia deals it back. A hit an enchantment cancelled carries the
  damage the enchantments gave it, so a plugin that lets it through again deals that damage.
- `/glintwork explain` shows an attempt whose hit, break or drop was cancelled after it fired as `cancelled`, names
  the enchantment that cancelled the hit when one did, and says when the cooldown was given back. The Engine section
  of `/glintwork diagnostics` counts the cancelled attempts of each trigger, the held events open and the held
  activations whose hit, break or drop never reported an outcome.
- `/glintwork diagnostics` shows whether WorldGuard is hooked, the unhooked PvP check, the probe answers held, the
  order of the damage handlers of WorldGuard and Glintwork, and how often each kind of action was allowed or
  stopped. A warning is logged at startup, and after a reload that sets it, when WorldGuard is hooked and
  `protection.unhooked-pvp-check` is `allow`.
- Players on one scoreboard team with friendly fire off count as friends, read from the scoreboard each player has.
  `relations.scoreboard-teams` in `config.yml` chooses the teams: `friendly-fire-off` (default), `all` or `off`.
  An entity that is not a player is a friend when a team holds it with the player.
- The `friendly` condition holds when its target is a friend of the player with the enchantment.
- `/glintwork diagnostics` has a Relations section: whether scoreboard teams are read, failed reads, and how often
  each relation was answered.
- Blast, VeinMiner and TreeFeller break more blocks when a player digs a block: Blast a 3 by 3 area one layer
  deeper with each level, VeinMiner the connected ores, TreeFeller the logs of the tree above, up to 5 a level with
  the chopped one. Each block is broken as the player breaks it, so protection plugins decide on each block, and
  Fortune, Silk Touch, XP and tool wear apply to each block once. Blocks that hold or hold up a block entity, such
  as chests and the wall behind a sign, blocks an item frame or a painting hangs on, and blocks in chunks that are
  not loaded are left in place, and an unbreakable tool takes no damage. A block is refused before the break event
  in or next to a chunk that is not loaded, when it is air or cannot be broken, when it holds a block entity, in
  adventure and spectator mode, and where WorldGuard denies building.
- TreeFeller fells logs only under the crown of a tree: natural leaves in one of the nine places right above a log
  higher than the chopped one, no log among them, and those leaves or nothing solid right on top of that log; for
  crimson and warped stems the crown is wart blocks. Leaves a player placed, leaves or wart blocks beside a log, and
  shroomlight never count. At the level of the chopped log only logs with a log on top fall, and only logs of the
  chopped kind fall. So a wall with hidden shroomlight, a roofed cabin or a glazed window beside a tree, a fence
  under the lowest leaves, the edging of a tree farm and a platform of another kind of log lose at most the chopped
  log. Chopping a log of a tree's kind that touches its trunk, such as a fence or edging log beside it, fells the
  tree from that level up. Stripped logs, wood and hyphae are never felled.
- VeinMiner and TreeFeller break a block only next to the mined block or a block they broke, so a vein or a tree
  stops where protection refuses a block. A block that Blast, VeinMiner or TreeFeller does not break costs nothing
  from the budget of the run or the player's limit.
- A Blast, VeinMiner or TreeFeller run stops when the enchanted tool leaves the main hand, the player picks another
  hotbar slot, or the tool changes in anything but its damage.
- `groups.yml` has `block-groups`: block ids and vanilla block tags for the mining and farming enchantments, with
  `include` and `exclude`. The shipped block groups are `ores`, `tree_logs`, `fungus_stems`, `tree_leaves`,
  `fungus_caps`, `blast_blocks`, `farm_crops`, `tillable` and `soil`. A shipped block group the file leaves out
  keeps its default, so an existing `groups.yml` needs no edit.
- The `block_mined` trigger answers a block the player dug once no plugin cancelled the break; a dig the player
  stopped, a cancelled left click and a cancelled break leave nothing a later break could answer. The `block_group`
  condition tests the block of the trigger, and the `area_break`, `vein_break` and `tree_break` effects break blocks
  from a block group with a cap per level and a durability rule; with `match: type`, `vein_break` and `tree_break`
  take only blocks of the mined block's type.
- `/glintwork explain` says how many extra blocks broke and why the others did not, blocks beyond one that did not
  break included; `/glintwork diagnostics` has a Mining section.
- The Engine section of `/glintwork diagnostics` counts the events an enchantment caused that were passed over
  because no trigger answers them with `on-generated`.
- AutoSmelt, Furnace, Experience and Telepathy. AutoSmelt and Furnace smelt ore drops with the server's furnace
  recipes, AutoSmelt with bonus items; Telepathy puts drops into the inventory and leaves what does not fit at the
  block; Experience may add XP to a mined ore, also ores that drop none of their own. They work on every block
  Blast, VeinMiner and TreeFeller break.
- Items made by smelting carry no plugin data and stack with items from a furnace. A block that held items, such
  as a filled chest, drops as usual; a shulker box goes into the inventory whole. Silk Touch keeps the ore block and
  adds no XP.
- The `smelt_drops`, `pickup_drops` and `block_xp` effects. The drops change in the order smelt, bonus, inventory,
  whatever the order of the enchantments on the item.
- The `block_drop` trigger runs after other plugins have handled the drop at the normal priorities, and the
  `block_group` condition under it tests the block as it was before it broke. `/glintwork info` names it "breaking a
  block"; a `lang/en.yml` already on the server keeps its old line until it is changed or removed.
- Telepathy moves drops into the inventory only after every plugin that may cancel the drop has run, so a plugin
  that cancels the drop after Glintwork keeps them out of the inventory; it takes only the items that were in the
  drop when `block_drop` fired and are still in it. Smelting and bonus items still apply when `block_drop` fires.
  The Drops section of `/glintwork diagnostics` counts a drop only when it stands.
- `/glintwork explain` lists the answers of one enchantment to the events of one run, such as each block of a
  Blast, once for each outcome. `/glintwork diagnostics` has a Drops section.
- Four farming enchantments for hoes. Tiller tills the grass and dirt around a block the hoe tills, 3 by 3.
  Planter plants the farmland or soul sand the hoe is used on and the soil around it, 3 by 3, with seeds, carrots,
  potatoes or nether wart from the off hand, then the hotbar, and takes exactly one for each planted block once the
  server's place event for it stands. Harvester breaks the grown crops around a grown crop the player breaks; young
  crops stay. GreenThumb may grow a crop 3 stages on a use of the hoe, for 1 durability. Each block goes through the
  server's own place, break, grow or fertilize event, so protection plugins decide on every block.
- The crops, the blocks Tiller tills and the soil Planter plants on are the block groups `farm_crops`, `tillable`
  and `soil` in `groups.yml`. `farm_crops` holds wheat, carrots, potatoes, beetroots and nether wart; melon and
  pumpkin stems, cocoa, sweet berry bushes, torchflower crops and pitcher crops can be added.
- The `block_use` trigger answers the holder using the item on a block. Its effects run only when no plugin denied
  the use, and a use that a plugin denies gives back the cooldown.
- `engine.budget.blocks` also limits the blocks the farming enchantments change in one use and in each 50
  millisecond window.
- `/glintwork diagnostics` has a Farming section: crops harvested, blocks tilled and planted, seeds taken, stages
  grown, refused blocks and why runs stopped.
