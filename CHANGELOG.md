# Changelog

All notable changes to Glintwork are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project follows
[Semantic Versioning](https://semver.org).

## [Unreleased]

### Changed
- A player with a Glintwork menu open, such as the shop, the info menu, the tinkerer or the
  blacksmith, does not pick up items from the ground until the menu closes.

### Fixed
- In an enchantment file, a key that ends with a dot, such as `chance.: 20`, or that is written
  `""`, in an entry of `triggers` or `passive` or in one of its `conditions` or `effects`, is
  an error that names the key. Before, a key that ends with a dot made the file fail to load
  with an `IllegalArgumentException`, and a key written `""` was left out without a word.
- In a line of `acquisition.loot.tables` of `config.yml`, a key that ends with a dot or is
  written `""` is left out with a warning that names it. Before, a key that ends with a dot
  stopped Glintwork from starting and made `/glintwork reload` fail, and a key written `""` was
  left out without a word.
- When a backups folder fails while it is listed, a save in the in-game editor that wrote the
  file says it is saved, a save that could not write it says the save failed, and a
  CrazyEnchantments import reports each file it could not write and carries on. Before, the
  editor showed its general error even when the file was written, and the import stopped with
  `The import could not run`.

## [0.7.0] - 2026-12-30

### Added
- Glintwork supports Paper 26.4.1, and its releases list Minecraft 26.4.1 on Modrinth. On
  26.4.1 the effect `aura_potion` also skips the mobs the server lists as never taking weakness
  or freezing, as it does on every version for poison, infested and oozing.
- `/glintwork definitions` opens a browser of the enchantment files for admins. It lists every
  file of `enchantments/` with what the last start or reload made of it: in effect, switched
  off, broken with its last working version still in effect, broken and not loaded, or removed.
  A count of each sits on top, and a button shows only the files with problems or the switched
  off ones. A click on a file opens its page with its enchantment as the info menu shows it and
  each error and warning as `/glintwork validate` words it. The browser works while Glintwork
  stands by. It needs the new permission `glintwork.admin.definitions` (operators, part of
  `glintwork.admin.*`). New texts in `lang/en.yml` are added to an existing file.
- The page of a file in `/glintwork definitions` has an Edit button that sets the file's
  `max-level`, `groups` and `categories` in game. The editor offers the item groups and
  categories in effect; an id the file names that is not in effect is listed on its tab, and a
  save of that key takes it out of the file. A save changes only the lines of the keys it sets,
  keeps comments and line endings, turns a block list of plain ids into one line, and first
  keeps a copy of the file in `backups/definitions`, the newest 20 of each file. It refuses a
  save that gives an error at a key it sets, a file that changed since it was read, and a save
  that would take out an item group or category that `groups.yml` or `categories.yml` defines
  but no reload has put in effect yet. A key written in a form the editor does not change, such
  as over several lines or with a quoted key, is shown with a note to edit it in the file. The
  editor does not open a file that is not UTF-8 text or valid YAML, or that has the
  `config-version` of a newer Glintwork, and says so in chat. The console logs each save with
  the admin's name. A save runs `/glintwork reload` for an admin with `glintwork.admin.reload`
  and tells any other admin to run it. Editing needs the new permission
  `glintwork.admin.definitions.edit` (operators, part of `glintwork.admin.*`).
- The editor of a file also sets the `chance` of each entry of `triggers`: its chance at level
  1 and what each level adds or takes, with the percent at each level up to the max level, or
  at the first 10 levels and the max level when it is above 11. A save writes the chance on one
  line: a block of `base`, `per-level` and `max` lines becomes one line such as `chance: {base:
  10, per-level: 5}`, a chance written as a number stays a number while it adds nothing per
  level, an entry without one gets a `chance` line, and a `max` the file sets stays. A chance
  in a form a load does not read, or in a layout the editor does not follow such as
  `chance.base: 5`, is shown and left as it is, and so is an entry whose effect runs at each
  activation, as the flight of `wings.yml` does. Comments in the file and the descriptions in
  the language files keep their wording.

### Fixed
- When two files of `enchantments/` give the same id, as `viper.yml` and `viper.YML` can on
  Linux, and both load, the one read first (`viper.YML`) is an error that names the file in
  effect. The error shows in the log and in `/glintwork validate`, and `/glintwork reload`
  answers that a file has errors, where before nothing mentioned it.
- A warning about the `conflicts` of a file whose name ends in another letter case of `.yml`,
  such as `viper.YML`, names that file instead of `viper.yml`.

## [0.6.0] - 2026-12-28

### Added
- Glass Breaker, an enchantment of the category `glintwork` for pickaxes and axes, with one
  level. A hit on glass, stained glass, a pane of them or tinted glass breaks it at once. The
  break goes through the server's own break event, so protection plugins decide as for any
  break, and a refused break leaves the glass in place, drops nothing and costs no durability.
  The glass drops as without the enchantment: with Silk Touch it drops, without it only tinted
  glass drops, and the tool wears as for any break. Creative mode is left as it is, and in
  adventure mode a hit breaks only what the tool may break there. The blocks are the new block
  group `glass` of `groups.yml`, which can take more blocks; a block that cannot be broken,
  such as bedrock, or that needs another tool for its drops, such as obsidian hit with a stone
  pickaxe, never breaks at once. A server that updates receives
  `enchantments/glass_breaker.yml` once, so a deleted file stays deleted, and the plugin's
  `glass` group while its `groups.yml` does not define one. The shop sells it where
  `menus/shop.yml` sells `glintwork`. Definition files gain the trigger `block_damage`, the
  first hit of a player on a block with the item in the main hand that no plugin cancelled,
  and the effect `insta_break`, which makes that hit break a block of a block group at once.
  New texts in `lang/en.yml` are added to an existing file.
- Double Catch, an enchantment of the category `glintwork` for fishing rods, with three
  levels. A caught cod, salmon, pufferfish or tropical fish may come up as two: a chance of
  10%, and 10% more with each level. Treasure and junk never come up twice, and neither does a
  fish with a name, enchantments or another plugin's data, nor an item on the ground that the
  hook pulls in. The second fish is part of the caught item, so the experience of the catch
  and the wear of the rod stay as they are, and a reel that a plugin cancels brings up
  neither. A rod in either hand counts, whichever of the two is cast.
- Ender Bane and Nether Bane, enchantments of the category `glintwork` for swords and axes,
  with three levels each. A hit deals 20% more damage, and 20% more with each level: with
  Ender Bane on an enderman, endermite, shulker or the Ender Dragon, and with Nether Bane on a
  blaze, ghast, magma cube, piglin, piglin brute, zombified piglin, hoglin, zoglin or wither
  skeleton. The share is of the whole hit, so it grows with Sharpness, a critical hit and a
  charged swing. Only the mob a swing hits counts, not those its sweep reaches, and a mob
  counts by its type wherever it is. The mobs are the new entity groups `end_mobs` and
  `nether_mobs` of `groups.yml`, which can take more entity types, such as the Wither.
- Allure, an enchantment of the category `glintwork` for swords and axes, with three levels.
  A hit on a mob may pull it toward the attacker instead of pushing it away: a chance of 25%,
  and 10% more with each level. The pull comes once the hit stands, so a hit that a plugin
  cancels pulls nothing. Players, armor stands, mannequins, villagers, the Ender Dragon, the
  Wither, wardens, iron golems and shulkers are never pulled: they are the new entity group
  `allure_spared` of `groups.yml`. Nor is a mount that one of them rides, such as a horse,
  camel or happy ghast with a player on it. A pulled mob passes a gap it fits through, so a
  baby zombie can be pulled out through the slot of a kill chamber.
- Iron Stance, an enchantment of the category `glintwork` for leggings, with two levels.
  While the wearer crouches and is hurt, it heals each second as fast as Regeneration I does,
  as fast as Regeneration II at level II, and gives Slowness II for a second and a half. It
  adds to any Regeneration the wearer has, such as from a beacon. Only a crouch on the
  wearer's own feet counts: holding the sneak key in water counts, while holding it gliding,
  sprint-swimming, riding or in creative flight does not, and neither does a crouch that a
  low ceiling forces. A wearer who has not turned the view for a minute, as at an AFK farm,
  is not healed, and at full health it does nothing. Its line above the hotbar shows when it
  starts to heal and at most every 10 seconds after.
- Cure, an enchantment of the category `glintwork` for armor, with three levels. While the
  wearer has Poison or Blindness, each second a chance of 20%, and 10% more with each level,
  clears them, at most every 10 seconds. The 10 seconds start only when it clears them and
  end when the wearer leaves the server. Darkness, Wither, Mining Fatigue and every other
  effect stay. Worn on several pieces, it tries once, at its highest level.
- Extinguish, an enchantment of the category `glintwork` for armor, with three levels. Each
  time fire burns a player who wears it, a chance of 20%, and 15% more with each level, puts
  the fire out. The burn that starts it still hurts, and a burn that a plugin cancels puts
  out nothing. While the wearer stands in lava, fire, soul fire or a lava cauldron, which
  light them again at once, it waits, so it helps once the wearer is out of them. With Fire
  Resistance fire does not burn, so it never starts. Mobs do not use it, since the sun lights
  an undead mob again at once. Worn on several pieces, it tries once, at its highest level.
- Nightfall, an enchantment of the category `glintwork` for bows, crossbows and tridents,
  with three levels. An arrow or trident that hits a player may give them Darkness for 3
  seconds, and a second longer with each level: a chance of 10%, and 5% more with each level.
  Darkness changes nothing for a mob, so a hit on a mob does nothing, and a hit that a plugin
  cancels, such as in a region without PvP, gives nothing.
- A server that updates receives `enchantments/allure.yml`, `enchantments/cure.yml`,
  `enchantments/double_catch.yml`, `enchantments/ender_bane.yml`,
  `enchantments/extinguish.yml`, `enchantments/iron_stance.yml`,
  `enchantments/nether_bane.yml` and `enchantments/nightfall.yml` once, so a deleted file
  stays deleted, and the plugin's entity groups while its `groups.yml` does not define them,
  which the server log names at each start. The shop sells the eight where `menus/shop.yml`
  sells `glintwork`. Cure, Extinguish, Iron Stance and Nightfall each show a line above the
  hotbar when they act, such as `Cure cleanses you`; the text is in the file, and deleting
  its `message` line, for Iron Stance its second trigger, shows none. New texts in
  `lang/en.yml` are added to an existing file.
- For definition files: the section `entity-groups` of `groups.yml`, whose groups hold entity
  types under `types`, entity type tags under `tags`, other entity groups under `include` and
  types taken out under `exclude`; the condition `entity_group`, which holds when the target
  is of a type in one of the listed entity groups, or in none of them with `outside: true`,
  and with `riders: true` also counts a target that an entity of the groups rides; the effect
  `double_catch`, which makes a caught item of the listed types come up as two; the condition
  `crouching`, which holds under the trigger `interval` while the wearer crouches on their
  own feet and has turned the view within `turned-within`, a minute unless set; the
  condition `has_potion`, which holds when the target, the wearer unless set, has one of the
  listed potion effects; and the condition `out_of_fire`, which holds when no fire, soul
  fire, lava or lava cauldron touches the target, the wearer unless set.
- The CrazyEnchantments import carries the edited options of Wings, Rage, Blast, VeinMiner and
  TreeFeller in its `config.yml` over to their definition files. `Wings.Worlds.Whitelisted`
  and `Wings.Worlds.Limitless-Flight-Worlds` become `worlds` of `enchantments/wings.yml`, where
  a list left blank means no world, `Wings.Regions` its `regions`, and `Wings.Enemy-Toggle` and
  `Wings.Distance` its `enemy-radius`. `Rage-Increase` becomes `step` of
  `enchantments/rage.yml`, `MaxRageLevel` its `hits`, counted for each level up to the
  `max-level` the file has once the import is done, and `Rage-Boss-Bar` its `display`. A
  `Blast-Full-Durability`, `VeinMiner-Full-Durability` or `TreeFeller-Full-Durability` of
  `false` becomes `durability: once` in `enchantments/blast.yml`, `enchantments/veinminer.yml`
  or `enchantments/treefeller.yml`. A value goes to every effect of its kind in the file, over
  what the file holds, and every other key and comment stays; a missing file is not created. A
  value Glintwork cannot express, such as a `Break-Rage-On-Damage` of `false` or a world name
  with `*`, is not imported, and the report says why. When `worlds` is imported while the
  `enemy-radius` of the file is above 0, the report warns that an enemy within that radius
  ends the flight in those worlds too, where in CrazyEnchantments none did. When regions are
  imported and both world lists are left as CrazyEnchantments ships them, the report warns
  that `worlds` still lets the wearer fly anywhere in the worlds it names. As for every key,
  a value equal to the CrazyEnchantments default is left alone, and each file an apply
  changes is first copied to `backups/import`. `Wings.Worlds.Blacklisted` is still not
  imported.
- Glintwork enchantments and books can come from the enchanting table, off by default. With
  `acquisition.enchanting-table.enabled: true` in `config.yml`, an enchant with the third
  button of the table, at a cost of 30 levels or more, has a 5% chance to also put one
  Glintwork enchantment on the item, chosen among those that fit it under the limit,
  conflicts and permissions and that it does not hold yet, so the levels it holds never
  change. When none of the drawn category fits, and when the item is a book, the player
  gets an enchantment book of that category instead. `gives: book` or `gives: lost-book`
  always gives a book or a lost book. A book goes in the inventory, or at the player's feet
  when the inventory is full. `chance` and `min-cost` set the chance and the lowest cost,
  `weights` how often each category comes, from common 60 to mythical 1 in 100, and
  `worlds` where the source works. Only survival and adventure players roll, once for each
  enchant with that button, which costs nothing more than its three levels and three lapis,
  and the player needs `glintwork.player.acquisition.enchanting-table`, which every player
  has. Nothing is given while CrazyEnchantments is on the server. A `config.yml` without
  the `acquisition` section keeps every source off: copy the section from the shipped file
  to turn one on. The server log and `/glintwork validate` warn about weights for a
  category that does not exist or has no enabled enchantment, and about weights that leave
  no category, and `/glintwork diagnostics` counts the rolls and what they gave. The
  section is read again at `/glintwork reload`. New texts in `lang/en.yml` are added to an
  existing file.
- Glintwork books can come from loot chests and fishing, off by default. With
  `acquisition.loot.enabled: true`, a chest, barrel or chest minecart that fills from a loot
  table when a player opens it, and a trial chamber vault that rewards a player, may hold one
  book more: 5% for the tables under `minecraft:chests/`, 0% for village chests and the
  jungle temple dispenser, and each line of `tables` can set its own chance. A fill without a
  player, such as by a hopper or by breaking the chest, and a container without a free slot
  give nothing, and a fill a plugin runs itself through the loot table API rolls only with
  `plugin-fills: true`. Each container rolls once: with `refills: true` it rolls again when
  it fills anew, by Paper's auto-replenish or after a plugin puts its loot table back. With
  `acquisition.fishing.enabled: true`, a cod, salmon, pufferfish or tropical fish reeled in
  from open water, or from any water with `open-water-only: false`, has a 0.5% chance to come
  up as a book. A player who has not turned the view for 5 minutes, as at an AFK fish farm,
  does not roll, `turned-within: 0s` turns that check off, and Double Catch never doubles
  the book. The permissions are `glintwork.player.acquisition.loot` and
  `glintwork.player.acquisition.fishing`, which every player has, and `/glintwork validate`
  warns about an item of `replaces` the server does not know.
- Librarians can sell Glintwork lost books, off by default. With
  `acquisition.trades.enabled: true`, a librarian of level 2 or more that gets a new
  enchanted book trade has a 10% chance to sell a lost book in its place, for the price of
  the vanilla trade and 4 times before it restocks. `gives: book` sells an enchantment book
  instead, and `min-level` and `max-uses` set the lowest level and the uses. At the default
  `min-level: 2`, novice trades never change, so a lectern reroll gives nothing, and curing
  or Hero of the Village does not lower the price while `discounts` is false. Trades from
  before stay as they are. A player without `glintwork.player.acquisition.trades`, which
  every player has, cannot take a Glintwork book from a villager trade. New texts in
  `lang/en.yml` are added to an existing file.
- Other plugins can read Glintwork enchantments through the Glintwork API: each enchantment
  the files in effect define, with its id, whether it is enabled, its highest level, name,
  description, item groups, slots, categories and conflicts; those an item stores; and those
  a player or mob wears and holds, each with whether it is active and, when it is not, why,
  such as a wrong slot, a switched off enchantment or the deny permission. It also tells
  whether Glintwork stands by because CrazyEnchantments is enabled on the server. The API is
  published on https://repo.alaz.so/releases as `so.alaz.glintwork:glintwork-api` in the
  version of the plugin, with its sources and Javadoc. The plugin jar holds it, so a plugin
  built on it needs only Glintwork on the server. An example plugin is in the source
  repository under `glintwork-example`.
- Other plugins can ask whether an enchantment may go on an item, put one on or set its level
  under the rules books and `/glintwork add` follow, and take one off, through the Glintwork
  API. A plugin can set the rules aside only for an applicant with `glintwork.bypass.policy`,
  which the console always holds, and each item changed that way is logged with the names of
  the plugin and the applicant. The description of that permission now says so. Taking an
  enchantment off asks no rule, as `/glintwork remove` does.
- Other plugins can stop an enchantment from going on an item or rising, and a failed book
  from destroying an item, taking an enchantment or a place of its limit off it or using up
  its white scroll, through cancellable events of the Glintwork API. Books, the blacksmith,
  the enchanting table, `/glintwork add` and other plugins fire them; kits and
  `/glintwork give` fire none. A stopped book is not used up and the item does not change.
  A stopped destroy uses up the book as a failure and the item keeps everything, its places
  included. A stopped blacksmith combination takes nothing and a stopped `/glintwork add`
  changes nothing, and both say so. A stopped enchantment from the enchanting table gives no
  book in its place, and `/glintwork diagnostics` counts it in the Acquisition section. New
  texts in `lang/en.yml` are added to an existing file.
- Other plugins can stop an enchantment from acting, and Blast, VeinMiner, TreeFeller and
  Harvester from breaking more blocks, through cancellable events of the Glintwork API. A
  stopped enchantment starts no cooldown, and `/glintwork explain` shows the attempt as
  cancelled by a plugin. A stopped break leaves the mined block broken, breaks nothing more
  and gives the cooldown back when no other effect of the enchantment changed anything. What
  a `passive` entry gives while an item is worn, such as the Jump Boost of AntiGravity, fires
  no event. An enchantment under the trigger `interval`, such as Cure or Wings, fires one at
  each check that passes its conditions, cooldown and chance, which for Wings is every check,
  and a stopped check of Wings neither gives flight nor ends it.
- Other plugins can tell Glintwork who is friendly, such as the members of a party or a
  claim, through relation sources of the Glintwork API. A friend is spared and reached as a
  teammate is. Each source is asked after scoreboard teams, is logged when it is added and
  removed, shows in the Relations section of `/glintwork diagnostics`, and goes when its
  plugin disables. A source that reports a failure makes the relation unknown unless another
  source calls the pair friendly, so harmful effects stop and ally effects do not reach, as
  when scoreboard teams cannot be read. A source that throws is counted in diagnostics and
  logged with the name of its plugin.

### Changed
- `/glintwork info` and the info menu name the trigger `damage_taken` "taking damage"
  instead of "being hit", which also fits a burn or a fall. An existing `lang/en.yml` keeps
  its text; deleting its line `damage_taken: "being hit"` brings the new one at the next
  start.

### Fixed
- The condition `health_below` reads a target at full health as 100% also when its maximum
  health is not a whole number, such as 20.3 from an attribute modifier, so `percent: 100`
  no longer holds at full health and Nursery no longer tries to heal such a player.
- In a world where WorldGuard's regions are turned off, the enchantments that break, place or
  change blocks or summon mobs, such as Blast, VeinMiner, TreeFeller, Harvester, Planter,
  Tiller, GreenThumb, Sticky-Shot, Necromancer and Guards, count WorldGuard as letting every
  player build there, and no longer act only for a player with WorldGuard's bypass
  permission. The same holds for a player WorldGuard counts as a fake player, such as an
  NPC, while its `regions.fake-player-build-override` is on in that world.

## [0.5.0] - 2026-12-25

### Added
- Book chances can be turned off. With `books.chances: false` in `config.yml`, every book that
  may go on an item always goes on and never destroys, and no success or destroy percent shows
  to a player on a book, in a menu or in a message. The limit of an item, conflicts and
  permissions still refuse a book. New books are stored with 100 success and 0 destroy, with
  two exceptions: `/glintwork book` stores the percents typed with it, and a book the
  blacksmith makes from two books stores the lower success of the two and the higher destroy of
  those that can fail. Books that exist already keep their stored percents, hidden, and those
  count again when the key is set back to `true`; two such books with different stored percents
  look alike and do not stack. The text on a book is brought in line for the players online at
  `/glintwork reload`, and when its holder joins, opens a container or a menu, closes an
  inventory, or picks up or selects a book. The shop sells no dust and no scrambler while
  chances are off, and the tinkerer takes no book that `tinkerer.yml` pays in mystery dust; the
  server log and `/glintwork validate` warn about such a `books.reward`. `/glintwork dust` and
  `/glintwork scrambler` still give their items. Dust and scramblers that players hold stay in
  their inventories and do nothing: a click with one is refused and nothing is taken. The black
  scroll gives its book without percents. The default, `true`, changes nothing, and a
  `config.yml` without the key reads as `true`. The key is read again at `/glintwork reload`.
  New texts in `lang/en.yml` for the lines without percents are added to an existing file.
- Glintwork now keeps a database file, `glintwork.db`, in its folder, for kit cooldowns.
  Nothing is downloaded for it. A database that cannot be opened is named in one line of the
  server log, and until it is fixed and the server restarts, kits with a cooldown cannot be
  claimed and `/glintwork kits reset` is refused; kits without a cooldown, `/glintwork kits
  give` and the rest of the plugin run as before. A save that fails is named in the log too,
  and kits with a cooldown cannot be claimed until a save goes through, which Glintwork keeps
  trying. `/glintwork diagnostics` shows its state under Kits.
- Kit files. Each file of the new `kits` folder is one kit: the items it gives, with
  enchantments at one level or at a level drawn anew for each claim, a cooldown, an icon for
  the menu and commands to run, which may name `<player>` and `<uuid>`. The name and
  description of a kit are `kit.<id>.name` and `kit.<id>.description` in the language file, and
  a kit without a name shows its id in title case. `kits/example.yml` is written once, switched
  off, as an example to copy: a deleted example stays deleted. `/glintwork validate` names each
  mistake in a kit file with the file and the key, and checks the kits against the enchantment
  files as they now read, so its answer holds for the reload that follows. A kit file with a
  mistake gives no kit until it is fixed, also when the mistake comes in with a `/glintwork
  reload`, which then names the kits it withdrew, and the other kits still load. An item whose
  enchantments break a rule of Glintwork, such as a level above the highest level, is a mistake
  unless the item has `bypass-policy: true`, and each load names in the server log every kit
  whose `bypass-policy` sets a rule aside. An enchantment that is switched off is a warning,
  not a mistake, and a claim leaves it out. A name or lore line with an old colour code (the
  section sign) is a mistake too. `/glintwork diagnostics` counts the kits and holds the kit
  files. New in `config.yml`: `kits.enabled`.
- Kit commands. `/glintwork kits give <kit> [player]` hands a kit to a player without asking
  for the kit permission or the wait, and starts no wait. `/glintwork kits claim <kit>
  [player]` claims a kit for a player with the checks of a claim, without asking
  `glintwork.player.kits`: the player needs `glintwork.kit.<id>`, a running wait refuses the
  claim, and the claim starts the wait. `/glintwork kits reset <kit> <player>` ends a wait,
  also for a player who is offline, by name or by id. A kit whose file has `enabled: false` is
  neither given nor claimed. A kit is given whole or not at all: an inventory without room
  refuses it, nothing is dropped and no wait starts. With `auto-equip`, armor goes on only
  where the armor slot is empty, and a worn piece is never replaced. A dead player gets no kit.
  The commands of a kit run from the console once its items are given, and one the server does
  not have, or one that ends in an exception, is named in the server log with the kit and the
  player. The sender reads how a give or a claim ended; a remote console finds that line in the
  server console. With `kits.enabled: false` the kit menu stays closed, a player who tries to
  open it reads that kits are switched off, and every claim is refused; `kits give` and `kits
  reset` work either way. A kit that the last `/glintwork reload` withdrew for a mistake in its
  file is answered with a line that names `/glintwork validate`. Players claim on their own
  from the kit menu below. New permissions: `glintwork.admin.kits.give`,
  `glintwork.admin.kits.claim` and `glintwork.admin.kits.reset` (operators, part of
  `glintwork.admin.*`); `glintwork.kit.*` (operators), where a `glintwork.kit.<id>` that is set
  for a player decides for that kit; and `glintwork.bypass.kit-cooldown` (nobody by default,
  operators included), which lets a player claim while a wait runs.
- The kit menu. `/glintwork kits` opens it for a player with the new permission
  `glintwork.player.kits` (everyone, part of `glintwork.player.*`). It lists every kit that is
  switched on, and each kit says whether the player can claim it now, how long the wait still
  runs, or that the player lacks its permission. A left click claims a kit and a right click
  shows what it gives: the items of a claim, then the items it only shows, with the
  enchantments and the amounts, as copies that no click can take. A button switches what a left
  click does, for players who cannot right click, such as on a touch screen, and the preview
  has a button that claims the kit. A kit that a reload changed or took away while the menu was
  open is never given as it was shown. The new file `menus/kits.yml` lays out both menus. A
  mistake found in it when the server starts keeps only the kit menu closed until it is fixed
  and `/glintwork reload` is run; at a reload the menus keep their last layout. The log names
  the mistake. With `import.ce-aliases`, `/gkitz` opens the menu, `/gkitz give <kit> [player]`
  claims a kit with every check and `/gkitz reset <kit> <player>` ends a wait. `/glintwork
  import crazyenchantments permissions` now maps the kit permissions of CrazyEnchantments, with
  kit names turned into kit ids.
- The CrazyEnchantments import brings over kits. Each kit of `GKitz.yml` becomes a file of the
  `kits` folder with its items, its preview items (`Fake-Items`), its commands, its cooldown,
  its icon, its slot as the order of the menu and `Auto-Equip`. A kit whose name holds a dot,
  or that has no item and no command to carry over, is not imported, and the report says so;
  two kit names that make the same id get `_2`, `_3` and so on, with a note. A cooldown such as
  `1d 12h` is written as `36h`; a kit whose cooldown cannot be read is switched off, and the
  report says so. Each item a claim gives that holds an enchantment of Glintwork gets
  `bypass-policy: true`, so it is given as written; with `UnSafe-Enchantments: false` in the
  `config.yml` of CrazyEnchantments its levels stop at `MaxPower`. An enchantment that the
  `Enchantments.yml` of CrazyEnchantments does not hold is left out. An option of an item that
  cannot be carried over is left out with a line in the report, and an item whose `Item` names
  no item of the server is left out whole. The edited name or lore of a kit the import writes
  goes to the language file as plain text where the file has none for that kit yet, and an
  edited `Inventory-Name` to `gui.kits.title`. `Settings.GKitz.Enabled: false` in the
  `config.yml` of CrazyEnchantments becomes `kits.enabled: false`. A kit file is only ever
  created, never replaced, and each kit file an import writes is listed in `received-kits.txt`,
  so a deleted kit file is not written again; a copy of `received-kits.txt` goes to
  `backups/import` first. A `GKitz.yml` that is not UTF-8 brings over no kit whose items or
  commands hold letters outside English, until it is saved as UTF-8. The waits of `Data.yml`
  that still run are carried over with their end times and need no `/glintwork reload`. Waits
  that have ended are left out, and so are waits for a kit that the import left out or whose
  file was deleted; a kit file of the same id that was there already and stays as it is gets
  the waits. Each wait is taken once: a wait ended with `/glintwork kits reset` stays ended at
  a later import, and no wait is shortened. An import while CrazyEnchantments is still running
  says so in a note: run it once more after removing CrazyEnchantments and restarting the
  server, so the waits of players who were online are carried over too.
- The enchantment info opens on the item in the main hand when it holds enchantments of
  Glintwork or one fits it, unless Glintwork stands by. A book, dust, scroll or other item of
  Glintwork, a stack of more than one item and an item that a newer Glintwork wrote open the
  item groups. Its title shows the places the item uses of its limit, and it lists the
  enchantments on the item and whether a book or the blacksmith can raise each, those that fit
  it and whether they can go on now, those that cannot share it with one on it, and those that
  do not fit it. Enchantments on the item that are switched off or that no file has are listed
  too, and they still take a place. The list follows the rules books and the blacksmith follow
  and changes nothing. A click on an enchantment of that list puts its details in chat. Back
  lists the item groups as before. `info.open-on-held-item` in `config.yml` switches the start
  off; a `config.yml` without it reads as `true`. New in `menus/info.yml`: the `entries` items,
  the `held` button that shows the item and its places, and the `on-item`, `fits`, `conflicts`
  and `no-fit` buttons that show one part at a time. A server that updates keeps its
  `menus/info.yml`, so the new buttons show once they are added under `buttons` and `/glintwork
  reload` runs. New texts in `lang/en.yml` are added to an existing file.

## [0.4.0] - 2026-12-23

0.3.0 was never released as a version of its own; its work is included here, so this section
lists every change since 0.2.0. The 0.3.0 alpha build on Modrinth was a snapshot of this work
in progress.

### Added
- An import from CrazyEnchantments. `/glintwork import crazyenchantments` lists what an import
  of the files in `plugins/CrazyEnchantments` would change, and
  `/glintwork import crazyenchantments apply` makes the changes. It carries over the values a
  server edited: a value that equals the CrazyEnchantments default is left alone, and a second
  import changes nothing. The files of CrazyEnchantments are never changed, and each file an
  apply changes is first copied to `plugins/Glintwork/backups/import`. An apply names what puts
  its changes in effect: `/glintwork reload` for the changed files, and a server restart for
  `import.ce-aliases`. The import needs the new permission `glintwork.admin.import`, for
  operators. Details: https://alaz.so/glintwork/docs/migrating-from-crazyenchantments
- From `Enchantments.yml` the import carries over `Enabled`, `MaxPower`, `Enchantment-Type`,
  `Categories`, `Conflicts` and the `Chance-System`, to the matching file in
  `plugins/Glintwork/enchantments`; from `Enchantment-Types.yml` the items a server added to a
  type or took out of one, to the item group of that type in `groups.yml`; from an edited
  `BlockList.yml` the block group `blast_blocks` of `groups.yml`, which then holds exactly the
  blocks of the list; and from `Tinker.yml` the amounts items pay for vanilla and
  CrazyEnchantments enchantments, to `items.enchantments` of `tinkerer.yml`. Names,
  descriptions and the other texts it carries over go to the language file of `locale.default`
  as plain text: colors are not imported.
- From the `config.yml` of CrazyEnchantments the import carries over edited settings, such as
  the limits, the chances of the black scroll and a `Toggle-Metrics` of `false`
  (`metrics.enabled`, in effect after a server restart); the cost, currency, rarity, ranges and
  lost book of each category, to `categories.yml`; the shop items, to `shop.items`, where a
  cost and its currency are one price, so an item gets both when one of them is edited; and the
  shop layout, to `menus/shop.yml`, where slots are counted from 0, so slot 11 becomes 10, and
  a category, blacksmith, tinkerer or info button with `InGUI: false` loses its entry. A
  category a server made is added, with a button in `menus/shop.yml`: set `color` for it by
  hand, and restart the server to see its button.
- Not imported: kits (`GKitz.yml`, `Data.yml`) and `Messages.yml`. Also not imported, since
  they work another way in Glintwork: `HeadMap.yml`, the `Book` amounts of `Tinker.yml`,
  `CESuccessOverride`, `CEFailureOverride`, the chance of a protection crystal and the costs of
  the blacksmith. For each of these six that a server edited, the report names what to set by
  hand. Every other edited setting of the `config.yml` of CrazyEnchantments that is not carried
  over gets one line that names the key of Glintwork to set by hand, or says that Glintwork has
  no such setting. The import also says where the defaults of the two plugins differ, such as
  the lost books in the shop, the limits and the prices.
- Every preview and apply writes its full report to a new file in `plugins/Glintwork/imports`
  and names that file; the last 10 previews and 20 applies are kept. The report is grouped by
  the file of CrazyEnchantments: what is imported, what to set by hand, what needs a fix before
  another import, and what is not imported. A preview writes that one file and changes nothing
  else.
- The command names of CrazyEnchantments run Glintwork commands when `import.ce-aliases` in
  `config.yml` is `true`. `/ce`, `/enchanter` and `/crazyenchantments` take `add`, `remove`,
  `book`, `lostbook`, `dust`, `scroll`, `crystal`, `scrambler`, `slotcrystal`, `bottle`,
  `check`, `info`, `limit`, `help` and `reload` with the arguments in the order
  CrazyEnchantments 2.9.0 took them, so `/ce book Gears 1 1 Steve` works as it did.
  `/tinkerer`, `/tinker`, `/blacksmith`, `/bsmith` and `/bs` open the tinkerer and the
  blacksmith. A name another plugin has stays with that plugin. Each command asks for the
  Glintwork permission of the command it runs. The setting is off in new installs, is read when
  the server starts, and does nothing while CrazyEnchantments is on the server. An apply sets
  it to `true` and says to restart the server.
- `/glintwork import crazyenchantments permissions` lists which Glintwork permission stands for
  each permission of CrazyEnchantments 2.9.0. With LuckPerms on the server it lists instead the
  LuckPerms commands that give the Glintwork permission to every group and player that holds a
  CrazyEnchantments one, and changes nothing itself.
  `/glintwork import crazyenchantments permissions table` always shows the list of permissions.
  Permissions are not aliased: a `crazyenchantments.*` permission gives nothing in Glintwork.
  `/glintwork tinkerer <player>` and `/glintwork blacksmith <player>` open the menu for another
  player, with the new permissions `glintwork.admin.tinkerer` and `glintwork.admin.blacksmith`,
  both for operators.
- `/glintwork import finalize` ends the fallback to CrazyEnchantments. Until then a server that
  had CrazyEnchantments keeps the CrazyEnchantments data of every item Glintwork changes in
  step, so CrazyEnchantments can be put back. The command shows a code;
  `/glintwork import finalize <code>` within 60 seconds, by the player or console that asked
  for it, makes it final. It needs the new permission `glintwork.admin.import.finalize`, for
  operators, and `glintwork.admin.import`, and is refused while CrazyEnchantments is on the
  server. A finalize cannot be undone: only a restore of a server backup brings the
  CrazyEnchantments data back.
- After the finalize Glintwork writes no CrazyEnchantments data and removes it from items a few
  at a time: the inventory and ender chest of a player who joins, chests, barrels, shulker
  boxes, hoppers, dispensers and droppers a player opens, and items a player picks up, selects
  or uses. An item keeps every enchantment, level, slot and protection. Items elsewhere keep
  working, since Glintwork still reads CrazyEnchantments data, and are converted once a player
  holds them. At each start that finds the files of CrazyEnchantments, Glintwork remembers its
  enchantment names and protection texts in `crazyenchantments.lore.yml` of its own folder.
  Once the import is applied, the CrazyEnchantments folder can be deleted: the old lore lines
  are still recognised.
- Five projectile enchantments. Boom, Lightning, Sticky-Shot and Doctor go on bows, crossbows
  and tridents, MultiArrow on bows and crossbows. Boom may deal 5 damage to the hostile mob or
  player an arrow or trident struck and to the hostile mobs and players within 3 blocks; it
  breaks no block and starts no fire. Lightning does the same within 2 blocks, with a lightning
  bolt that is only a look. MultiArrow may add one extra arrow per level; the extra arrows
  cannot be picked up and strike only foes. Sticky-Shot may leave a cobweb for 5 seconds where
  an arrow or trident lands, and removes every web it placed, also after a restart. Doctor
  heals a friend an arrow or trident reaches instead of hurting them. An arrow, a spectral
  arrow or a thrown trident carries the enchantments of the item that shot it; a crossbow's
  firework rockets and anything a dispenser shoots carry nothing. Details:
  https://alaz.so/glintwork/docs/enchantments/projectiles
- Sixteen combat enchantments. Seven act on a kill or a death: Headless (sword) and
  Decapitation (axe) may drop the head of the mob or player killed, Inquisitive (sword) may
  make a mob drop more XP, Recover (armor) gives Absorption and Regeneration for every kill,
  Charge (sword) gives Speed to the killer of a player and their friends nearby, Revenge
  (sword) gives Speed, Regeneration and Haste to the holder's friends near where they died, and
  SelfDestruct (armor) sets off a blast where the wearer fell when a player kills them.
  `heads.yml` lists the head each entity drops, with its odds, and `/glintwork reload` applies
  it. An entity the server does not have, an armor stand or a mannequin is left out with a
  warning. With any other mistake the file is not applied at a reload, and at startup the
  plugin does not enable until the file is fixed.
- The other nine combat enchantments act on a hit. Paralyze (sword) may slow the victim and
  deal 5 damage to the hostile mobs and players within 2 blocks of it, and StormCaller (armor)
  may deal 5 damage to a melee attacker and to the hostile mobs and players within 2 blocks of
  the attacker, each with a lightning bolt that is only a look. BattleCry (axe) may push the
  foes around the holder away. Leadership (armor) may add to the wearer's hits for each friend
  nearby. Disarmer (sword) may move an armor piece of a player struck into their inventory,
  Disorder (sword) may shuffle their hotbar, DemonForged (axe) may wear down one of their armor
  pieces, and SkillSwipe (sword) may move some of their experience points to the attacker. Rage
  (sword) builds with each hit that lands on a foe and makes the later hits stronger. Details:
  https://alaz.so/glintwork/docs/enchantments/combat
- Ten movement and aura enchantments, checked once a second. Nursery (armor) may heal half a
  heart and Implants (helmet) may restore food points while the wearer walks, runs, swims or
  glides; riding or being carried by water does not count. HellForged (armor, tools, weapons,
  shields, elytra and fishing rods) may give durability back, while the wearer moves, to each
  worn or held item that carries it. Commander (helmet) gives Haste and Angel (armor) gives
  Regeneration to the friends within 5 blocks of the wearer, one more with each level. On
  armor, Blizzard gives Slowness to the players within 3 blocks who are not friends, Intimidate
  gives them Weakness, AcidRain may give them Poison, SandStorm may give them Blindness and
  Radiant sets them on fire, which Fire Protection shortens and which never spreads to blocks.
  These five auras act at most once every 5 seconds per wearer, reach only players in clear
  sight, let protection plugins decide for each, and never reach mobs, villagers, animals or
  armor stands. Details: https://alaz.so/glintwork/docs/enchantments/movement-and-auras
- Five ally enchantments. Tamer, Guards, Infestation, Necromancer and BeeKeeper (armor) call
  wolves, iron golems, endermites and silverfish, zombies or bees when a mob or a player hits
  the wearer in melee or with a projectile, at most once every 30 seconds per enchantment.
  Allies last up to 30 seconds, fight only the wearer's foes, appear only where the wearer may
  build, drop nothing, change no block, and are gone when the wearer leaves, dies, changes
  world or goes into creative or spectator mode, and after a restart.
  `engine.allies.per-player` (16) and `engine.allies.per-chunk` (24) in `config.yml` cap the
  allies out at once. Area damage, auras and MultiArrow's extra arrows spare the player's own
  allies, and an ally of a friend counts as a friend.
- Wings (boots) lets a player in survival or adventure fly in the worlds and regions
  `enchantments/wings.yml` lists, the world named `world` as shipped. Another player who is not
  a friend, within 25 blocks and in clear sight, ends the flight 3 seconds after a warning
  above the hotbar, and the fall damage of that landing is cancelled. A flying wearer cannot
  fly out of the area. Flight from creative, spectator or another plugin is never taken away.
  Its messages are under `movement.flight` in `lang/en.yml`.
- The new permissions `glintwork.bypass.aura`, which keeps a player out of reach of every aura,
  and `glintwork.bypass.wings`, which keeps a player's flight when an enemy comes near, both
  default `false`. Operators do not have them unless they are given, while the players of a
  LuckPerms group with `*` or `glintwork.*` have them unless the group is also given the
  permission set to `false`.
- Eight enchantments of Glintwork's own, in the new category `glintwork`. Last Stand
  (chestplate) gives its wearer Resistance II and Regeneration II when a melee hit or any
  projectile hits them at 3 hearts or less, at most once a minute. Blood Pact (helmet) makes
  its wearer deal 5% more melee damage with each level and take as much more from melee hits
  and from the damage an enchantment deals to them. Frenzy (sword, axe) gives Haste for 3
  seconds on a hit within 3 seconds of the one before. Blackout (axe) may give a player it hits
  Darkness for 5 seconds. Tremor (mace), on a hit after a fall of 3 blocks or more, damages the
  hostile mobs and players within 3 blocks of the victim. Updraft (crossbow, trident) may give
  Levitation II to the mob or player its arrow or trident hits. Lucky Catch (fishing rod) gives
  Luck for 30 seconds on reeling in, at most once every 2 minutes, and Spiked Hook (fishing
  rod) poisons a mob or a player the hook reels in, where protection plugins allow it. Details:
  https://alaz.so/glintwork/docs/enchantments/originals
- The category `glintwork` in `categories.yml` holds these eight. Its books cost what legendary
  books cost, with levels 1 to 3, and it sells no lost book. Its button is on slot 31 of
  `menus/shop.yml`. A server that updates receives the eight files once, enabled, so they work
  on items that hold them, but its shop does not sell them until `menus/shop.yml` has
  `glintwork` with a slot and a material under `categories` and `/glintwork reload` runs. Its
  `categories.yml` is not changed: the category has the plugin's numbers until the file has a
  category named `glintwork`. To sell none of them, remove `glintwork` under `categories` in
  `menus/shop.yml`; to switch them off, set `enabled: false` in their files or delete the
  files, and a deleted file does not come back.
- For definition files: the triggers `projectile_friend`, for an arrow or trident that reaches
  a friend of its shooter, and `interval`, which fires once a second for each player who wears
  or holds an item that answers it; the conditions `moving`, `food_below`, `repairable` and
  `fallen`; and the option `per` on `projectile_hit` and `projectile_friend` (`hit` by default,
  `projectile` or `shot`) and on `projectile_launch` (`projectile` by default, or `shot`): how
  often the projectiles of one shot may start the enchantment. Boom, Lightning, MultiArrow and
  Sticky-Shot use `shot`, so the side arrows of Multishot never start them.
- New effects for definition files: `area_damage`, `area_push`, `multi_arrow`, `cobweb`,
  `friends_potion`, `damage_per_friend`, `drop_head`, `kill_xp`, `disarm`, `hotbar_shuffle`,
  `armor_wear`, `xp_steal`, `rage`, `repair`, `aura_potion`, `aura_fire`, `summon` and
  `flight`. `rage` takes `display` (`action_bar`, `boss_bar` or `none`); its lines are
  `combat.rage.bar` and `combat.rage.lost` in `lang/en.yml`. Details:
  https://alaz.so/glintwork/docs/writing-enchantments/effects
- `/glintwork diagnostics` has the new sections Projectiles, Combat, Movement and auras, and
  Ally summons, and says whether the import is finalized. `/glintwork explain` shows the checks
  of an `interval` trigger under Checked each second, and names why a summon called fewer
  allies than its count, or none.
- An entry under `enchantments` of `tinkerer.yml` is an amount per level, or
  `{base: 20, per-level: 1}`: 20 for holding the enchantment and 1 more for each of its levels.

### Changed
- Venom, IceFreeze, Sniper, Piercing and Pull also go on crossbows and tridents in new
  installs. A server that already has their files keeps them on bows until their `groups` line
  reads `groups: [bow, crossbow, trident]` and `/glintwork reload` runs. Their descriptions in
  a `lang/en.yml` already on the server keep the old text until they are changed or removed.
- An enchantment on several worn or held items makes one attempt per trigger, at its highest
  level. Savior on four pieces no longer halves a hit four times, and Maneuver, Enlightened,
  Cactus, Insomnia and PainGiver on several pieces answer once per hit.
- A `damage_taken` trigger whose effects only change the hit or heal the wearer also answers
  damage an enchantment causes, so Savior, Crouch, Maneuver, SystemReboot and Enlightened work
  against the damage Cactus and Insomnia deal back and the damage Boom and Lightning deal
  around the entity struck.
- `projectile_launch`, a projectile landing on a block, `interact`, `sneak`, `move_block` and
  `fish` run their effects only once the event stands: one that a plugin cancels runs nothing
  and gives the cooldown back. `kill` and `death` run their effects once the death stands, so a
  death a plugin cancels runs nothing.
- An enchantment whose effects all changed nothing does not use its cooldown, and
  `/glintwork explain` shows the attempt as `unchanged`. Doctor, Enlightened, Lifesteal and
  Vampire show it when the one they heal is at full health, FeedMe when the food bar is full
  and Nutrition when the saturation is as high as the food level.
- `/glintwork transactions` and the times of the last failure in the Protection and Relations
  sections of `/glintwork diagnostics` are in the time zone of the server with its offset.
  `transactions.log` keeps UTC.

### Fixed
- `fish` fires when the line is reeled in or when a bite is missed, and no longer also when a
  fish swims toward the bobber, which ran its enchantments twice for one catch.
- Over RCON, a Glintwork command whose answer comes after it ends, such as
  `/glintwork import crazyenchantments`, `/glintwork diagnostics` and the commands that give
  items, answers at once that the result shows in the server console.
- `/glintwork info` and the info menu show the chance of an enchantment once when two of its
  triggers are the same and have the same chance, and no longer twice.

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
