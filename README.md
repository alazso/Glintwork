# Glintwork

Custom enchantments for Paper servers, built as an independent replacement for CrazyEnchantments.

**Requires Paper 26.1.2 (build 66 or newer) and Java 25.** A server on 1.21.x must update before it can run
Glintwork. Folia is supported.

## Status

0.2.0 is the first public alpha. Download `glintwork-0.2.0.jar` from the
[v0.2.0 release](https://github.com/alazso/Glintwork/releases/tag/v0.2.0), or build the jar from this repository
(see [Build](#build)), and use it on a copy of your server, never on the live one.

## What works in 0.2.0

- **68 enchantments** with the levels, categories and chances of CrazyEnchantments: the potion effects of worn
  armor, the sword, axe and bow effects on a hit, the armor effects on being hit, the mining tools Blast,
  VeinMiner and TreeFeller, the farming tools GreenThumb, Harvester, Tiller and Planter (see
  [Farming enchantments](#farming-enchantments)), and the drop tools AutoSmelt, Furnace, Experience and
  Telepathy. The categories of the mining, farming and drop tools are Glintwork's own.
- **Protection plugins and friends.** An effect that reaches an entity other than the one an enchantment hit asks
  first: damage and fire go through the server's own events, and harmful potion effects, pushes and pulls follow
  the rules of [Protection](#protection), WorldGuard regions included. Players on a scoreboard team with friendly
  fire off are friends and spare each other (see [Friends](#friends)). The mining and farming tools change each
  block through the server's own events, as the player would, so protection decides on every block.
- **Enchantment books.** A book holds an enchantment, a level, a success percent and a destroy percent. Pick it
  up and click it on an item to apply it. Success is rolled first, and only a book that fails can destroy the
  item, with its destroy percent, in the order CrazyEnchantments rolls them. See
  [Enchantment books](#enchantment-books).
- **The shop.** `/glintwork` opens a menu that sells one random book of a category for the price of that
  category, lost books, dust, scrolls and crystals on pages of their own, and a scrambler, which a click on its
  button buys at once. A purchase that cannot be finished is refunded, and the rare one that cannot be refunded is
  listed for an admin in `/glintwork transactions`.
- **Lost books.** A lost book names a category. A right click with it in the hand turns it into one random
  book of that category.
- **Dust.** Success dust raises the success percent of a book and destroy dust lowers its destroy percent.
  Mystery dust turns into one of the two, or into failed dust, on a right click.
- **Scrolls.** A white scroll protects an item from the next book that would destroy it or take an enchantment
  off it, a black scroll takes one enchantment off an item as a book, and a transmog scroll puts the enchantments
  of an item in order.
- **The scrambler.** It gives an enchantment book a new success and destroy percent from the ranges of its
  category, in the click. A short animation follows, which changes nothing.
- **Slot limits and slot crystals.** Each item holds a limited number of enchantments, set in `config.yml` or by
  permission, and a slot crystal gives an item one more place, up to a maximum.
- **Protection crystals.** A protected item stays in the inventory when its player dies and is there again on
  respawn.
- **The blacksmith.** `/glintwork blacksmith` combines two equal books into one of the next level, or gives one
  item the enchantments of another of its kind, for a price set in `config.yml`.
- **The tinkerer.** `/glintwork tinkerer` buys enchantment books and enchanted items for the rewards set in
  `tinkerer.yml`. The player picks stacks in their own inventory, and nothing is taken before they click sell.
- **Enchantment info.** `/glintwork info` shows what each enchantment does, by item group or by search, and
  `/glintwork list` prints the enabled enchantments in chat.
- **Your own enchantments**, written as one small file each, with no code.
- **One set of rules** for what may go on an item: item type, conflicts, highest level, a limit per item and an
  optional permission per enchantment.
- **`/glintwork`** (alias `/gw`) to add and remove enchantments, give books and items, reload and check files,
  and to see why an enchantment did or did not run.
- **Languages.** Every message, enchantment name and description is in `lang/en.yml`, and each player can see
  their own language.

Not in 0.2.0: kits and an importer for CrazyEnchantments settings. Boom and Lightning are on main for 0.3.0: on a
bow, a crossbow or a trident, an arrow or trident that lands may hurt the hostile mobs and players within a few
blocks of where it struck, once per shot. MultiArrow is on main for 0.3.0 as well: on a bow or a crossbow, a shot
may bring extra arrows beside it that take no arrows, cannot be picked up, strike only foes and change no block. So
is Sticky-Shot: an arrow or trident that lands may leave a cobweb for 5 seconds where it struck, once per shot;
every web is removed, also after a restart, and never drops string. So is Doctor: an arrow or trident that reaches
a friend of the player who shot it heals the friend instead of hurting them, once per friend and shot; see
[Friends](#friends). Venom, IceFreeze, Sniper, Piercing and Pull also go on a crossbow or a trident on main for
0.3.0; a server that already has their files keeps them on bows until you change their `groups` line to
`[bow, crossbow, trident]` and run `/glintwork reload`.

Paralyze and StormCaller are on main for 0.3.0: a sword hit may slow its victim and strike the hostile mobs and
players within 2 blocks with a lightning look, and armor hit in melee may strike the attacker and the hostile mobs
and players within 2 blocks of it with a lightning look. So is BattleCry: an axe hit may push the hostile mobs and
players within 3 blocks away. So is Leadership: armor that may add a quarter heart to the wearer's hit for each
friend nearby. So are Headless and Decapitation: a kill with a sword or an axe may drop the head `heads.yml` lists
for the mob or player killed. So is Inquisitive: a sword kill may multiply the XP a mob drops. So is Recover: armor
that gives the wearer Absorption and Regeneration for each kill. So are Charge and Revenge: on a sword, killing a
player gives the killer and their friends nearby Speed, and dying gives the friends nearby Speed, Regeneration and
Haste. So is SelfDestruct: armor that, when a player kills the wearer, sets off a blast that hurts the hostile mobs
and players within 3 blocks and leaves every item and block alone. So is Disarmer: a sword hit on a player may move
one of their armor pieces into their inventory, and with no room nothing moves. So is Disorder: a sword hit on a
player may shuffle their hotbar. So is DemonForged: an axe hit on a player may wear down one of their armor pieces.
So is SkillSwipe: a sword hit on a player may move some of their experience points to the attacker. So is Rage:
each sword hit that lands builds a multiplier for the later hits, shown above the hotbar and never in chat.

Nursery and Implants are on main for 0.3.0: while the wearer walks, runs, swims or glides, armor may heal half a
heart and a helmet may restore food points, on a chance rolled once a second. Neither acts at full health or on a
full food bar, riding or being carried by water does not count as moving, and the check runs only for players who
wear one. So is HellForged: while the wearer moves, each worn or held item that carries it may regain durability by
the level that item holds; it needs no other enchantment, and no other item is repaired. So are Commander and
Angel: a helmet and armor that give the friends within 5 blocks of the wearer, one block more with each level,
Haste and Regeneration, kept topped up while they stay near; the wearer gets none, and a player without friends
gives nothing. So are Blizzard and Intimidate: armor that gives the players within 3 blocks of the wearer who are
not friends Slowness and Weakness for a few seconds, at most once every 5 seconds; only players in clear sight of
the wearer are reached, protection plugins decide for each of them, and mobs, villagers, animals and armor stands
are never reached. So are AcidRain and SandStorm: armor that may give the same players Poison and Blindness, on a
chance rolled once a second; the poison never kills. So is Radiant: armor that sets the same players on fire for 2
seconds, 1 second more with each level; Fire Protection shortens the fire, and it never spreads to blocks. See
[Movement and auras](#movement-and-auras).

Tamer, Guards, Infestation, Necromancer and BeeKeeper are on main for 0.3.0: armor that, when the wearer is hit,
calls wolves, iron golems, endermites and silverfish, zombies or bees to fight the attacker for 30 seconds. They
fight only the wearer's foes, drop nothing and are gone when the wearer leaves. See [Ally summons](#ally-summons).

Wings is on main for 0.3.0: boots that let a player in survival or adventure fly in the worlds and regions its file
lists, the world named `world` as shipped. Another player who is not a friend coming near ends the flight after a
short warning, with no fall damage on the landing, and so does taking the boots off in the air. Flight from
creative, spectator or another plugin is never taken away. See [Wings](#wings).

The shipped enchantments are: adrenaline, antigravity, autosmelt, berserk, blast, blessed, blindness, burnshield,
cactus, confusion, crouch, cursed, cyborg, dizzy, doubledamage, drunk, enlightened, execute, experience, famished,
fastturn, feedme, fortify, freeze, furnace, gears, glowing, greenthumb, harvester, haste, hulk, icefreeze,
insomnia, lifesteal, lightweight, maneuver, mermaid, molten, ninja, nutrition, obliterate, overload, oxygenate,
paingiver, piercing, planter, pull, rekt, rocket, savior, shockwave, slowmo, smokebomb, snare, sniper, springs,
systemreboot, telepathy, tiller, trap, treefeller, valor, vampire, veinminer, venom, viper, voodoo and wither.
Added on main for 0.3.0: acidrain, angel, battlecry, beekeeper, blizzard, boom, charge, commander, decapitation,
demonforged, disarmer, disorder, doctor, guards, headless, hellforged, implants, infestation, inquisitive,
intimidate, leadership, lightning, multiarrow, necromancer, nursery, paralyze, radiant, rage, recover, revenge,
sandstorm, selfdestruct, skillswipe, sticky_shot, stormcaller, tamer and wings.

## Install the alpha

Do this on a copy of your server.

1. Take a full backup of the server: worlds, player data and the `plugins` folder.
2. Update the copy to Paper 26.1.2 build 66 or newer, running on Java 25.
3. If the server has CrazyEnchantments, remove its jar from `plugins` (see
   [Coming from CrazyEnchantments](#coming-from-crazyenchantments)). Leave its folder where it is.
4. Put `glintwork-<version>.jar` in `plugins` and start the server. It needs no other plugin.
5. Run `/glintwork status`. It answers that Glintwork runs and with how many enchantments.
6. Run `/glintwork book viper 3`, pick the book up and click it on a sword. Then run `/glintwork inspect` to see
   the enchantment on the item.

Glintwork writes its files to `plugins/Glintwork`:

| File | Content |
| --- | --- |
| `config.yml` | Lore, the rules for enchanting, books, languages, protection and metrics. Every key has a comment |
| `enchantments/<id>.yml` | One enchantment each |
| `groups.yml` | The sets of items an enchantment fits, such as `sword`, and the blocks the mining and farming enchantments act on |
| `categories.yml` | The tiers: Common, Rare, Legendary and Mythical, with their book rates and colors |
| `heads.yml` | The heads Headless and Decapitation drop, by the entity killed, with their odds |
| `lang/en.yml` | Messages, enchantment names and descriptions |

After an edit, `/glintwork validate` lists the mistakes in the files without changing anything, and
`/glintwork reload` puts the files in effect. A file with a mistake keeps what it had in effect, or is left out when it is new. Every other file takes effect.

## Coming from CrazyEnchantments

**Remove CrazyEnchantments before you run Glintwork.** Both plugins would act on the same items. If Glintwork
finds CrazyEnchantments on the server it stands by: no enchantment runs, no item is changed, and the console and
`/glintwork status` say why. It runs again once CrazyEnchantments is removed and the server restarted. While it
stands by, books, lost books, dust, scrolls, scramblers, slot crystals, protection crystals and bottles of
experience in Glintwork's own format still cannot be placed, thrown, used or fired by a dispenser, so the game does
not use them up; items in the CrazyEnchantments format are left to CrazyEnchantments.

What this build does with items that CrazyEnchantments enchanted:

- **It reads them where they are.** A sword, a piece of armor or a book from CrazyEnchantments works in Glintwork
  wherever it turns up: an inventory, a chest, a vault plugin, an auction listing. Nothing is scanned or
  converted. The 105 shipped enchantments, white scroll and crystal protection, the slot count and the rates of a
  book are read. An enchantment Glintwork does not have yet stays on the item, does nothing, and
  `/glintwork inspect` names it.
- **It leaves them unchanged** as long as Glintwork does not write to them. Putting CrazyEnchantments back then
  gives you the items as it left them.
- **It keeps both formats in step when it changes one.** From the first start that finds a
  `plugins/CrazyEnchantments` folder, every change Glintwork makes to an item (an added, upgraded or removed
  enchantment, used up protection, the rates of a book) is also written in the CrazyEnchantments form. If you put
  CrazyEnchantments back, it sees the current state of everything it knows. Enchantments only Glintwork has stay
  stored and do nothing there, and the lore is the one Glintwork wrote. `/glintwork diagnostics` says whether
  this is on.
- **It follows changes CrazyEnchantments made in between.** If CrazyEnchantments ran again and changed an item
  Glintwork had written, Glintwork takes the CrazyEnchantments values for everything CrazyEnchantments can hold.
- **A cleaned item is clean.** When the last enchantment and protection is taken off an item, both formats are
  removed, so the item stacks with a fresh one.
- **A CrazyEnchantments lost book opens like a Glintwork one.** Its category is read by name without regard to
  letter case, so a lost book of Common opens as the Glintwork category `common`. See [Lost books](#lost-books).
- **CrazyEnchantments dust works like Glintwork dust.** Its success, destroy and mystery dust keep their percent.
  See [Dust](#dust).
- **CrazyEnchantments scrolls work like Glintwork scrolls.** See [Scrolls](#scrolls).
- **A CrazyEnchantments scrambler works like a Glintwork one.** See [The scrambler](#the-scrambler).
- **A CrazyEnchantments slot crystal works like a Glintwork one.** See
  [Slot limits and slot crystals](#slot-limits-and-slot-crystals).
- **A CrazyEnchantments protection crystal works like a Glintwork one, and an item it protected is kept on
  death.** See [Protection crystals](#protection-crystals).
- **A CrazyEnchantments tinkerer bottle works like a Glintwork bottle of experience.** A right click drinks it.
  See [The tinkerer](#the-tinkerer).

Lost slots that CrazyEnchantments stored on an item are counted, also where its `Enable-SlotCrystal` setting was
off, and so are the extra slots an older CrazyEnchantments stored after a slot crystal.

A book keeps its two rates, and Glintwork rolls them in the order CrazyEnchantments does: success first, and only
a book that fails can destroy, with its destroy percent. A book with 90 success and 10 destroy adds its enchantment
on 90 of 100 uses and destroys the item on 1. A rate stored above 100 or below 0 counts as 100 or 0, and the stored
value stays until Glintwork changes the book.

The lore lines CrazyEnchantments wrote are replaced by Glintwork's when Glintwork first changes an item: the
enchantment lines, and the protection line of a white scroll or a protection crystal. Glintwork reads the names
from `plugins/CrazyEnchantments/Enchantments.yml` and the protection lines from its `config.yml` to find them, so
leave that folder where it is.

Going back to CrazyEnchantments, with everything as it was (items, balances, kit cooldowns and settings), means
restoring the backup from step 1. Nothing else is a full rollback.

### Import your CrazyEnchantments settings

The shipped enchantments start with the CrazyEnchantments default numbers. On `main`, not yet in a release,
`/glintwork import crazyenchantments` carries over what you changed in
`plugins/CrazyEnchantments/Enchantments.yml`. It never changes a file of CrazyEnchantments.

`/glintwork import crazyenchantments` writes nothing. It lists what it would change, one line for each value, with
what it skips and why. `/glintwork import crazyenchantments apply` makes the changes, and `/glintwork reload` puts
them in effect. Each file it changes is first copied to `plugins/Glintwork/backups/import`, which keeps the newest
20 copies of each file. Running it again changes nothing more.

It reads six things for each enchantment and writes them into the matching file in
`plugins/Glintwork/enchantments`:

| In `Enchantments.yml` | In the Glintwork file |
| --- | --- |
| `Enabled: false` | `enabled: false` |
| `MaxPower` | `max-level` |
| `Enchantment-Type` | `groups`, the item group with that name in lower case |
| `Categories` | `categories`, in lower case; each must be in `categories.yml` |
| `Conflicts` | `conflicts`, by the Glintwork ids |
| `Chance-System` `Base` and `Increase` | `chance` `base` and `per-level` of the one trigger that has a chance |

Only a value you changed is carried over. A value that still equals the CrazyEnchantments default is left alone, so
the Glintwork file keeps what it has, also where Glintwork differs from CrazyEnchantments on purpose (a bow
enchantment that also works on crossbows and tridents, for example).

`Base` and `Increase` are read as the file writes them. CrazyEnchantments 2.9.0 itself uses `Increase` as the base
chance and ignores `Base`, so after the import an edited chance works as its file reads, which may differ from what
the server ran.

The import changes one line for each value and leaves your comments and every other line as they were. Where your
file sets a `max` on a chance, the chance is skipped too. A value your Glintwork file writes over several lines is
skipped with a line that says so, for you to set by hand. Not imported: names and descriptions, the sound of an
enchantment, `Color` and `BookColor` (which CrazyEnchantments 2.9.0 does not read), a key Glintwork has no
enchantment for, and every other file of CrazyEnchantments. The report names an edited name, another sound, `Color`
and `BookColor`, and a key without an enchantment.

## Commands and permissions

The player comes last in a command and defaults to you.

| Command | Does | Permission |
| --- | --- | --- |
| `/glintwork` | Opens the shop. For the console, and for a player without the permission, it lists the commands | `glintwork.player.shop` (everyone) |
| `/glintwork help` | Lists the commands you may use | `glintwork.player.help` (everyone) |
| `/glintwork blacksmith` | Opens the blacksmith | `glintwork.player.blacksmith` (everyone) |
| `/glintwork info [enchantment]` | Opens the enchantment info, or shows one enchantment in chat | `glintwork.player.info` (everyone) |
| `/glintwork list [page]` | Lists every enabled enchantment, ten to a page | `glintwork.player.list` (everyone) |
| `/glintwork tinkerer` | Opens the tinkerer | `glintwork.player.tinkerer` (everyone) |
| `/glintwork add <enchantment> [level] [player]` | Puts an enchantment on the held item | `glintwork.admin.add` |
| `/glintwork remove <enchantment> [player]` | Takes an enchantment off the held item | `glintwork.admin.remove` |
| `/glintwork book <enchantment> [level] [amount] [player] [success] [destroy]` | Gives enchantment books | `glintwork.admin.book` |
| `/glintwork lostbook <category> [amount] [player]` | Gives lost books of a category | `glintwork.admin.lostbook` |
| `/glintwork dust <kind> [percent] [amount] [player]` | Gives success, destroy, mystery or failed dust | `glintwork.admin.dust` |
| `/glintwork scroll <kind> [amount] [player]` | Gives white, black or transmog scrolls | `glintwork.admin.scroll` |
| `/glintwork scrambler [amount] [player]` | Gives scramblers | `glintwork.admin.scrambler` |
| `/glintwork slotcrystal [amount] [player]` | Gives slot crystals | `glintwork.admin.slotcrystal` |
| `/glintwork protectioncrystal [amount] [player]` | Gives protection crystals | `glintwork.admin.protectioncrystal` |
| `/glintwork xpbottle <amount> [count] [player]` | Gives bottles of experience that hold that many points | `glintwork.admin.xpbottle` |
| `/glintwork limit [player]` | Shows how many enchantments the held item may hold, and where each number comes from | `glintwork.player.limit` (everyone) for your own item, `glintwork.admin.limit` for another player |
| `/glintwork give <item> <enchantment> [level] [player]` | Gives an item with an enchantment | `glintwork.admin.give` |
| `/glintwork reload` | Reads every file again | `glintwork.admin.reload` |
| `/glintwork validate` | Lists the mistakes in the files | `glintwork.admin.validate` |
| `/glintwork inspect [player]` | Lists the enchantments on held and worn items, and whether each is active | `glintwork.admin.inspect` |
| `/glintwork explain <player> <enchantment>` | Shows the last ten attempts of an enchantment and what decided each, and for one checked each second its latest check and the last that fired | `glintwork.admin.explain` |
| `/glintwork diagnostics` | Writes a file with versions, file errors, protection state, counters and recent log lines | `glintwork.admin.diagnostics` |
| `/glintwork status` | Says whether Glintwork runs or stands by | `glintwork.admin.status` |
| `/glintwork transactions` | Lists the transactions that need an admin | `glintwork.admin.transactions` |
| `/glintwork transactions resolve <reference>` | Marks one of them resolved | `glintwork.admin.transactions` |
| `/glintwork import <source>` | On `main`, not yet in a release: lists what an import would change; `crazyenchantments` is the one source | `glintwork.admin.import` |
| `/glintwork import <source> apply` | Makes those changes | `glintwork.admin.import` |

The admin permissions default to operators, and `glintwork.admin.*` grants all of them. The twelve player
permissions default to everyone, and `glintwork.player.*` grants all twelve.

| Permission | Meaning |
| --- | --- |
| `glintwork.enchant.<id>` | Needed to add that enchantment when `enchanting.require-permission` is on. Where it is not set, `glintwork.enchant.*` decides |
| `glintwork.deny.<id>` | A player for whom it is set to true gets nothing from that enchantment: no trigger runs, and nothing it gives while worn applies. Triggers and `/glintwork inspect` read it at once; worn effects follow within two seconds, without a change of equipment |
| `glintwork.bypass.policy` | Lets an admin command go past the enchanting rules. Each use is written to the log |
| `glintwork.bypass.aura` | A player for whom it is set to true is never reached by an aura, the effects `aura_potion` and `aura_fire`. Operators do not have it unless it is given |
| `glintwork.bypass.wings` | A player for whom it is set to true keeps the flight the effect `flight` gives when another player who is not a friend comes near. Operators do not have it unless it is given |
| `glintwork.base-limit.<n>` | Raises the places every item has for this player above `enchanting.base-limit`. See [Slot limits and slot crystals](#slot-limits-and-slot-crystals) |
| `glintwork.limit.<n>` | Raises the most enchantments an item holds for this player above `enchanting.limit` |
| `glintwork.player.shop.<button>` | Shows that button of the shop and lets a player buy from it. The buttons are `lost-books`, `dust`, `scrolls`, `crystals` and `scrambler`. See [The shop](#the-shop) |

`glintwork.deny.<id>` counts only where it is set for the player, so an operator with no such node is not denied.
A permission plugin that resolves wildcards can set it without naming it. LuckPerms does: a group with `*` or
`glintwork.*` sets every `glintwork.deny.<id>`, and its players get nothing from any enchantment. To keep the
wildcard, also give that group `glintwork.deny.*` set to false, for example
`/lp group admin permission set glintwork.deny.* false`. LuckPerms lets the more specific node win, so
`glintwork.deny.<id>` set to true still denies that one enchantment. Another permission plugin may resolve
wildcards the same way: `/glintwork inspect <player>` shows each enchantment a deny permission stops as denied by
permission.

`glintwork.bypass.aura` and `glintwork.bypass.wings` also count only where they are set, so an operator is reached
by an aura and loses Wings' flight to an enemy, while a LuckPerms group with `*` or `glintwork.*` has both. To keep
the wildcard without them, also give that group `glintwork.bypass.aura` and `glintwork.bypass.wings` set to false.

## Enchantment books

A book holds an enchantment, a level, a success percent and a destroy percent. A player picks it up and clicks it
on a single item in an inventory. The success percent is the chance that the enchantment goes on the item. A book
that does not succeed fails, and its destroy percent is the chance that the fail destroys the item; any other fail
uses up the book without destroying the item. CrazyEnchantments rolls them in the same order. A book with 90
success and 10 destroy adds its enchantment on 90 of 100 uses, destroys the item on 1 and fails without destroying
it on 9. Its lore reads "90% success" and "10% destroy if it fails". While `books.fail-takes-slot` is on (the
default), a book for a new enchantment that fails without destroying also takes one place of the item.

| What happens | What the player gets |
| --- | --- |
| The book succeeds | The enchantment at the level of the book, or that level on an item that holds it lower. The book is used up |
| A fail that does not destroy, of a book for a new enchantment, with `books.fail-takes-slot` on (the default) | The book is used up and the item loses one place for an enchantment. The chat line says so and how many places are free |
| Any other fail that does not destroy, such as a failed raise | The book is used up and the item keeps everything |
| A fail that destroys, on an item with a white scroll | The protection is used up and the item stays as it was. The chat line says whether the book would have destroyed the item or taken the enchantment it raises |
| A fail that destroys a raise, with `books.upgrade-destroy: enchantment` (the default) | The item stays without that enchantment |
| A fail that destroys otherwise | The item is gone |
| A stack of books or items, creative mode while `books.creative` is off, or a book the rules refuse: a conflict, no free place, a level not above the one the item holds, a raise while `books.upgrade` is off, a level above the highest, or a missing `glintwork.enchant.<id>` while `enchanting.require-permission` is on | A chat line saying why. Nothing is used up |

A book of 100 success never fails, so its destroy percent never counts: destroy dust is not used on it, and the
blacksmith leaves it out when it merges such a book with one that can fail. While `books.fail-takes-slot` is on,
the category buttons of the shop say that a book that fails without destroying takes a place. The `books` section
of `config.yml` sets `upgrade`, `upgrade-destroy`, `fail-takes-slot` and `creative`, and `/glintwork reload` applies
it. A slot crystal gives a lost place back; see [Slot limits and slot crystals](#slot-limits-and-slot-crystals).

## The shop

A player opens the shop with `/glintwork` (or `/gw`). With `shop.enchanting-table: true` in `config.yml`, a right
click on an enchanting table opens it too, in place of the table; a sneaking player still gets the table. The
setting is off by default and `/glintwork reload` applies it. Both ways need `glintwork.player.shop`, which
every player has unless you take it away. While Glintwork stands by, the shop does not open.

The menu shows one button for each category. A click buys one book: a random enabled enchantment of that
category, with a level, a success percent and a destroy percent drawn from the ranges of the category. Every
enchantment of the category is as likely as the others, and the level never goes above the highest level of the
enchantment.

Three files shape the shop:

- **`categories.yml`** sets what a category costs, the currency, and the success, destroy and level ranges.
  The button shows these numbers by itself, so they are written in one place only.
- **`menus/shop.yml`** sets the number of rows, the filler item, and the slot and the item of each button.
  Slots count from 0 at the top left, 9 to a row. A category with no entry there is not sold in the menu. The
  file holds no names and no lore; a `name`, `lore` or `title` key in it is reported as a mistake.
- **`lang/en.yml`** holds every text of the menu under `gui.shop`: the title, the name and lore of a category
  button, the lore it shows while `books.fail-takes-slot` is on, and the name and lore of a category that is not
  for sale. The chat messages are under `shop` and `exchange`.

`/glintwork reload` applies all three, and `/glintwork validate` checks the first two. A `menus/shop.yml` with a mistake
is not applied, the console names the key and a fix, and the shop keeps its last layout. A category you add to
`categories.yml` gets its button after a restart; until then the console says so at each reload.

`menus/shop.yml` also places buttons for lost books, dust, scrolls, crystals, the scrambler, the blacksmith, the
tinkerer and the info menu. The blacksmith button opens the blacksmith and shows only for a player with
`glintwork.player.blacksmith`. The tinkerer button opens the tinkerer and shows only for a player with
`glintwork.player.tinkerer`. The info button opens the enchantment info and shows only for a player with
`glintwork.player.info`, and its Back button returns to the shop. The names and lore of these buttons are under
`gui.shop.blacksmith`, `gui.shop.tinkerer` and `gui.shop.info` in `lang/en.yml`.

The lost books, dust, scrolls and crystals buttons each open a page that lists what the shop sells of that kind,
one item at a time, with its price under it: a lost book of each category, success dust, destroy dust and mystery
dust, the white, black and transmog scrolls, and the slot and protection crystals. A click on an item buys one,
exactly as a book is bought. The scrambler button has no page: a click buys one scrambler at once, and its lore
shows the price. A button that buys ends its lore with a green "Click to buy" line under its price, and a button
that opens a page or a menu ends with a yellow "Click to open." line.
Each of these five buttons needs `glintwork.player.shop.<button>` (`lost-books`, `dust`, `scrolls`, `crystals`
or `scrambler`), which every player has; without it the slot shows the filler and a click does nothing. A page
has a Back button to the shop, and pages of its own when it holds more than seven items.

The prices of these items are in two places:

- **`config.yml`**, under `shop.items`, holds one entry for each item: `enabled`, `cost` and `currency`
  (`xp_levels`, `xp_points` or `money`), and for dust the `percent` of the dust the shop sells. An item with
  `enabled: false` is left out of its page; a button whose items are all switched off shows the filler. A wrong
  value is reported as a mistake, an item the shop does not sell is left out with a warning that names the
  closest one when there is one, and an item priced in `money` while `economy.provider` is `none` gets a warning.
  A `lost-book` entry here sets no price and gets a warning that points to `categories.yml`.
- **`categories.yml`** gives each category an optional `lost-book` key with `enabled`, `cost` and `currency`. A
  key left out takes the value of the book of the category, so a lost book costs what its book costs unless you
  say otherwise.

The item a page shows is the item the player gets, with its price added to the lore. The texts of the pages are
under `gui.shop-items` in `lang/en.yml`, and the names and lore of the buttons are under `gui.shop`. A category you
add at a reload gets its lost book on the lost books page at once, while its book button needs a restart.

What a player sees after a click:

| What happened | What the player sees |
| --- | --- |
| The book is bought | A chat line with the enchantment, its level, the price, and the success and destroy percents. The book is in the inventory |
| The inventory is full | "Your inventory has no room." Nothing is taken. This is checked before the payment |
| The balance is too low | The price that is needed. Nothing is taken |
| The category is priced in `money` and no economy is installed | That the currency cannot be used right now. Nothing is taken |
| The economy declines the payment | That the payment did not go through, with the reason the economy gave. Nothing is taken |
| The book cannot be given after the payment | That the exchange could not be finished. The price is refunded |
| The economy plugin throws an error during the payment | A reference to give an admin. Nothing is given |
| The book cannot be given and the refund fails too | A reference to give an admin |
| No enchantment of the category is enabled | The button shows the item named by `unavailable` in `menus/shop.yml` and says it is not for sale. A click does nothing. A category emptied by a reload while the menu is open answers "no book for sale" and takes nothing |
| The category was changed by a reload after the menu drew its button | That the category changed, and to look at the price and click again. Nothing is taken. `/glintwork reload` redraws every open shop, so this takes a click in the same moment as the reload |
| A second click while a purchase is still being paid | Nothing. One purchase runs at a time for each player, so a double click buys one book |
| An item other than a book is bought | A chat line that names the item and the price. The item is in the inventory |
| An item was switched off by a reload after the page drew it | That the item is no longer for sale. Nothing is taken |
| The lost book of a category with no enabled enchantment | The page shows the item named by `unavailable` in `menus/shop.yml` and says it is not for sale. A click does nothing. A category emptied by a reload while the page is open answers that the lost book is not for sale and takes nothing |
| The price of an item was changed by a reload after the page drew it | That the price changed, and to look at it and click again. Nothing is taken. `/glintwork reload` redraws every open page, and a click in the moment right after the redraw does nothing |

A category with `cost: 0` gives its book for free, and an item or lost book with `cost: 0` is free too. A player in
creative mode pays like everyone else. A player who leaves the server before the result arrives gets no chat line; the
two rows that give a reference (the economy error during the payment, and the book that cannot be given with a refund
that fails too) are also kept in `/glintwork transactions`.

## Lost books

A lost book is a book item that names a category of `categories.yml`. A player holds it in the main hand or the
off hand and right-clicks. It becomes one random enabled enchantment book of that category, with a level, a
success percent and a destroy percent drawn from the ranges of the category, exactly as a book bought in the shop.
Opening costs nothing and needs no permission.

Give lost books with `/glintwork lostbook <category> [amount] [player]`, up to 64 at a time. The shop sells
them too, on its lost books page; see [The shop](#the-shop). The name and the lore of the item and every message
are in `lang/en.yml` under `lost-book`.

| What happens | What the player gets |
| --- | --- |
| One lost book is held | The book takes its place in the same slot. This works with a full inventory |
| A stack of lost books is held | One lost book leaves the stack and the book goes to a free slot |
| A stack is held and the inventory is full | A chat line asking to free one slot. Nothing is taken |
| The category is not in `categories.yml` | A chat line naming the category. Nothing is taken |
| No enchantment of the category is enabled | A chat line saying so. Nothing is taken |
| A second click while the first is still running | Nothing. One lost book opens at a time for each player |

A right click on a block that answers a click, such as a chest, a door or a crafting table, uses the block and
leaves the lost book closed. The server counts a few blocks that do nothing among them, such as a fence or a pumpkin. Sneak
while clicking, or click the air or another block, to open the lost book. A
lost book cannot be placed, thrown or used up in an anvil, a grindstone, a crafting grid or any other station.

Two settings in the `lost-books` section of `config.yml` shape the moment a lost book opens, and
`/glintwork reload` applies both:

| Key | Default | Does |
| --- | --- | --- |
| `sound` | `true` | Plays a sound to the player |
| `firework` | `false` | Sets off a firework above the player, in the color of the category. It hurts no one |

A lost book made by CrazyEnchantments opens the same way when Glintwork has a category with its name. A lost
book made by Glintwork is stored in Glintwork's own data only, so CrazyEnchantments does not know it. While
Glintwork stands by, a right click with a lost book does nothing in Glintwork.

## Dust

Dust changes the two rates of an enchantment book. There are four kinds:

| Kind | Item | Does |
| --- | --- | --- |
| Success dust | Glowstone dust | Raises the success percent of a book by the percent of the dust, up to 100 |
| Destroy dust | Redstone | Lowers the destroy percent of a book by the percent of the dust, down to 0 |
| Mystery dust | Blaze powder | Turns into success, destroy or failed dust on a right click |
| Failed dust | Gunpowder | Nothing. Every failed dust is the same item, so they stack |

To use success or destroy dust, a player picks it up in the inventory and clicks it on a single book in their own
inventory. One dust leaves the stack on the cursor and the book shows its new rate. The book keeps its
enchantment and level.

Give dust with `/glintwork dust <kind> [percent] [amount] [player]`, where the kind is `success`, `destroy`,
`mystery` or `failed`, the percent is 1 to 100 (10 when left out) and the amount is up to 64. For mystery dust
the percent is the highest percent of the dust it can become. Failed dust has no percent, but the command still
reads the first number as one, so `/glintwork dust failed 1 16` gives 16. The shop sells success, destroy and
mystery dust too, on its dust page; see [The shop](#the-shop). The name and the lore of each kind and every
message are in `lang/en.yml` under `dust`.

| What happens | What the player gets |
| --- | --- |
| Success dust on a book under 100% success | The new success percent. One dust is used up |
| Destroy dust on a book under 100% success and above 0% destroy | The new destroy percent. One dust is used up |
| Success dust on a book at 100% success, or destroy dust on a book at 0% destroy or at 100% success, which never fails | A chat line saying so. Nothing is taken |
| Dust on a stack of books | A chat line asking for a single book. Nothing is taken |
| Dust on a book in a chest or another inventory | A chat line asking to move the book. Nothing is taken |
| Failed or mystery dust on a book | A chat line saying why. Nothing is taken |
| Success or destroy dust on an item that is no book | A chat line, and the click swaps the two items as usual |
| Dust clicked on a book in the creative inventory | A chat line. Nothing is taken |
| A second click while the first is still running | Nothing. One exchange runs at a time for each player |

A player holds mystery dust in the main hand or the off hand and right-clicks to open it. One mystery dust alone
changes in its own slot, which works with a full inventory. A stack loses one mystery dust and the new dust goes
to a free slot. With no free slot the player is told and nothing is taken. A click on a block that answers a
click, such as a chest, uses the block. Sneak while clicking to open the dust.

The `dust.mystery` section of `config.yml` sets what a mystery dust becomes, and `/glintwork reload` applies it:

| Key | Default | Does |
| --- | --- | --- |
| `success` | `40` | The share of mystery dusts that become success dust |
| `destroy` | `40` | The share that become destroy dust |
| `failed` | `20` | The share that become failed dust |
| `lowest` | `1` | The lowest percent of the new dust. The highest is the percent of the mystery dust |

The three shares are parts of their sum, so 40, 40 and 20 are 40, 40 and 20 percent, and 1, 1 and 0 are half
success dust and half destroy dust.

Dust cannot be placed, thrown, brewed or used up in a crafting grid or any other station. Success, destroy and
mystery dust made by CrazyEnchantments work the same way with the percent they hold, and a CrazyEnchantments
mystery dust becomes a Glintwork dust. Dust made by Glintwork is stored in Glintwork's own data only, so
CrazyEnchantments does not know it. A book changed by dust keeps its CrazyEnchantments form in step where
Glintwork keeps that form for books. While Glintwork stands by, it applies no dust, and the game
cannot use up Glintwork's own dust either.

## Scrolls

A scroll changes the item it is dropped on. There are three kinds:

| Kind | Item | Does |
| --- | --- | --- |
| White scroll | Paper | Protects the item: the next book that would destroy it or take an enchantment off it uses up the protection and leaves the item as it was |
| Black scroll | Black dye | Takes one random enchantment off the item and gives it back as a book at its level |
| Transmog scroll | Amethyst shard | Puts the enchantment lines of the item in order and shows their number after its name |

To use a scroll, a player picks it up in the inventory and clicks it on a single item in their own inventory. One
scroll leaves the stack on the cursor and the item changes in its slot.

- A white scroll goes on an item that some group of `groups.yml` holds, or that has a Glintwork enchantment.
  The item shows the line `lore.white-scroll` of `lang/en.yml` while it is protected, and only that one: the
  protection line CrazyEnchantments wrote goes when Glintwork writes the item. The protection works once: the next
  book that fails and whose fail would destroy the item, or would take off the enchantment it raises, takes the
  protection and the line away instead, and the item stays as it was. A book that succeeds, or fails without
  destroying, leaves the protection in place.
- A black scroll draws one of the Glintwork enchantments of the item that are known and enabled, each as likely
  as the others, takes it off the item and gives a book of it at the level the item had. The success and destroy
  percents of the book are drawn from `scrolls.black` in `config.yml`. The book needs one free slot in the
  inventory.
- A transmog scroll writes the enchantment lines of the item again in the order of `lore.sort`, in the place
  they had, and leaves the lore of other plugins where it is. After the name of the item it shows the number of
  Glintwork enchantments, as `lore.count` of `lang/en.yml` writes it. From then on the number follows every
  change: a book, a black scroll, a grindstone or a command. When the last Glintwork enchantment goes, the
  number goes too and the item has the name it had before the first transmog scroll again (a CrazyEnchantments
  number on the item's own name is left off). A transmog scroll on an item without an enchantment that still
  shows the number takes the number off, uses one scroll and tells the player. A name that ends with a number in the form of `lore.count` already, such as an anvil
  name that kept it, a name typed with the number, or a CrazyEnchantments transmog name on the item's own name,
  shows the number once. A transmog scroll on such a name uses one scroll and makes Glintwork keep the number
  in step from then on. An anvil name without the number, or a name cleared in the anvil, stops the number:
  later changes leave that name alone until the next transmog scroll.
- A protection line of Glintwork stays on the item also when `lore.white-scroll` reads the same as the
  protection line of CrazyEnchantments. Only a line of that text outside the Glintwork lines is taken off.

| What happens | What the player gets |
| --- | --- |
| A white scroll on an item that is protected already | A chat line saying so. Nothing is taken |
| A black scroll with no free slot for the book | A chat line asking for room. Nothing is taken |
| A transmog scroll on an item that shows its lines in order and its number already | A chat line saying so. Nothing is taken |
| A transmog scroll on an item whose Glintwork lines another plugin changed | A chat line saying so. Nothing is taken |
| A scroll on a stack or in the creative inventory | A chat line saying why. Nothing is taken |
| A scroll on an item in a chest, another container or the crafting grid | The click swaps the two items as usual, with a chat line when the item has a Glintwork enchantment or is protected |
| A scroll on an enchantment book | A chat line, and the click swaps the two items as usual |
| A white scroll on an item no group holds, a black scroll on an item without a Glintwork enchantment that is known and enabled, or a transmog scroll on an item without a Glintwork enchantment and without a number after its name | A chat line, and the click swaps the two items as usual |
| A scroll on a dust, a lost book or another scroll | An ordinary click |
| A click while an exchange of the player is still running | A chat line asking to try again. Nothing is taken. One exchange runs at a time for each player |

Give scrolls with `/glintwork scroll <kind> [amount] [player]`, where the kind is `white`, `black` or `transmog`
and the amount is up to 64. The shop sells scrolls too, on its scrolls page; see [The shop](#the-shop). The name
and the lore of each kind and every message are in `lang/en.yml` under `scroll`.

The `scrolls.black` section of `config.yml` sets the book a black scroll gives, and `/glintwork reload` applies
it:

| Key | Default | Does |
| --- | --- | --- |
| `success` | `{min: 30, max: 70}` | The range the success percent of the book is drawn from, 0 to 100 |
| `destroy` | `{min: 5, max: 20}` | The range the destroy percent of the book is drawn from, 0 to 100 |

A single number instead of `min` and `max`, such as `success: 100`, is a fixed percent.

Scrolls cannot be placed, thrown, handed to an allay or used up in a crafting grid or any other station, and no
book or dust is applied to one. White, black and transmog scrolls made by CrazyEnchantments work the same way. A white scroll
sets the CrazyEnchantments protection too where Glintwork keeps the CrazyEnchantments form of items in step,
and a transmog scroll on an item CrazyEnchantments enchanted writes it as a Glintwork item. While Glintwork
stands by, it applies no scroll, and the game cannot use up Glintwork's own scrolls either.

## The scrambler

A scrambler (a sunflower) gives an enchantment book new rates. A player picks it up in the inventory and clicks
it on a single book in their own inventory. In that click one scrambler leaves the stack on the cursor and the
book gets a new success percent and a new destroy percent. It keeps its enchantment and its level. Both
percents are drawn from the ranges in `categories.yml` of the rarest category that offers the enchantment, the
category whose color the enchantment shows on items. Every number of a range is as likely as the others, so the
new rates can be better or worse than the old ones.

The book changes in its slot at the click, before anything else happens. Then a small menu opens and shows the
book with a few drawn rates, one after the other, until it lands on the rates the book now has. The menu only
shows copies: nothing can be taken out of it or put in, and closing it, leaving the server or a server stop
changes nothing, because the book in the inventory has its new rates already. CrazyEnchantments takes the book
away for the length of its animation; Glintwork never does. The menu opens only while no chest or other container
is open, and any scramblers left on the cursor go back into the inventory first (what does not fit drops at the
player's feet, as when the inventory is closed). A player who used the scrambler in the inventory part of an open
chest or another container keeps that container open and sees the chat line only, and so does a player in
creative mode.

| What happens | What the player gets |
| --- | --- |
| A scrambler on a single book in the inventory | The new rates in a chat line. One scrambler is used up |
| A scrambler on a stack of books | A chat line asking for a single book. Nothing is taken |
| A scrambler on a book whose enchantment is unknown or switched off, or that no category offers | A chat line saying so. Nothing is taken |
| A scrambler in the creative inventory | A chat line. Nothing is taken |
| A scrambler on a book in a chest, another container or the crafting grid | A chat line asking to move the book, and the click swaps the two items as usual |
| A scrambler on an item with a Glintwork enchantment or a protection in a chest, another container or the crafting grid | A chat line saying the scrambler goes on a book, and the click swaps the two items as usual. Any other item there swaps without a line |
| A scrambler on another item in the inventory that is no book | A chat line, and the click swaps the two items as usual |
| A scrambler on a dust, a lost book, a scroll, another scrambler or another CrazyEnchantments item such as a crystal | An ordinary click |
| A click while an exchange of the player is still running | A chat line asking to try again. Nothing is taken. One exchange runs at a time for each player |

Give scramblers with `/glintwork scrambler [amount] [player]`, up to 64 at a time. The shop sells them too, from
its scrambler button; see [The shop](#the-shop). The name and the lore of the item and every message are in
`lang/en.yml` under `scrambler`, and the title of the menu under `gui.scrambler`.

The `scrambler` section of `config.yml` shapes the animation, and `/glintwork reload` applies it:

| Key | Default | Does |
| --- | --- | --- |
| `animation` | `true` | Whether the menu opens after a scrambler is used. Off, the chat line is all the player sees |
| `animation-ticks` | `30` | How long the animation runs, in ticks, 2 to 200. 20 ticks are one second |

A scrambler made by CrazyEnchantments works the same way, also on a book made by CrazyEnchantments. Such a book
keeps its CrazyEnchantments form in step with the new rates where Glintwork keeps that form for books. A
scrambler cannot be placed, thrown or used up in a crafting grid or any other station, and no book, dust or
scroll is applied to one. A scrambler made by Glintwork is stored in Glintwork's own data only, so
CrazyEnchantments does not know it. While Glintwork stands by, it applies no scrambler and the menu
does not open; the game cannot use up Glintwork's own scramblers either.

## The tinkerer

The tinkerer buys enchantment books and enchanted items. A player opens it with `/glintwork tinkerer` or the
tinkerer button of the shop; both need `glintwork.player.tinkerer`, which every player has. A player without it
does not see the button. While Glintwork stands by, it does not open.

The menu sits above the player's own inventory. A click on a stack there picks it, and a second click lets it go;
the stack never moves. The menu shows a copy of each pick with what it pays, the total in each reward, a sell
button and a close button. A click on a copy in the menu lets that pick go. Nothing is taken until the player
clicks sell, so closing the menu, leaving the server or stopping the server before then changes nothing. A whole
stack is sold: a stack of three books pays three times. The menu shows only picks whose slot still holds the
stack that was picked, priced by the rates in effect: after a sale, or one whose stacks stay taken, the picks
leave the menu and only a click picks again, and after a refusal or a declined payout every pick stays picked.

These cannot be picked, and the player is told why: a lost book, dust, a scroll, a scrambler, a slot crystal, a
protection crystal, a bottle of experience or another CrazyEnchantments item; an item that holds data of a newer
Glintwork; an item without an enchantment; and an item that pays nothing. The protection of a white scroll or of a
protection crystal does not stop a sale: the copy of a protected pick in the menu shows its protection line, and
the protection goes with the item. A payout the economy declines puts the item back with its protection.

A click on sell is one exchange. Every picked slot must still hold the stack it held when it was picked, and the
bottle and the dust must fit once the picks are taken out; otherwise nothing is taken and the player is told why.
Then the picks are taken, the bottle and the dust are given and the currency is paid last.

| What happens | What the player gets |
| --- | --- |
| The sale goes through | A chat line for each reward. The picks are gone and leave the menu |
| A picked slot changed after it was picked | That an item moved. Nothing is taken |
| The bottle and the dust do not fit | That the inventory has no room. Nothing is taken and the picks stay |
| The economy declines the payout | That the payout did not go through, with the reason. Every stack is back in its own slot, or in a free slot when that slot was filled in the meantime, and exactly the bottle and the dust that were given are taken back |
| The economy declines the payout and the goods cannot all be taken back (the bottle or the dust moved, or no free slot for a stack whose slot was filled) | A reference to give an admin. Nothing is taken back, and the sale is listed in `/glintwork transactions` |
| The economy plugin throws an error during the payout | A reference to give an admin. The picks stay taken, and the sale is listed in `/glintwork transactions` with each stack's enchantments and levels, book rates, custom name and bottle points |
| `tinkerer.yml` was reloaded after the picks were priced | That the rates changed. The menu already shows the new payout, and nothing is taken until the next click on sell |
| A click on sell while another exchange of the player is running | A chat line asking to try again. Nothing is taken |

`tinkerer.yml` sets the payout, and `/glintwork reload` applies it:

```yaml
currency: money
mystery-dust-percent: 30
books:
  reward: xp-bottle
  base: 25
  per-level: 25
  enchantments: {}
items:
  reward: xp-bottle
  base: 0
  per-level: 10
  enchantments:
    minecraft:mending: 40
    minecraft:binding_curse: 0
    minecraft:vanishing_curse: 0
```

A stack pays `base` plus, for each enchantment, its level times its amount, all times the size of the stack. The
amount of an enchantment is its entry under `enchantments`, by Glintwork id such as `viper` or vanilla key such as
`minecraft:sharpness`, and `per-level` for any enchantment not listed there. A book pays by `books`, any other item
by `items`; a vanilla enchanted book counts as an item. A key under `enchantments` that is neither a Glintwork
enchantment nor an enchantment of the server matches nothing; the console names it on start and reload, and so
does `/glintwork validate`. A vanilla name without its namespace, such as `sharpness`, is named with the fix
`minecraft:sharpness`. `reward` is one of:

| Reward | What the player gets |
| --- | --- |
| `xp-bottle` | One bottle of experience that holds the total in experience points |
| `mystery-dust` | That many mystery dust of `mystery-dust-percent`, in stacks of 64. Books only |
| `currency` | The total in the currency named by `currency`: `money`, `xp_levels` or `xp_points` |

Every amount is a whole number from 0 to 1,000,000,000. A negative amount, an unknown reward or a number where a
group belongs is a mistake that the console names with its key and a fix, and `/glintwork validate` lists. One
sale pays at most one bottle of 1,000,000,000 points, 2,304 dust (a full inventory), 2,147,483,647 levels in
`xp_levels` and 2,147,604,551 points in `xp_points`. A pick that would take a total past one of these is not
picked, and the player is told why.

A bottle of experience holds a number of experience points. A right click with it in the main hand or the off hand
drinks one bottle of the stack and gives its points. Bottles of the same amount stack. Give them with
`/glintwork xpbottle <amount> [count] [player]`. A tinkerer bottle made by CrazyEnchantments is read and drunk the
same way. While Glintwork stands by, a bottle is not drunk, and one in Glintwork's own format is not thrown
either. Every text is in `lang/en.yml` under `tinkerer`, `xp-bottle` and `gui.tinkerer`.

## Enchantment info

Players look up what the enchantments do in three ways:

- **`/glintwork info`** opens a menu of the item groups, with the number of enabled enchantments of each. A click
  on a group shows its enchantments, a page at a time. The item of an enchantment shows its name, what it does, its
  levels, the item groups it goes on, the categories that offer it, the enchantments it cannot share an item with
  and, for each trigger, its chance at every level. An enchantment with no trigger, or one that also gives
  something for as long as its item is worn or held, through `passive` or an `interval` trigger without a chance,
  says it always acts while its item is worn or held. A chance shows at most two decimals. Long lines are cut to
  fit the item. The Search button asks for a part of a name, in an anvil for Java players and in chat for Bedrock
  players through Floodgate or Geyser, and shows every enchantment whose name in the player's language or whose id
  holds it, in any case. The question ends after 30 seconds, with `cancel`, or when the player leaves. The shop has
  a button that opens the same menu.
- **`/glintwork info <enchantment>`** prints the same details in chat. The id completes with Tab. An unknown id
  or a switched off enchantment gets a line that says so.
- **`/glintwork list [page]`** prints the enabled enchantments, ten to a page, sorted by name. Hovering a name
  shows its details, a click on it runs `/glintwork info` for it, and a click on the last line opens the next page.
  For a player without `glintwork.player.info`, a name shows its details but a click runs nothing.

Every number comes from the enchantment files in effect, so `/glintwork reload` shows the new ones the next time a
page is drawn. An enchantment with `enabled: false` is not shown. An enchantment appears once under each item group
its file names and once under each group those include in `groups.yml`, since it goes on their items too: one for
`armor` is also under Helmets, Chestplates, Leggings and Boots. A group with no enabled enchantment is left out.

A right click with an enchantment book in the hand, a Glintwork book or a CrazyEnchantments one, tells the player
in chat what the enchantment does, at most once a second. For a book whose enchantment no file defines or whose
file has `enabled: false`, the line says so instead. The click changes nothing else: the book is not used,
a block that answers a click (a chest, a door, a lectern) still gets it unless the player sneaks, and lost books,
dust, scrolls and vanilla books are not affected. It needs `glintwork.player.info`, and while Glintwork stands by
it says nothing. The menu, `/glintwork info` and `/glintwork list` only read, so they keep working while
Glintwork stands by.

| Key in `config.yml` | Default | Does |
| --- | --- | --- |
| `info.book-right-click` | `true` | Whether a right click with a book shows its description |

`menus/info.yml` places the menu: the rows, the filler, the item of an enchantment and of a group without its own,
the item of each group under `groups`, the slots of the list, the item and slot shown when nothing matches, and
the Back, page, Search and Close buttons. It holds no text. The titles and every text are in `lang/en.yml` under
`gui.info`, `gui.footer` and `gui.prompt` for the menu, `info` for the details and the list, and `group` for the
names of the item groups. `/glintwork reload` applies both files, and `/glintwork validate` checks `menus/info.yml`.
At a reload, a `menus/info.yml` with a mistake is not applied and the menu keeps its last layout. When the server
starts, a mistake in it disables Glintwork until it is fixed, as one in `menus/shop.yml` does.
A group under `groups` that `groups.yml` does not have is reported and not used.

## Slot limits and slot crystals

Each item holds a limited number of enchantments. Three numbers make the limit:

| Number | Where it comes from | Default |
| --- | --- | --- |
| Base | The places every item has: `enchanting.base-limit`, or the highest `glintwork.base-limit.<n>` the player has when that is higher | 8 |
| Item value | Stored on the item: one up for each slot crystal, one down for each fail of a book for a new enchantment that did not destroy, while `books.fail-takes-slot` is on | 0 |
| Maximum | The most an item ever holds: `enchanting.limit`, or the highest `glintwork.limit.<n>` the player has when that is higher, and at least the base | 10 |

The limit is the base plus the item value, but never more than the maximum and never below 0. With the defaults
a fresh item holds 8 enchantments, two slot crystals raise that to 10, and a third is refused. Raising the level
of an enchantment the item has needs no free place, and `enchanting.count-vanilla` makes vanilla enchantments
take places too. Books, `/glintwork add`, `/glintwork give`, slot crystals and the blacksmith all ask the same
rules.

A permission only raises a number, never lowers it: give a VIP group `glintwork.base-limit.10` and
`glintwork.limit.15`, and their items start at 10 and reach 15 with crystals, while `glintwork.limit.5` under the
defaults changes nothing. A base above the maximum lifts the maximum to the base: `glintwork.base-limit.12` alone
gives 12 places, and slot crystals then add none until a `glintwork.limit.<n>` above 12 raises the maximum. Only
permissions a player has with the value true count. Where a player has several, the highest number wins. A number
is read from 0 to 1000, written in digits; anything else, such as `glintwork.limit.ten`, is ignored. The numbers
count for the player who applies the book or the crystal, or who combines at the blacksmith, so an item handed to
another player follows that player's numbers. Slot crystals used beyond a player's maximum give a player with a
lower maximum nothing. `/glintwork add` and `/glintwork give` use the numbers of the player whose item it is, while
the bypass and enchantment permissions are those of the sender.

Before this version `enchanting.limit` was the one limit, and slot values added to it. A `config.yml` without
`enchanting.base-limit` takes `enchanting.limit` as the base, so every item keeps its places, and on each load
and reload the console warns that `enchanting.base-limit` is missing, which number it uses, and that slot crystals
add no place until `enchanting.base-limit` is set below `enchanting.limit`. Places an imported item had above the
maximum no longer count. A base above the maximum in `config.yml` is a console warning too: the maximum becomes
the base, an item without lost places has that many, and a slot crystal only gives back places failed books took.

A slot crystal (prismarine crystals) gives one item one more place. A player picks it up in the inventory and
clicks it on a single item in their own inventory: one crystal leaves the stack on the cursor and the item keeps
everything it has, with an item value one higher. On an item that lost places to failed books, the crystal gives
one of them back first.

| What happens | What the player gets |
| --- | --- |
| A slot crystal on a single item that can hold enchantments | The new limit and the maximum in a chat line. One crystal is used up |
| A slot crystal on an item that lost more places than its base, so it still has none afterwards | A chat line with how many more crystals give it its first place. One crystal is used up and the item value goes up |
| A slot crystal on an item whose limit is at the maximum | A chat line with the limit and the maximum. Nothing is taken |
| A slot crystal on an item no item group holds, such as a dirt block | A chat line saying the crystal goes on an item that can hold enchantments, and the click swaps the two items as usual |
| A slot crystal on a book | A chat line, and the click swaps the two items as usual |
| A slot crystal on a stack, in the creative inventory, or on an item of a newer Glintwork | A chat line. Nothing is taken |
| A slot crystal on an item with an enchantment, a protection or an item value in a chest, another container or the crafting grid | A chat line asking to move the item, and the click swaps the two items as usual. Any other item there swaps without a line |
| A slot crystal on a dust, a lost book, a scroll, a scrambler, another slot crystal, a protection crystal, a bottle of experience or another CrazyEnchantments item | An ordinary click |
| A click while an exchange of the player is still running | A chat line asking to try again. Nothing is taken |

`/glintwork limit` shows the numbers for the item in your main hand: the base, the item value, the maximum, the
limit, how many places are used and how many are free, and for the base and the maximum the config key or the
permission that set it, or that the base lifted the maximum. `/glintwork limit <player>` shows them for another
player's held item and that player's permissions. An item with data of a newer Glintwork shows a line saying so
in place of the numbers.

Give slot crystals with `/glintwork slotcrystal [amount] [player]`, up to 64 at a time. The shop sells them too, on its
crystals page; see [The shop](#the-shop). Their name, lore and messages are in `lang/en.yml` under `slot-crystal`, and
the lines of `/glintwork limit` under `command.limit`. A slot crystal cannot be placed, thrown or used up in any
station, and no book, dust or scroll is applied to one. A slot crystal made by CrazyEnchantments works the same way. An
item from CrazyEnchantments keeps the slots it lost or gained there. Lost slots stay in step in the CrazyEnchantments
form where Glintwork keeps that form; added slots are stored by Glintwork only, since CrazyEnchantments 2.8 and newer
cannot hold them. While Glintwork stands by, it applies no slot crystal, and the game cannot use up Glintwork's own slot
crystals either.

## Protection crystals

A protection crystal (an echo shard) keeps one item with its player through a death. A player picks it up
in the inventory and clicks it on a single item in their own inventory: an item that some group of `groups.yml`
holds, or that has a Glintwork enchantment, as for a white scroll. One crystal leaves the stack on the cursor and
the item is protected in its slot. It shows the line `lore.protection-crystal` of `lang/en.yml` ("Kept on
death"), which is a different line and a different protection from the white scroll line ("Protected from one
destroy"). An item can hold both.

When the player dies, every protected item that would drop stays in the inventory instead, and the player has it
again after respawning. A protected item on the cursor, or in the crafting grid of the inventory or of an open
crafting table, is kept too when the main inventory (the 36 slots without armor and off hand) has a free slot for it
after the death. One that finds no free slot drops like an unprotected item and keeps its protection. The
protection is stored on the item alone and the server saves the kept items with the player, so a server restart
between the death and the respawn loses nothing.

| What happens | What the player gets |
| --- | --- |
| A crystal on a single item in the inventory | A chat line. One crystal is used up and the item is protected |
| A crystal whose success chance fails | A chat line saying it failed. One crystal is used up and the item stays as it was |
| A crystal on an item a crystal protects already | A chat line saying so. Nothing is taken |
| A crystal on a stack, or in the creative inventory | A chat line saying why. Nothing is taken |
| A crystal on an item in a chest, another container or the crafting grid | The click swaps the two items as usual, with a chat line when the item has a Glintwork enchantment or is protected |
| A crystal on an enchantment book, or on an item no group holds and without a Glintwork enchantment | A chat line, and the click swaps the two items as usual |
| A crystal on a dust, a lost book, a scroll, a scrambler, another protection crystal, a slot crystal, a bottle of experience or another CrazyEnchantments item | An ordinary click |
| A click while an exchange of the player is still running | A chat line asking to try again. Nothing is taken |

Give crystals with `/glintwork protectioncrystal [amount] [player]`, up to 64 at a time. The shop sells them too,
on its crystals page; see [The shop](#the-shop). The name and the lore of the item and every message are in
`lang/en.yml` under `protection-crystal`.

The `protection-crystals` section of `config.yml` sets the rules, and `/glintwork reload` applies it:

| Key | Default | Does |
| --- | --- | --- |
| `success` | `100` | The percent chance, 0 to 100, that a crystal protects the item. A crystal that fails is used up |
| `lose-protection-on-death` | `true` | Whether a kept item loses its protection (and its line) once the death is final, so one crystal saves an item once. Off, the item stays protected for every death |

For server owners:

- **keepInventory and cancelled deaths.** When keepInventory is on (the game rule, or a plugin that turns it
  on for that death at any priority), the whole inventory stays: no item is moved, nothing is duplicated, and no
  protection is used up. A death another plugin cancels uses up no protection either. A protection is used up
  at the `MONITOR` priority, once the death stands.
- **Other plugins.** Glintwork moves the protected items out of the drops at the `HIGH` priority of the death
  event. A graves or death chest plugin that collects drops at `HIGHEST` or `MONITOR` gets everything except
  the protected items, which stay with the player. A plugin that takes the drops at a lower priority than
  `HIGH` takes the protected items too. A graves or death chest plugin must collect from the drops of the
  event: one that copies the whole inventory and clears it gets a second copy of each protected item, because
  the server gives the kept items back as well.
- **Containers are not looked into.** A shulker box or bundle with protected items inside drops as usual,
  together with what it holds.
- **What is not kept.** A protected item in the input slots of another menu, such as an anvil, a grindstone or
  a smithing table, drops as usual. With keepInventory on, an item on the cursor or in a crafting grid drops as
  the game drops it. An item in the inventory that the server leaves out of the drops, such as one with curse of
  vanishing, is not kept.

A protection crystal made by CrazyEnchantments works the same way, and an item that CrazyEnchantments protected
is kept on death. Where Glintwork keeps the CrazyEnchantments form of items in step, a crystal sets the
CrazyEnchantments protection too and a death that uses it up removes it, and the protection line
CrazyEnchantments wrote is replaced by Glintwork's. Crystals cannot be placed, thrown, handed to an allay or used
up in a crafting grid or any other station, and no book, dust or scroll is applied to one. While Glintwork stands
by, it applies no protection crystal and keeps no item on death, and the game cannot use up Glintwork's own
protection crystals either.

## The blacksmith

The blacksmith combines two books, or two items, into one. A player opens it with `/glintwork blacksmith` or the
blacksmith button of the shop; both need `glintwork.player.blacksmith`, which every player has unless you take it
away. A player without it does not see the button, and a confirm without it says so and takes nothing. While
Glintwork stands by, it does not open.

The menu sits above the player's own inventory. A click on an item there selects it, and a second click on it
unselects it. A click never moves the item: everything stays in the inventory until the confirm. The first
selected item is the one that changes, and the second is used up; a click on a third item takes the place of the
second. A click on a stack of two or more equal books while nothing is selected selects it as a pair: two books of
that stack are both items, and a second click on it unselects it. The menu shows copies of both, a copy of the
result, each change with its price, each enchantment that is left out with the reason, what the second item takes
with it, and the total price. Confirm combines, and cancel closes the menu.

| What is selected | What the blacksmith makes |
| --- | --- |
| Two books of one enchantment at one level | One book of the next level, with the lower success of the two and the higher destroy percent of those that can fail (a book of 100% success never fails, so its destroy percent is left out) |
| A stack of two or more equal books, clicked while nothing is selected | One book of the next level made of two books of the stack. A stack of exactly two becomes the new book in its slot; from a larger stack two books are taken and the new book goes to a free slot, and without room nothing is taken |
| Two items of one kind, such as two diamond swords | The first item gets each enchantment of the second: at the higher of the two levels, or at the next level when both hold it at the same level |
| A book and an item, two items of different kinds, books of different enchantments or levels | Nothing. The menu says why |
| Any other stack, a lost book, dust, a scroll, a scrambler, a slot crystal, a protection crystal, a bottle of experience or another CrazyEnchantments item | Nothing. The menu says why, and for a stack to split it |

Every enchantment that would go on the first item is checked against the enchanting rules of `config.yml`, the
same rules books follow: the item kinds of the enchantment, conflicts in both directions, the highest level, the
limit of enchantments on the item for the player who combines (the base, the item value of the first item and the
maximum, with the player's `glintwork.base-limit.<n>` and `glintwork.limit.<n>`, see
[Slot limits and slot crystals](#slot-limits-and-slot-crystals)) and, when `enchanting.require-permission` is on,
the permission of the player.
An enchantment that a rule refuses is listed with the reason and left out; the rest still combine. A level on the
second item above the highest level of its enchantment counts as the highest level. With `books.upgrade: false`,
an enchantment the first item already holds does not rise and is listed with the reason, as for books. Two items of
which nothing is left refuse as a whole, and so do two books at the highest level of their enchantment.
There is no bypass at the blacksmith.

The first item keeps everything else it has: its name, its vanilla enchantments, its durability, its item value and
its protections (white scroll and protection crystal). The vanilla enchantments of the second item are not moved.
The second item is gone after the confirm, with everything on it. Before the confirm, one line of the menu names
what goes with it besides the enchantments that move: its vanilla enchantments, its white scroll, its protection
crystal, its item value and its name.

The `blacksmith` section of `config.yml` sets the price, and `/glintwork reload` applies it:

| Key | Default | Does |
| --- | --- | --- |
| `currency` | `xp_levels` | The currency of the price: `xp_levels`, `xp_points` or `money` |
| `cost.level` | `2` | The price of each level an enchantment rises, also for two books that make one of the next level |
| `cost.enchantment` | `5` | The price of each enchantment the first item gains. `cost.level` is added for each level above I, so gaining an enchantment at level III costs `cost.enchantment` plus twice `cost.level` |

The price of a combination is the sum of the prices of its changes, from 0 to 1000000 each. A combination that costs
0 is free.

What a player sees after the confirm:

| What happened | What the player gets |
| --- | --- |
| The items combine | A chat line with the price, and the sound of an anvil. The result is in the slot of the first item (for two books of a larger stack, in a free slot) and the second is gone |
| A selected item moved or changed after it was selected | A chat line saying so. Nothing is taken, and the selection is cleared unless the player selected other items since the confirm |
| The rules or the prices changed after the menu showed the result | A chat line asking to look again. The menu shows the new result. Nothing is taken |
| The balance is too low | The price that is needed. Nothing is taken |
| A pair from a larger stack and no free slot for the new book | That the inventory has no room. Nothing is taken |
| The result cannot be put in place after the payment | That the exchange could not be finished. The price is refunded and both items stay |
| The economy plugin throws an error during the payment | A reference to give an admin, kept in `/glintwork transactions`. Nothing changes on the items |
| A second click on confirm while the first is still running | A chat line asking to try again. One exchange runs at a time for each player, so a double click combines once |

Closing the menu, leaving the server or a server stop before the confirm changes nothing: the menu holds no item
of the player, only the slots and copies of what they held. Books and items made by CrazyEnchantments work too, and
keep their CrazyEnchantments form in step where Glintwork keeps that form. The texts of the menu are in
`lang/en.yml` under `gui.blacksmith`, and the chat lines under `blacksmith` and `exchange`.

## Money, XP and the review list

A price is paid in a currency, and a file names a currency by its id, never by the text players see:

| Id | What is taken |
| --- | --- |
| `xp_levels` | Experience levels. The bar keeps its fill, as it does at an enchanting table |
| `xp_points` | Experience points, counted exactly as the game counts them |
| `money` | The balance with your economy plugin |

`economy.provider` in `config.yml` picks the economy behind `money`: `vault` (Vault or VaultUnlocked, also
when the economy registers after Glintwork), `playerpoints`, `coinsengine` (the plugin named ExcellentEconomy,
with the currency id in `economy.currency`) or `none`. It is read when the server starts. Glintwork stores no
balances. The names players see for the three currencies are under `exchange.currency` in `lang/en.yml`.

The shop and the blacksmith charge a price. Every exchange ends in one of six ways:

- **Success.** The price is taken and the player has the goods.
- **Refused.** A check said no before anything was touched: too little balance, no room in the inventory, an
  item that moved, no economy installed, or Glintwork standing by. The player is told why.
- **Payment failed.** The economy declined. Nothing is taken and nothing is given.
- **Reverted.** The price was taken but the goods could not be given, for example because another plugin filled
  the inventory during the payment. The price is refunded and items go back to the slots they came from.
- **Payment unknown.** The economy plugin threw an error during the payment, so nobody knows whether it charged.
  Nothing is given, nothing is refunded and nothing is tried again. The player gets a reference.
- **Needs review.** The goods could not be given and the refund failed too. The player gets a reference.

A payout, such as the money of a tinkerer sale or the points of a bottle of experience, runs the other way: the
goods change hands first and the currency is paid last. A payout the currency declines takes the goods back, and
is listed for an admin when it cannot; one whose result is unknown keeps them where they are and is listed like a
payment whose result is unknown. A payout that a server stop interrupts before the currency is paid is listed
for an admin as well. Its amount shows as `payout <amount>` in the list.

The last two need you. Each one warns in the console, adds a line to `plugins/Glintwork/transactions.log`
(player, time, currency, amount, items and the error) and stays in `/glintwork transactions` until you run
`/glintwork transactions resolve <reference>`. Glintwork does not correct the balance for you: look at the entry,
set things right with your economy plugin, then mark it resolved. The list survives a restart.

Two things are not covered. A server crash in the middle of an exchange is not recovered, because the economy
and the player data are saved separately. And an economy that reports success without charging cannot be
detected.

## Write an enchantment

An enchantment is one file in `plugins/Glintwork/enchantments`. The file name is its id, in lower case. This is
the whole of `viper.yml`:

```yaml
# A hit may poison the victim for 5 seconds.
config-version: 1
max-level: 3
groups: [sword]
categories: [common, rare, legendary]
triggers:
  - trigger: melee_hit
    chance: {base: 10, per-level: 5}
    effects:
      - {type: potion, potion: poison, duration: 5s, level: {base: 2, per-level: 1}}
```

- `groups` names the item sets of `groups.yml` the enchantment fits, and `categories` the tiers of
  `categories.yml` it belongs to.
- `triggers` says what happens on an event. Each has a `chance`, an optional `cooldown`, optional `conditions`
  that must all hold, and `effects` that run in order, except that on the triggers of
  [When effects run](#when-effects-run) the effects that change the event run first.
- `projectile_launch`, `projectile_hit` and `projectile_friend` also take `per`, which says how often the
  projectiles of one shot may start the enchantment. The three arrows of Multishot are one shot, led by the middle
  arrow. `hit`, the default on `projectile_hit` and `projectile_friend`, lets every hit or friend reached start it.
  `projectile`, the default on `projectile_launch`, lets each projectile start it once. `shot` lets only the
  projectile the shot began with start it, once, so the side arrows never do. Under `projectile` and `shot` the turn
  is taken once the conditions hold, before the cooldown and the chance, so a projectile whose roll failed does not
  roll again. `/glintwork explain` shows an attempt that `per` refused as `once`. A shot, a hit or a landing that a
  plugin cancels gives its turn back. Whatever `per` says, the projectiles of one shot reach each friend once. See
  [Once per shot](#once-per-shot) for what the shipped files use.
- `interval` has no event: it fires once a second for a player who wears or holds the item in a slot where it
  counts. See [Checked each second](#checked-each-second).
- Damage, a break or a launch that an enchantment causes starts no enchantment unless its trigger sets
  `on-generated: true`. One exception: a `damage_taken` trigger whose effects only change the hit
  (`damage_reduce`, `damage_cancel`, `damage_add`, `damage_multiply`) or heal the wearer also answers such damage,
  so Savior, Crouch, Maneuver, SystemReboot and Enlightened work against the damage Boom and Lightning deal to the
  entities around the one struck, and against the damage Cactus and Insomnia deal back.
- `passive` gives a potion effect or changes an attribute for as long as the item is worn.
- A number may grow with the level: `base` is the value at level 1, `per-level` is added for each further level,
  and `max` is the most it reaches.

`enchantments/example.yml` is a longer, commented enchantment that uses a passive, a cooldown, conditions and
several effects. It ships switched off. To start your own, copy it under a new name, set `enabled: true` and run
`/glintwork reload`. Add a name and a description for it under `enchant.<id>` in `lang/en.yml`.

A file with a mistake is not loaded, and the console names the file, the key and a fix. The other files still
load.

| Kind | Names |
| --- | --- |
| Triggers | `melee_hit`, `damage_taken`, `projectile_launch`, `projectile_hit`, `projectile_friend`, `block_break`, `block_mined`, `block_drop`, `interact`, `block_use`, `kill`, `death`, `equip_change`, `sneak`, `move_block`, `fish`, `interval` |
| Conditions | `damage_cause`, `health_below`, `health_at_most`, `lethal`, `sneaking`, `target_type`, `world`, `item_group`, `block_group`, `marked`, `friendly`, `moving`, `food_below`, `repairable` |
| Effects | `potion`, `cleanse`, `heal`, `feed`, `damage`, `damage_multiply`, `damage_add`, `damage_reduce`, `damage_cancel`, `ignite`, `extinguish`, `launch`, `push`, `pull`, `lightning`, `area_damage`, `area_push`, `friends_potion`, `damage_per_friend`, `drop_head`, `kill_xp`, `rage`, `disarm`, `hotbar_shuffle`, `armor_wear`, `xp_steal`, `message`, `sound`, `particle`, `mark`, `area_break`, `vein_break`, `tree_break`, `smelt_drops`, `pickup_drops`, `block_xp`, `crop_break`, `crop_grow`, `soil_till`, `seed_plant`, `multi_arrow`, `cobweb`, `repair`, `aura_potion`, `aura_fire`, `summon`, `flight` |
| Targets | `self`, `victim`, `attacker` |

`lightning` strikes its target and may reach the entities around it; `area_damage` deals damage around a landing
spot or a target with a choice of who it reaches. Around their target or centre, neither reaches the entities listed
under [Friends](#friends), which also says what the entity a hit struck takes. `lightning` with a `radius` reaches
every other living entity around its target, villagers and animals included, as `area_damage` does with
`foes: all`.

Some plugins fire a break event of their own class (a subclass of the server's break event) to test whether a player
may break a block. `block_break` and `block_mined` answer no such event, so Experience adds no XP to it and Haste and
Oxygenate give nothing. A plugin that tests with the server's own break event cannot be told apart from a real break,
so it fires `block_break`, and `block_mined` too when it is for the block the player is digging.

### When effects run

On `melee_hit`, `projectile_launch`, `projectile_hit`, `damage_taken`, `block_break`, `block_drop`, `block_use`,
`interact`, `sneak`, `move_block`, `fish`, `kill` and `death`, other plugins can still cancel the hit, the shot,
the landing, the break, the drop, the use, the click, the sneak, the move, the reel or the death after Glintwork
has seen it, so the effects of these triggers run in two parts:

- The effects that change the event itself run when the trigger fires: `damage_multiply`, `damage_add`,
  `damage_per_friend`, `damage_reduce` and `damage_cancel` on a hit, `block_xp` on a break, `smelt_drops` and
  `pickup_drops` on a drop, `drop_head` and `kill_xp` on a kill. On a hit, `area_damage` adds its damage to the hit
  at that point too, so the entity struck takes it with the hit, through the same armor and shield, and the
  entities around take theirs once the hit stands. `rage` multiplies the hit at that point too, and builds once the
  hit stands. A plugin that cancels the event later undoes them with it.
- Every other effect waits until every plugin that may cancel the event has run (Glintwork runs them in its own
  MONITOR handler) and runs only when the event was not cancelled. The drops `pickup_drops` asked for go into the
  inventory at that point too. So Haste and Oxygenate give their potion effect only for a break that stands, and
  Telepathy picks up only a drop that stands.

A use on a block counts as cancelled when a plugin denied the use of the block or of the item. `block_use` fires on
every right click on a block with the item in the hand, also when the click opens or uses the clicked block itself,
such as a chest, a door or a crafting table, so an enchantment with no `block_group` condition acts there too. Its
effects run before the server uses the clicked block or the item.

A click counts as cancelled when a plugin denied the use of the item, so `interact` acts on a click in the air,
which the server sends with the use of a block denied, as there is no block. A move counts as cancelled when a
plugin cancelled it, sent it to another block or world, or teleported the player after Glintwork saw the move, as
an anti-cheat plugin does when it sets a player back. A sneak or a reel counts as cancelled when a plugin cancelled
it. `fish` fires when the line is reeled in, with a catch, a hooked entity, the bobber in the ground, a missed bite
or nothing, and not when a fish swims toward the bobber.

A shot counts as cancelled when a plugin cancelled the bow or crossbow event, put another projectile in place of the
arrow, removed it or cancelled the launch, and a landing on a block when a plugin cancelled the hit. The waiting
effects of a shot from a bow or a crossbow run once its arrow is launched, right after the bow or crossbow event, and
those of a thrown trident once its launch stands. An arrow whose landing a plugin cancelled still sticks, and it
starts `projectile_hit` when it lands again, such as after the block it stuck in is mined.

A plugin that cancels a death brings the entity back, as a mob stacker or a minigame that revives players does, so
the waiting effects of `kill` and `death` run only for a death that stands. An armor stand or a mannequin starts
neither `kill` nor `death`. An entity that kills itself, such as with its own arrow, starts no `kill` and is not the
`attacker` of its death, and a killer that is already dead starts no `kill`.

The conditions of every enchantment are tested when the trigger fires, before any effect of that event acts on the
world. A condition sees the damage the effects that change the hit left, but not a heal, a mark or a potion effect
another enchantment gives on the same hit.

An enchantment on several items, such as Savior on four armor pieces, counts once per trigger, at its highest level:
one chance roll, one cooldown and one run. Its conditions are tested on the item that holds that level, the first of
head, chest, legs, feet, main hand and off hand when several do. `/glintwork explain` shows how many items hold it.

When the hit, the shot, the landing, the break, the drop, the use, the click, the sneak, the move, the reel or the
death ends cancelled, the enchantment does nothing else and its cooldown is not used, and `/glintwork explain`
shows the attempt as `cancelled`. An enchantment whose own `damage_cancel` cancelled the hit counts as fired: it
still runs its other effects, its cooldown is used and `/glintwork explain` shows the attempt as `fired`.
SystemReboot heals the wearer whose hit it stops, while a hit Maneuver dodges runs none of the attacker's effects.

An effect may report that it changed nothing. When every effect an enchantment ran reports that, its cooldown is
not used and `/glintwork explain` shows the attempt as `unchanged`, with the reason. Any other effect counts as a
change, and so does an effect that fails with an error. An effect whose target the trigger does not have, such as
`heal` with `target: attacker` when a fall hurts the holder, reports it too. `heal` reports it for a target that is
dead or at full health, and then fires no event other plugins see; `feed` reports it when the food and saturation
it restores are already as high as they go. So Doctor, Enlightened, Lifesteal and Vampire show `unchanged` when the
one they heal is at full health, FeedMe when the food bar is full and Nutrition when the saturation is as high as
the food level. `friends_potion` reports it when it gives no one a potion effect, so Revenge, Commander and Angel
show `unchanged` when no friend is near. `repair` reports it when it repairs nothing, and `aura_potion` and
`aura_fire` when they reach no one (see [Movement and auras](#movement-and-auras)). SystemReboot still counts as
fired, because it stops the hit.

`hit-percent` reads the damage the hit lands with after every plugin and enchantment changed it, before shields and
armor. A second hit within the moment a mob or player cannot be hurt again counts only the part above the earlier
hit. Vampire heals half of it and Insomnia deals it back with its level added.

## Mining enchantments

Blast, VeinMiner and TreeFeller break more blocks when the player digs one. Blast breaks the blocks around it,
3 by 3, one layer deeper with each level, from the face being dug. VeinMiner breaks the ores connected to it, one
step further with each level. TreeFeller fells the logs of the tree above it, up to 5 logs a level with the
chopped one. It follows connected logs of the chopped kind only, and fells them only under the crown of a tree.
For crimson and warped stems the crown is wart blocks.

TreeFeller tells a tree from a build by its crown. A log above the chopped one carries the crown of a tree when
natural leaves lie in one of the nine places right above it, no log lies in any of them, and the place right on
top of it holds those leaves or nothing solid. Without a crown only the chopped log breaks. Leaves a player placed
never count, and neither do leaves or wart blocks beside a log, or shroomlight anywhere. At the level of the
chopped log only logs with a log on top of them fall, so a single row of logs that touches a trunk at its foot,
such as a fence or the edging of a tree farm, stays when the tree is felled. Only logs of the chopped kind fall,
so a platform of another kind of log joined to a tree stays too. Stripped logs, wood and hyphae are never felled,
since trees do not grow them.

A build loses only the chopped log as long as each of its logs with nothing solid on top lies away from natural
leaves. A roof, a slab, glass or a door right on top of a log is enough. TreeFeller cannot tell a build from a tree
in these cases:

- logs with nothing solid on top under or beside the natural leaves of a tree, such as an open wall, a palisade, a
  log roof, or the sill of an open window or a doorway;
- logs of the tree's kind joined to the tree above the level where it is chopped, or at that level in two or more
  courses;
- a log of the tree's kind that touches its trunk, such as a fence, edging or floor log beside it: chopping that
  log fells the tree from that level up;
- a build of crimson or warped stems topped with wart blocks, which always count as natural;
- leaves set by WorldEdit, commands or other plugins, which count as natural.

A tree whose leaves on top were cleared, a fallen tree, a huge fungus with shroomlight right on top of each of its
top stems, a tree from a datapack or plugin with a solid block other than leaves right on top of each of its top
logs, and a trunk chopped below a bee nest, an item frame, a painting or a stripped log lose only the chopped log. A
huge fungus that generated with a stem three wide may keep a corner stem at the chopped level. A pale oak that
generated with a creaking heart keeps the heart and the logs right beside it, which can be left in the air when the
rest of the tree falls.

Blast and VeinMiner do not tell a build from natural blocks: VeinMiner breaks an ore display, and Blast breaks a
build of the blocks in `blast_blocks`, such as stone, cobblestone, sandstone or terracotta. Claims and regions keep
other players from breaking a build with any of the three enchantments, but not its owner or the players they
trust.

Each extra block is broken as if the player broke it, so Fortune, Silk Touch, XP and other drop enchantments apply
to each block once, and each block wears the tool as a normal break does. The run stops before the tool would
break, so the mined block still breaks with the tool. It also stops when the tool leaves the main hand, when the
player picks another hotbar slot, and when the tool changes in anything but its damage, such as another tool of the
same kind or a new enchantment. So a plugin that changes the tool on each break, such as one that counts blocks in
its lore, ends each run after one extra block. An unbreakable tool takes no damage. With
`durability: once` only the mined block wears the tool. Blocks that hold a block entity, such as chests and
furnaces, blocks that hold one up, such as the wall behind a sign, blocks an item frame or a painting hangs on,
blocks that cannot be broken, blocks the tool cannot harvest and blocks in chunks that are not loaded are left in
place. A fixed item frame needs no block behind it, so that block breaks. An item frame or a painting is seen only
when it lies in a chunk whose entities are loaded and, on Folia, that the region of the mined block owns. Leash
knots and cushions are not looked for, so they drop as when the player breaks the block they hang on. Plugins that
react to block breaks, such as mcMMO, Jobs and CoreProtect, see every block.

Protection decides on each block. With WorldGuard, blocks where the player may not build (not a member of the
region, or its `build` flag) are left without a message. Blast still breaks the rest of its area; VeinMiner and
TreeFeller break a block only next to the mined block or a block they broke, so a vein or a tree that runs into
such a place stops there. A `block-break` deny flag stops the run at the first such block through WorldGuard's own
break event, which shows its message. Other protection plugins decide through the break event; the first extra
block one of them cancels ends the run, so a claim border sends at most one message per mined block. Only a block
the player digs starts a run, never a break another plugin makes, unless that plugin fires the server's own break
event for the block the player is digging, which cannot be told apart from the player's break. A dig the player
stopped, a cancelled left click and a cancelled break start nothing later. One run breaks at most
`engine.budget.blocks` extra blocks, and one player at most `engine.budget.blocks` in each 50 millisecond window; a
block that did not break counts toward neither.

The blocks come from `block-groups` in `groups.yml`. A block group lists block ids under `materials` and vanilla
block tags under `tags`, may `include` other block groups and `exclude` blocks. A shipped block group the file
leaves out keeps its default. To use another block group, change both `blocks` and the `groups` of the
`block_group` condition in the file. TreeFeller has one binding for tree logs under tree leaves and one for fungus
stems under fungus caps, so `/glintwork explain` shows two attempts for each chop, one of them stopped by its
`block_group` condition, and the Engine section of `/glintwork diagnostics` counts two `block_mined` attempts.

VeinMiner conflicts with Blast, so a pickaxe holds one of the two. To switch one off, set `enabled: false` in its
file instead of deleting it.

| Block group | Holds |
| --- | --- |
| `ores` | The tags `coal_ores`, `copper_ores`, `iron_ores`, `gold_ores`, `redstone_ores`, `lapis_ores`, `diamond_ores` and `emerald_ores`, and `nether_quartz_ore` |
| `tree_logs` | The tag `overworld_natural_logs`: the logs trees grow, without stripped logs and wood |
| `fungus_stems` | `crimson_stem` and `warped_stem` |
| `tree_leaves` | The tag `leaves` |
| `fungus_caps` | The tag `wart_blocks` |
| `blast_blocks` | The tags `base_stone_overworld`, `base_stone_nether` and `terracotta`; `cobblestone`, `cobbled_deepslate`, `calcite`, `dripstone_block`, `smooth_basalt`, `end_stone`, `sandstone` and `red_sandstone`; and the block group `ores` |

The three effects run under the trigger `block_mined` only, and never with `on-generated: true`.

| Option | Effects | Default | Does |
| --- | --- | --- | --- |
| `blocks` | all three | required | The block group that is broken. The mined block must be in it |
| `exclude` | all three | none | Block groups that are never broken, even when `blocks` holds them |
| `max-blocks` | all three | the whole area; `{base: 8, per-level: 8, max: 48}` for `vein_break`; `{base: 5, per-level: 5, max: 25}` for `tree_break` | The most blocks one break takes, the mined block included, from 1 to 256, and never more than `engine.budget.blocks` beyond the mined block |
| `durability` | all three | `per_block` | `per_block`: each block wears the tool. `once`: only the mined block does |
| `radius` | `area_break` | `1` | How many blocks the square reaches from the mined block, from 0 to 3: 1 is 3 by 3 |
| `depth` | `area_break`, `vein_break` | `{base: 1, per-level: 1}` | Layers deep for `area_break`, the layer of the mined block included; steps from the mined block for `vein_break`. From 1 to 16 |
| `match` | `vein_break`, `tree_break` | `group` | `group`: any block of `blocks`. `type`: only blocks of the type of the mined block. For `tree_break`, logs of other types still count as logs right above a crown and on top of a log at the chopped level |
| `through` | `tree_break` | none | The block group whose natural blocks right above a log show a tree, such as `tree_leaves`. It is never broken or walked across. A log above the mined one carries a crown when a natural block of it lies in one of the nine places right above, no log of `blocks` lies there, and the place right on top holds a natural block of it or nothing solid. Without a crown only the mined log breaks, and at the level of the mined log only logs with a log on top are taken |

`/glintwork explain` says how many extra blocks broke and why the others were left, blocks beyond one that did not
break included. `/glintwork diagnostics` has a Mining section with the runs, the blocks broken, refused and passed
over, and why runs stopped.

## Drop enchantments

AutoSmelt and Furnace smelt the drops of a mined ore as a furnace would. They use the furnace recipes of the
server, datapack and plugin recipes included, so a raw iron becomes an iron ingot that stacks with one from a
furnace. AutoSmelt works by chance and may add bonus items of the result, up to one more with each level; Furnace
always smelts. With both on one pickaxe, the drops smelt once and AutoSmelt's bonus still counts. Silk Touch keeps
the ore block. Both work with the pickaxe in the main hand. The blocks come from the `block_group` condition of
each file (`ores`); to smelt ancient debris, add it to a block group and name that group. Glintwork reads the
furnace recipes at start, when a plugin is enabled or disabled, after `/minecraft:reload` and after
`/glintwork reload`; a recipe another plugin adds or removes at any other time applies after `/glintwork reload`.

Telepathy puts the drops of a broken block into the inventory, after any smelting. What does not fit stays on
the ground at the block. A block that held items, such as a filled chest, a furnace with items or a loot chest
that was never opened, drops everything on the ground as usual. A shulker box goes into the inventory with its
contents inside it. Items another plugin has already dropped on the ground stay there, and so do the drops of a
player who left the server or died during the break. Telepathy works with the tool in the main hand, like the
others, unless a `slots` list in its file names other slots.

Experience may add 3 XP, and 1 more with each further level, to an ore it mines (a chance of 25 percent at level 1
and 25 more with each level), on top of the ore's own XP. It also pays on ores that drop no XP of their own, such
as iron, copper and gold ore. A break in creative mode, with Silk
Touch, or with a tool that cannot harvest the block gets none. To add XP for other blocks, change the groups of
the `block_group` condition in `experience.yml`.

The four work on every block Blast, VeinMiner and TreeFeller break, and Telepathy also on every crop Harvester
breaks, once per block, because their files set `on-generated: true`. The drops change in a fixed order whatever
the order of the enchantments on the item: smelt, bonus items, then into the inventory. The `block_drop` trigger
runs after other plugins have handled the drop at the normal priorities, and its `block_group` condition tests the
block as it was before it broke. Smelting and bonus items apply when `block_drop` runs. The drops go into the
inventory only after every plugin that may cancel the drop has run, and stay out of it when a plugin cancels the
drop; items another plugin adds to the drop after Glintwork stay at the block. The Drops section of
`/glintwork diagnostics` counts a drop only when it stands.

| Option | Effect | Default | Does |
| --- | --- | --- | --- |
| `bonus` | `smelt_drops` | `0` | The most bonus items, 0 to 64, rolled from 0 for each block where a drop smelts |
| `amount` | `block_xp` | required | The XP added to the block's own XP, from 1 to 1000 |

`smelt_drops` and `pickup_drops` run under `block_drop` only, `block_xp` under `block_break` only.
`smelt_drops` and `block_xp` work only with the tool in the main hand. `/glintwork explain` says when a block's
drops were left as they were, or no XP was added, and why. Inside one Blast, VeinMiner, TreeFeller or Harvester
run it shows each outcome of an enchantment once. `/glintwork diagnostics` has a Drops section with the furnace
recipes read, the items smelted and picked up, and the XP added.

## Farming enchantments

GreenThumb, Harvester, Tiller and Planter go on a hoe. Harvester, Tiller and Planter act on the 3 by 3 square at
the level of the block the hoe is used on or the crop it breaks, whatever face was clicked, except that Tiller and
Planter do nothing when the block is used from below. GreenThumb acts on the clicked crop only.

- **Tiller.** Using the hoe on grass or dirt also tills the grass and dirt around it into farmland, wherever a hoe
  could till: with nothing on top. A block with a torch, ladder, button, lever, sign, banner, vine or item frame on
  a side, or with a chest, a hanging sign, a bell or another block entity beside, above or below it, is left, so
  nothing falls off. Each block tilled takes 1 durability from the hoe, and Unbreaking applies. The run stops
  before the hoe would break, so the clicked block is still tilled with it. The farmland is dry, as a hoe leaves
  it. Tiller works only on a hoe, because the server tills the clicked block itself.
- **Planter.** Using the hoe on farmland or soul sand plants it and the soil around it that has nothing on top. It
  takes seeds, carrots, potatoes or nether wart from the off hand first, then from the hotbar from left to right,
  and plants on each block the first one that can grow there, so wheat seeds go on farmland and nether wart on soul
  sand. Each planted block takes exactly one, and only once the server's place event for it stands; creative mode
  takes none. Items with a custom name, lore or other data from another plugin are never used, and nothing but a
  crop is ever placed. When they run out, the rest is left. When another plugin changes the seed stack during the
  place event of a block, that block takes none and the rest is left.
- **Harvester.** Breaking a grown crop also breaks the grown crops around it. Young crops stay, and a young crop
  starts nothing. Each crop breaks as if the player broke it, so Fortune, Telepathy and plugins that react to
  breaks see each one. The default crops wear a hoe by nothing, so Harvester takes no durability for them; cocoa,
  if added, wears it by 1 per pod as a hand break does, and `durability: once` spares it.
- **GreenThumb.** Using the hoe on a crop may grow it 3 stages: on 10% of uses at level I, 20% at II and 30% at
  III. A use that grows the crop takes 1 durability, and Unbreaking applies; a fully grown crop is left and takes
  nothing, and GreenThumb never breaks the hoe. The server's grow and fertilize events fire for it, as for bone
  meal.

Tiller and Planter work with a second click: the first click tills, the second plants. When the off hand holds
seeds, the server would also plant the clicked block from it, as without the enchantment; Planter plants it first,
so only one seed is used there.

| Crop | Block id | Grown for Harvester | GreenThumb | Planted from |
| --- | --- | --- | --- | --- |
| Wheat, carrots, potatoes | `wheat`, `carrots`, `potatoes` | at stage 7 | up to 7 | wheat seeds, carrot, potato |
| Beetroots | `beetroots` | at stage 3 | up to 3 | beetroot seeds |
| Nether wart | `nether_wart` | at stage 3 | up to 3 | nether wart, on soul sand |
| Melon and pumpkin stems (not by default) | `melon_stem`, `pumpkin_stem` | never | up to 7, no fruit | melon and pumpkin seeds |
| Cocoa (not by default) | `cocoa` | at stage 2, on any jungle log or wood at the mined pod's level within the square | up to 2 | never |
| Sweet berry bush (not by default) | `sweet_berry_bush` | never | up to 3; from stage 2 only while sneaking, because a click without sneaking picks the berries | sweet berries |
| Torchflower crop (not by default) | `torchflower_crop` | never | the first stage only | torchflower seeds |
| Pitcher crop (not by default) | `pitcher_crop` | at stage 4; mining either half starts the harvest | up to stage 2 | pitcher pod |

To add a crop, add its block id from this table to `farm_crops` in `groups.yml`. Sugar cane, cactus, bamboo,
melons, pumpkins, hay, the torchflower and pitcher plant flowers and every other block are never harvested, grown
or planted, even when added.

The farming tools cannot tell a farm from a build in these cases:

- grown crops in a display bed within the square of a grown crop the player breaks are harvested;
- with cocoa added, ripe pods on jungle log or wood builds at the level of a mined ripe pod and within its square are
  harvested;
- grass or dirt of a lawn or a garden within the square of the clicked grass or dirt is tilled. Within 4 blocks of
  water or a waterlogged block, at its level or one above, the tilled lawn stays farmland until it is replaced.
  Elsewhere, dry farmland with nothing on it turns back into dirt, and grass comes back only from grass beside it;
- farmland or soul sand within the square of the clicked soil is planted when the player carries a seed that grows
  there, such as nether wart over a soul sand floor;
- the square is plain: with `radius` 2 or 3 it reaches across a path, a fence or a wall into the next lawn, bed or
  floor.

Claims and regions protect these from other players, never from their owner. Coarse dirt, rooted dirt, podzol,
mud and moss are never tilled, and a dirt path only when `dirt_path` is added to `tillable`. Nothing is planted
under carpet, a slab, a pressure plate, snow or water.

A seed from the hotbar is planted as if from the main hand: the server's place event names the main hand and
carries the seed, so a plugin that looks up the main-hand item itself finds the hoe instead.

Protection decides on each block, as for the mining tools. With WorldGuard, blocks where the player may not build
(not a member of the region, or its `build` flag) are left without a message, and the rest of the area is changed.
Where the player may build, a `block-break` deny flag stops Harvester and Tiller, and a `block-place` deny flag stops
Tiller, Planter and GreenThumb, each at the first such block through WorldGuard's own event, which shows its message.
The `crop-growth` deny flag, or `dynamics.disable-crop-growth` in WorldGuard's world configuration, stops GreenThumb
without a message for every player, region owners included. Blocks under spawn protection are left, and the rest of
the area is changed. Other protection plugins decide through the server's events; the first block one of them cancels
ends the use, so a claim border sends at most one message. A block that protection refuses or a plugin cancels costs
no seed, no durability and nothing from `engine.budget.blocks`. A use another plugin denies changes nothing. One use
changes at most `engine.budget.blocks` blocks, and one player at most `engine.budget.blocks` in each 50 millisecond
window, the same limit the mining tools share. On Folia, blocks in a chunk another region owns are left.

Tiller and Planter fire only the server's place event for each block they change: no `BlockCanBuildEvent` for a
block Planter plants and, on Paper 26.3, no `EntityChangeBlockEvent` for a block Tiller tills, so a plugin that
refuses planting or tilling only through one of those events does not stop them. Tiller tills the blocks around the
clicked one before the server tills it, so a plugin that refuses only the server's own till of the clicked block
leaves the blocks around it tilled.

| Block group | Holds |
| --- | --- |
| `farm_crops` | `wheat`, `carrots`, `potatoes`, `beetroots` and `nether_wart` |
| `tillable` | `grass_block` and `dirt`. `dirt_path` can be added |
| `soil` | `farmland` and `soul_sand` |

| Option | Effects | Default | Does |
| --- | --- | --- | --- |
| `blocks` | all four | required | The block group the effect acts on. The used or mined block must be in it |
| `exclude` | all four | none | Block groups that are never acted on, even when `blocks` holds them |
| `radius` | `crop_break`, `soil_till`, `seed_plant` | `1` | How many blocks the square reaches from the used block, from 0 to 3: 1 is 3 by 3. Every block of the group in the square counts, joined or not |
| `durability` | `crop_break`, `soil_till` | `per_block` | `per_block`: each block wears the tool as the vanilla action does, which is nothing for a crop of hardness 0. `once`: only the used or mined block does |
| `max-blocks` | `crop_break` | the whole area | As for the mining effects |
| `crops` | `seed_plant` | required | The block group of the crops it plants. An item is used when the block it places is in it and is a crop of the table above |
| `stages` | `crop_grow` | `3` | How many stages one success grows the crop, never past its last stage |
| `cost` | `crop_grow` | `1` | The durability one use that grows the crop takes from the tool, before Unbreaking. 0 takes none |

`crop_break` runs under `block_mined`; the other three run under `block_use` only, never with `on-generated:
true`. `soil_till` works only with a hoe. `/glintwork explain` says what each use changed and why the rest was left,
and `/glintwork diagnostics` has a Farming section: Harvested, Tilled, Planted, Seeds taken, Grown, Refused,
Changed before their turn, Left, Chunks passed over and Stops.

## Projectile enchantments

Boom, Lightning, Sticky-Shot and Doctor go on a bow, a crossbow or a trident, and MultiArrow on a bow or a
crossbow. What an item shoots carries the item's enchantments and levels from the moment it was shot: an arrow, a
spectral arrow or a thrown trident keeps them, so swapping, dropping or breaking the item afterwards changes
nothing for the arrows in the air. A crossbow's firework rockets and anything a dispenser shoots carry nothing. A
trident with Riptide throws no projectile, so these do nothing on it.

- **Boom.** An arrow or trident that lands may deal 5 damage (2.5 hearts) to what it struck and to the hostile mobs
  and players within 3 blocks of where it struck, knocking them back from that spot, with the particles and sound
  of an explosion. What it struck takes the 5 as part of the projectile's own hit. It breaks no block and starts no
  fire. See [Who Boom and Lightning reach](#who-boom-and-lightning-reach).
- **Lightning.** The same within 2 blocks, with a lightning bolt that is only a look: it sets no fire, and no
  creeper, pig or villager changes.
- **Sticky-Shot.** An arrow or trident that lands may leave a cobweb for 5 seconds, in front of the block it hit or
  at the feet of the entity it hit. See [Webs](#webs).
- **MultiArrow.** A shot may bring one extra arrow with each level, fanned out 10 degrees apart at the same speed,
  beyond the side arrows when the crossbow has Multishot. The extra arrows carry the enchantments of the bow, burn
  with Flame, take no arrows from the inventory and cannot be picked up, so Infinity and creative mode gain nothing
  from them. Tridents get no extra. See [MultiArrow's extra arrows](#multiarrows-extra-arrows).
- **Doctor.** An arrow or trident that reaches a friend heals them instead of hurting them: 1 heart at level I and
  half a heart more with each level. See [Doctor and friends](#doctor-and-friends).

Skeletons, strays, bogged, pillagers, piglins and drowned use these enchantments on their bows, crossbows and
tridents while `engine.mobs` is on, Doctor excepted: only a player's arrows heal.

### Once per shot

A crossbow with Multishot shoots three arrows, MultiArrow adds more, and a trident can strike a mob and then land.
Boom, Lightning, Sticky-Shot and MultiArrow act at most once per shot, and only for the projectile the shot began
with, which is the middle arrow of Multishot: the first hit of that projectile that meets the conditions rolls the
chance (for MultiArrow, its launch), and `/glintwork explain` shows every other hit or launch of the shot as
`once`. Venom, IceFreeze, Sniper, Piercing and Pull act on every arrow that hits, the extra arrows included.

Your own files choose with `per` on the trigger:

| `per` | Triggers | Means |
| --- | --- | --- |
| `hit` | `projectile_hit`, `projectile_friend` (the default there) | every hit, or every friend reached |
| `projectile` | `projectile_hit`, `projectile_friend`, `projectile_launch` (the default there) | the first hit of each projectile that meets the conditions; for a launch, every projectile |
| `shot` | all three | only the projectile the shot began with, once; the side arrows and extra arrows never |

A hit or a shot that a plugin cancels gives the turn back. An arrow lands on a block once: after a landing that no
plugin cancelled, an arrow knocked out of the block later, by a piston, a mined block or after a restart, starts
nothing. The extra arrows' hits on foes are real hits, not something an enchantment caused, so `projectile_hit`
answers them.

A mob that Boom or Lightning hurt takes from a second arrow of the same volley within half a second only what that
arrow deals beyond what the mob took first, as for any two hits in quick succession: the 5 for a mob near the one
struck, the first arrow's damage and the 5 for the mob struck.

### MultiArrow's extra arrows

The extra arrows are not aimed, so they strike only foes: players who are not friends, hostile mobs nobody keeps and
mobs attacking the shooter (a mob's extra arrows strike only players and mobs attacking it). Hostile mobs include
neutral ones such as spiders, which an extra arrow angers as any arrow does; an enderman teleports away from it as from
any arrow. They fly through everything else: the shooter, friends, villagers, animals, golems, pets, zombified piglins
that are not angry and piglins that do not attack the shooter (a hit would turn them and the others near them on the
shooter), named and leashed mobs, mobs in a boat or a minecart, converting mobs (such as a zombie villager being cured
or a skeleton freezing into a stray), hostile mobs kept from despawning (such as one that picked up an item), armor
stands, mannequins, item frames, paintings, leash knots, end crystals, boats and minecarts. On a block they stick
without effect: no TNT is primed, no campfire or candle lit, no decorated pot or chorus flower broken, no bell rung and
no target block powered. No sculk sensor, sculk shrieker or warden hears them land. They vanish one tick after they
stick, and one left in a block when its chunk unloaded or the server stopped in that tick vanishes on its first tick
once its chunk loads again. An extra arrow that falls into a pressure plate, a wooden button or a tripwire presses it
for that tick, and it releases after its own delay.

Each extra arrow is of the kind of the arrow, spectral or not, with its damage, critical hit, tipped potion and the
number of entities it pierces, and the Power and Punch of the weapon apply to it. Each fires the server's launch
event, so a plugin that limits projectiles may cancel it; `/glintwork explain` counts the extra arrows a plugin
cancelled. They take nothing from `engine.budget.targets`.

### Crossbows and tridents on an existing server

New installs get `groups: [bow, crossbow, trident]` in `venom.yml`, `icefreeze.yml`, `sniper.yml`, `piercing.yml`
and `pull.yml`. Glintwork writes each of its files once, so a server that ran an earlier build keeps its own and
these five stay on bows until you change their line to

    groups: [bow, crossbow, trident]

and run `/glintwork reload`. Any item group of `groups.yml` works there. For a file you never edited, you may
instead delete it and its line in `plugins/Glintwork/received-enchantments.txt`; the next start writes the new one.
The `groups` line decides which items a book, the shop or a command may enchant: an item that already holds one of
these enchantments keeps it, and its arrows carry it, either way.

### Who Boom and Lightning reach

The first row is what the projectile struck, which takes the damage as part of its hit; the other rows are the
entities around it.

| Entity | `foes: hostile` (shipped) | `foes: all` |
| --- | --- | --- |
| What the projectile struck, also when it is kept or a friend | yes, when this column reaches its kind, unless it is the shooter | yes, unless a statue, the shooter or the shooter's own |
| Players | yes | yes |
| Hostile mobs, neutral ones such as zombified piglins, piglins, endermen and spiders included | yes | yes |
| A mob attacking the shooter | yes | yes |
| Villagers, animals, golems and other players' pets | no | yes |
| Mobs that are named, leashed, in a boat or a minecart, or converting, and hostile mobs kept from despawning, unless they attack the shooter | no | no |
| Anything behind a block from the landing spot | no | no |
| The shooter, the shooter's own pets, the mount they ride and the others on it | no | no |
| Friends (see [Friends](#friends)) besides the one struck, and players in spectator mode | no | no |
| Armor stands and mannequins | no | no |
| Items, XP orbs, item frames, paintings, end crystals, boats, minecarts | no | no |

Every entity besides the one struck takes real damage with the shooter as the attacker, so WorldGuard's flags, claim
plugins and combat-tag plugins decide as for a hit, and `/glintwork explain` names each one that stopped it. The
distance is measured to each entity's body, and the line to its middle or its top must be free of blocks; glass and
fences count as blocks. Each entity reached takes one of `engine.budget.targets`. A neutral mob the damage reaches
turns on the shooter as after a hit, and zombified piglins and piglins call the others near them. With
`foes: hostile`, a skeleton's Boom reaches players and mobs attacking the skeleton, never other monsters. Armor
enchantments that lessen, cancel or heal a hit, such as Savior and SystemReboot, answer the damage Boom and Lightning
deal to the entities around the one struck. What the projectile struck takes its damage inside the projectile's own
hit, whose cause is `projectile`, so only a defence that answers a `projectile` hit answers that damage, and the
shipped ones, which need `entity_attack` or `entity_sweep_attack`, do not.

### Webs

A web goes into air, short grass, a fern, short dry grass or one layer of snow; the plant or the snow comes back
when the web goes, where it can still stand. It never goes into water, lava, tall grass, flowers, a crop or any
other block, never above farmland or a dirt path, which would turn to dirt, never beside a cactus, which would
break, never above, below or beside a chorus plant or a chorus flower, which could break with the part of the plant
above it, never in front of an observer, which would pulse, and never beside a piston, a sticky piston, a piston
head, a dispenser or a dropper, which a web placed or removed beside it could fire. It is placed with the server's
place event for the player who shot, holding a cobweb, so protection plugins and block loggers see that player
place it. A mob's web is a block change by the mob and needs mob griefing.

Every web is removed after its time. Its record is kept in the chunk itself, so a web whose chunk unloaded, or one
that was there when the server stopped or crashed, is removed when its chunk loads again, or when Glintwork starts
for a chunk that is loaded then. At shutdown Glintwork removes the webs of the loaded chunks; on Folia, those of
the chunks the stopping thread runs, and the others when their chunk loads again. Glintwork removes a web only while
it is still a cobweb and still its own: a cobweb a player placed where a web was, and a block that took its place,
stay. A web never drops string or a cobweb: not when a player breaks it, and not when a piston, water, lava, a
wither or a command in `destroy` mode destroys it. A blast leaves it until its time. While 512 webs wait, no new web
is placed.

| Option | Effects | Default | Does |
| --- | --- | --- | --- |
| `amount` | `area_damage` | `5` | The damage to each entity reached, in half hearts |
| `radius` | `area_damage` | `3` | How far from the centre it reaches, from 1 to 16 blocks |
| `at` | `area_damage` | `place` | The centre: `place`, or a target: `self`, `victim` or `attacker`. `place` is the victim of `melee_hit`, where the projectile is under `projectile_hit` and `projectile_friend`, and the victim of `kill` or `fish`. The entity at the centre is knocked away from the holder, the others away from the centre |
| `look` | `area_damage` | `none` | `none`, `explosion` or `lightning`, a look only |
| `foes` | `area_damage` | `hostile` | `hostile` or `all`, as in the table above |
| `arrows` | `multi_arrow` | `{base: 1, per-level: 1}` | How many extra arrows, at most 16 |
| `spread` | `multi_arrow` | `10` | The angle in degrees between neighbouring arrows, from 0 to 45 |
| `duration` | `cobweb` | `5s` | How long a web stays, from 1 to 60 seconds |

`area_damage` loads under any trigger, but it needs a centre. Under a trigger with no place and no victim, such as
`damage_taken` or `block_break`, `at: place` does nothing and `/glintwork explain` says so; use `at: self` there, or
`at: attacker` under `damage_taken`. `multi_arrow` runs under `projectile_launch` only and `cobweb` under
`projectile_hit` only. None of the three runs with `on-generated: true`.

Protection decides on each web and each entity. With WorldGuard, a spot where the player may not build (not a
member of the region, or its `build` flag) gets no web and no message. Where the player may build, a `block-place`
deny flag stops the web through WorldGuard's own event, which shows its message. A spot under spawn protection gets
no web. Other protection plugins decide through the server's place event, at most one message per web. A web that
protection refuses costs nothing from `engine.budget.blocks`. On Folia, a spot in a chunk another region owns gets
no web.

Glintwork cannot tell a build from terrain here:

- A web over a hopper line or a conveyor in open air holds an item falling there for its time.
- A web holds a mob or a player that falls into it, and its fall starts again below the web, so a mob falling down
  a farm's drop shaft through a web takes only the fall below it.
- Sand or gravel resting on a web falls when the web is removed, as after a player's break.
- A web broken before its time leaves air where it had replaced short grass, as any broken block does.
- A block logger shows the player placing the web; the removal is not logged, as a fire burning out is not.
- A web a world editor puts at a recorded spot without a place event, before the time runs out, is removed with
  it.

### Doctor and friends

With `relations.scoreboard-teams: friendly-fire-off` (the default), players on one team with friendly fire off
cannot hit each other, so their arrows fly through each other. Doctor follows each of its arrows and heals every
friend the arrow flies through, once per friend and shot, so the three arrows of Multishot and the extra arrows of
MultiArrow heal a friend once. It follows an arrow for its first 10 seconds and until it sticks, at most 256 arrows
at once, and a friend behind a block is not reached. With `all`, a team with friendly fire on lets arrows hit; a
Doctor arrow that hits a friend heals them instead of hurting them and drops beside them. Rank and nametag plugins
often put players on a shared team with friendly fire on: under the default, those players have no friends, and
Doctor does nothing for them; `/glintwork explain` says so. With `off`, or for a player on no team, Doctor does
nothing either. Only players heal players. The heal is a regain-health event other plugins can change. A Doctor
that is switched off or denied lets the arrow hit as it would without it.

`projectile_friend` is open to your own files: an effect that helps, such as a potion of Regeneration on the
victim, works there. A harmful effect on the friend leaves them unharmed, because friends are spared, but
`area_damage`, and `lightning` with a `radius`, still reach the foes around them.

### Protection and Folia

Inside a WorldGuard region where the player may not build, Sticky-Shot places no web, and the region's flags decide
for each entity Boom and Lightning reach (the `pvp` flag between two players is not yet checked with connected
players). On Folia, a hit starts nothing when another thread runs the part of the world the shooter is in;
`/glintwork diagnostics` counts it as a hit far from the shooter in its Projectiles section, beside the shots,
landings, extra arrows, turns, area damage, webs and friends reached. Its area damage counts every run of
`area_damage`, Paralyze, StormCaller and SelfDestruct included. While another thread runs the part of the world the
shooter is in, an extra arrow passes through every player and a Doctor arrow reaches no friend.

## Combat enchantments

The effects of this section act on the entities around a fight, on the drops of a kill, on the player a hit struck
and on the holder's own hits. `area_push` spares friends around its centre, while `friends_potion` and
`damage_per_friend` count only friends; [Friends](#friends) says who counts as one.

Headless and Decapitation may add a head to the drops of a kill with `drop_head`, Inquisitive may multiply its XP
with `kill_xp`, and Recover gives the wearer Absorption and Regeneration for it. Charge and Revenge give potion
effects to the friends nearby with `friends_potion`, on a kill of a player and on the death of the holder, and
SelfDestruct hurts the foes around a wearer a player killed with `area_damage`; see
[Kills and deaths](#kills-and-deaths). Paralyze and StormCaller strike the foes around a fight with `area_damage`
and a lightning bolt that is only a look, and BattleCry pushes them away with `area_push`; see
[Lightning and pushes](#lightning-and-pushes). Leadership may add to the wearer's hits for each friend nearby with
`damage_per_friend`, and [Friends nearby](#friends-nearby) says whom Leadership, Charge and Revenge count. Disarmer
may move an armor piece of a player a sword hit struck into their inventory with `disarm`, Disorder may shuffle
their hotbar with `hotbar_shuffle`, DemonForged may wear down an armor piece of a player an axe hit struck with
`armor_wear`, and SkillSwipe may move experience points of a player a sword hit struck to the attacker with
`xp_steal`; see [Hits on players](#hits-on-players). Rage builds with the sword hits that land and makes the later
ones stronger with `rage`; see [Rage](#rage). Their known limits are listed under [Known limits](#known-limits).

### Combat effects

| Effect | Does |
| --- | --- |
| `area_push` | Pushes the entities around the holder, the victim or the attacker away from it |
| `friends_potion` | Gives the friends near the holder helpful potion effects for a time, and the holder too with `holder: true` |
| `damage_per_friend` | Adds to the damage of a hit for each friend near the holder |
| `drop_head` | Adds the head `heads.yml` lists for the entity killed to the drops of the death |
| `kill_xp` | Multiplies the XP the entity killed drops |
| `rage` | Builds with each melee hit of the holder that stands and hurts a foe, and multiplies the later hits |
| `disarm` | Moves one armor piece of the player a hit struck into a free slot of their inventory, never into the hand |
| `hotbar_shuffle` | Gives each hotbar slot of the player a hit struck the item of another slot, the hand included |
| `armor_wear` | Takes durability from one armor piece of the player a hit struck, as the server wears armor; a piece worn out breaks |
| `xp_steal` | Moves experience points from the player a hit struck to the holder, onto the bar and never into Mending |

`area_push` reaches whom `area_damage` reaches (see [Who Boom and Lightning reach](#who-boom-and-lightning-reach),
with the holder in place of the shooter and the centre in place of the landing spot). The entity a hit struck is
pushed without asking protection when `foes` reaches its kind, a named or leashed mob or a friend included. Every
other entity is pushed only when protection allows it, and takes one of `engine.budget.targets`. A push sets the
speed of the entity on its next tick, so it replaces the sideways knockback of a hit, and knockback resistance does
not lessen it. `area_push` loads under any trigger and never runs with `on-generated: true`. `/glintwork explain`
says whom it left and why.

`friends_potion` gives every listed potion effect to each player within `radius` of the holder that
[Friends](#friends) makes a friend, nearest first. Only friends count, so for a player on no team it reaches no one
besides the holder, and `/glintwork explain` says why. Players in spectator mode, players the holder cannot see and
players who cannot see the holder never count. It never gives them to the attacker or the victim of the trigger,
even a friend, so a killer who is a friend gains nothing from a `death` trigger. A friend, or the holder, who still
has enough of a potion effect is not given it again: enough is more than `renew` left of it at that level or
higher, and without `renew` at least the whole duration. So a stronger or longer effect, such as a beacon's or one
an armor piece gives while worn, is kept and never sent again. Each friend it gives a potion to takes one of
`engine.budget.targets`; a friend who still has enough of it, as `renew` says, takes none, and the holder takes
none. When it gives no one anything, it reports that it changed nothing (see
[When effects run](#when-effects-run)), and `/glintwork explain` says why. It asks no protection, since every
potion effect it gives helps: a harmful or neutral one, and `instant_health`, which hurts the undead, is refused
when the file loads. `friends_potion` loads under any trigger, `on-generated: true` included.

`damage_per_friend` adds `amount` to the hit for each friend within `radius` of the holder, counting at most `most`
friends, so by default a hit gains at most 4 (2 hearts). It finds friends as `friends_potion` does and never counts
the attacker or the victim of the trigger. It takes nothing from `engine.budget.targets` and asks no protection. It
changes the hit when the trigger fires, as `damage_add` does, so `damage_multiply` does not multiply what it adds.
Under a trigger without a hit it does nothing, and `/glintwork explain` says so. It loads under any trigger,
`on-generated: true` included.

`drop_head` and `kill_xp` load under `kill` only, `on-generated: true` included. They change the death when the
trigger fires, so a plugin that cancels the death undoes them with it. `drop_head` adds the head `heads.yml` lists
for the entity type killed, with the odds the file gives: with `odds: 25`, a 50% chance drops the head 12.5% of the
time. A player's head carries their name and skin. It adds at most one head to a death, and none when the drops
already hold that head, such as the head the blast of a charged creeper knocks off. The head joins the drops at the
HIGH priority of the death event, so a graves plugin that collects the drops later keeps it with the rest, and one
that collects them earlier leaves it at the body. `kill_xp` multiplies the XP the death drops by `factor` and adds
at most `most` points to it. Two uses on one death do not add up: the one that gives the most XP wins. The XP of a
player killed stays as it is unless `players` is `true`. `/glintwork explain` says why either left a death as it
was.

`rage` loads under `melee_hit` only and never runs with `on-generated: true`. Each hit of the holder that stands
and takes health or absorption from a foe builds rage by one hit, up to `hits`, and each later hit is multiplied by
1 plus `step` for each hit built: with the defaults at level I, by 1.1 after one hit and by 1.5 from the sixth hit
on. It multiplies the hit when the trigger fires, as `damage_multiply` does, so it does not multiply what
`damage_add` or `area_damage` adds, and a plugin that cancels the hit undoes it. It builds only once the hit
stands. A foe is a player, a mob attacking the holder or, for a player holder, a hostile mob, named or leashed ones
included; with `foes: all` it is any living entity but statues and the holder's own pets and mount. A hit a shield
or full resistance stops, a hit on an entity that is no foe and a hit an enchantment caused neither use nor build
rage. Rage belongs to the holder, not to the item, so two items with `rage` share it, each with its own `step` and
`hits`. It ends `idle` after the last hit that built it, when the holder dies or changes world, and when the holder
leaves the server or, for a mob, is removed. Damage to the holder that takes health or absorption ends it as
`reset` says: with `reset: attacked`, damage another entity deals, such as a hit, an arrow, an explosion or Thorns,
while fall, fire, poison and damage the holder causes themselves leave it; with `reset: any`, any damage. A hit a
shield or full resistance stops and damage a plugin cancels end nothing. With `display: action_bar` it shows above
the hotbar after each hit that builds it, as `combat.rage.bar` in `lang/en.yml` writes it. `display: boss_bar`
shows that line instead as the title of a red bar at the top of the screen, which fills as hits build rage, is full
at `hits` and hides when rage ends. `display: none` shows nothing. When damage ends rage under
`display: action_bar`, `combat.rage.lost` shows above the hotbar. It never writes in chat, and a mob holder is
shown nothing. It takes nothing from `engine.budget.targets` and asks no protection. `/glintwork explain` shows
what it did to each hit.

`disarm` loads under `melee_hit` and `projectile_hit` only and never runs with `on-generated: true`. It acts only
on the player the hit struck, and only once the hit stands, so a hit a plugin cancels, a dodge of Maneuver and a
hit the same enchantment cancels with `damage_cancel` move nothing. It picks one piece at random among the pieces
the player wears whose item group `pieces` names, and moves that same item, with its enchantments, trim and
durability, into the first empty slot of the main inventory, then of the hotbar, never into the slot in the hand.
With no such slot it moves nothing. A piece with Curse of Binding and the item a gliding player glides with are
never taken. It leaves alone a hit a shield blocks, a hit that would kill, a player in creative or spectator mode,
a player with a container open or an item on the cursor or in the crafting grid, a non-player character, every
entity that is no player and a holder their own arrow struck. It asks no protection and takes nothing from
`engine.budget.targets`. `/glintwork explain` says why it moved nothing.

`hotbar_shuffle` loads, acts and leaves players alone as `disarm` does: under `melee_hit` and `projectile_hit`
only, never with `on-generated: true`, and only on the player a hit that stands struck. It gives each of the nine
hotbar slots the item of another slot, in a random order that leaves no item where it was, while the slot the
player holds stays selected, so the item in the hand changes unless the held slot takes from a slot that is empty
too or holds the same item. Empty slots take part, so a hotbar with one item still changes, and a hotbar with no
item is left as it is. It stops a use of the main hand, such as drawing a bow, loading a crossbow or eating, as
picking another slot does, and leaves the off hand and its use alone. When the hotbar changed after the hit it
moves nothing, so no item is dropped, lost or copied. It has no options, asks no protection and takes nothing from
`engine.budget.targets`. `/glintwork explain` says why it moved nothing.

`armor_wear` loads, acts and leaves players alone as `disarm` does, except that it moves no item: under `melee_hit`
and `projectile_hit` only, never with `on-generated: true`, and only on the player a hit that stands struck. It
picks one piece at random among the pieces the player wears whose item group `pieces` names and takes `amount`
durability from it, rounded to a whole number, through the server's own wear of armor: Unbreaking may spare some or
all of it, a plugin may cancel it, and a piece worn out breaks as from any wear. A piece without durability, an
unbreakable piece and the item a gliding player glides with are never picked. It leaves alone a hit a shield
blocks, a player in creative or spectator mode, a non-player character, every entity that is no player and a holder
their own arrow struck, and wears a player with a container open or an item on the cursor, also on a hit that would
kill. It asks no protection and takes nothing from `engine.budget.targets`. `/glintwork explain` says why it wore
nothing.

`xp_steal` loads, acts and leaves players alone as `armor_wear` does, and asks more of the holder: a player in
survival or adventure mode that is no non-player character, so a mob, a creative player and a Citizens character
move nothing. It moves `points` experience points, rounded to a whole number, from the player a hit struck to the
holder, counted as the game counts them: a player with fewer points gives what they have, and a holder near the
most points Glintwork counts takes only what fits, so the holder gains exactly what the other player loses. It
writes the level and the bar of both players, each only when it still reads what it read before the move, and never
through the server's way of giving experience, so Mending repairs nothing with the points. A player above level
21863 moves nothing. It asks no protection and takes nothing from `engine.budget.targets`. `/glintwork explain`
says why it moved nothing.

| Option | Effect | Default | Does |
| --- | --- | --- | --- |
| `at` | `area_push` | `self` | The centre: `self`, `victim` or `attacker`. The entity at the centre is pushed away from the holder, the others away from the centre |
| `radius` | `area_push` | `3` | How far from the centre it reaches, from 1 to 16 blocks |
| `power` | `area_push` | `0.7` | The speed away from the centre, in blocks a tick, from 0 to 10. `0.7` is about a hit with Knockback I |
| `lift` | `area_push` | `0.4` | The upward speed, in blocks a tick, from 0 to 10 |
| `foes` | `area_push` | `hostile` | `hostile` or `all`, as in [Who Boom and Lightning reach](#who-boom-and-lightning-reach) |
| `potions` | `friends_potion` | required | The helpful potion effects, such as `speed` or `regeneration` |
| `level` | `friends_potion` | `{base: 1, per-level: 1}` | The level of the potion effects, from 1 to 256: the level of the enchantment unless set |
| `duration` | `friends_potion` | required | How long they last, 1 hour at most |
| `duration-per-level` | `friends_potion` | `0s` | What each level above the first adds to the duration |
| `radius` | `friends_potion` | `8` | How far from the holder a friend may be, from 1 to 16 blocks |
| `holder` | `friends_potion` | `false` | Whether the holder gets them too |
| `renew` | `friends_potion` | the duration | Gives a potion effect only to one who has this much or less of it left, at that level or higher, up to 1 hour. Without it, to one who has less than the duration left |
| `amount` | `damage_per_friend` | `0.5` | What each friend adds to the hit, in half hearts |
| `radius` | `damage_per_friend` | `8` | How far from the holder a friend may be, from 1 to 16 blocks |
| `most` | `damage_per_friend` | `8` | The most friends that count, from 1 to 16 |
| `factor` | `kill_xp` | required | What the XP of the death is multiplied by, from 1 to 100 |
| `players` | `kill_xp` | `false` | Whether the XP of a player killed is multiplied too |
| `most` | `kill_xp` | `1000` | The most XP points it adds to one death, from 1 to 100000 |
| `step` | `rage` | `{base: 0.1, per-level: 0.05}` | What each hit built adds to the multiplier of the later hits, from 0 to 1 |
| `hits` | `rage` | `5` | The most hits that build rage, from 1 to 10 |
| `idle` | `rage` | `5s` | How long rage lasts after the last hit that built it, from 1 second to 1 minute |
| `foes` | `rage` | `hostile` | `hostile` or `all`: whose hits count, as the paragraph above says |
| `reset` | `rage` | `attacked` | Which damage to the holder ends rage: `attacked`, damage another entity deals, or `any`, any damage |
| `display` | `rage` | `action_bar` | Where rage shows: `action_bar`, above the hotbar, `boss_bar`, in a bar at the top of the screen, or `none`. Never in chat |
| `pieces` | `disarm` | `[armor]` | The item groups of the pieces it may take, such as `armor` or `helmet`. A piece with Curse of Binding and the item a gliding player glides with are never taken |
| `amount` | `armor_wear` | `5` | The durability it takes from the piece before Unbreaking, from 1 to 1000, rounded to a whole number |
| `pieces` | `armor_wear` | `[armor]` | The item groups of the pieces it may wear, such as `armor` or `helmet`. A piece without durability, an unbreakable piece and the item a gliding player glides with are never worn |
| `points` | `xp_steal` | `5` | The experience points it moves, from 1 to 1000, rounded to a whole number |

### Kills and deaths

- **Headless.** A sword kill may drop the head of the mob or player killed: 10% of the kills at level I and 10%
  more with each level, so half of them at level V.
- **Decapitation.** The same on an axe.
- **Inquisitive.** A sword kill may make a mob drop more XP: twice as much at level I and once more with each
  level, so six times as much at level V. It takes effect on half of the kills at level I, three in four at level
  II and every kill from level III.
- **Recover.** On armor, every kill gives the wearer Absorption I (2 hearts) for 10 seconds and Regeneration II for
  5 seconds, whether a mob or a player was killed. On several pieces it gives them once per kill.
- **Charge.** On a sword, killing a player gives the killer and their friends within 8 blocks Speed II for 5
  seconds at level I and 2 seconds more with each level, so 13 seconds at level V. Killing a mob gives nothing.
- **Revenge.** On a sword, the death of the holder, from any cause, gives their friends within 8 blocks of where
  they fell Speed I, Regeneration I and Haste I for 10 seconds. The holder and the killer get nothing.
- **SelfDestruct.** On armor, when a player kills the wearer, a blast where the wearer fell deals 5 damage (2.5
  hearts) to the hostile mobs and players within 3 blocks, the killer too when within 3 blocks, at every level. On
  several pieces it blasts once.

The head is the one `heads.yml` lists for the entity killed: a zombie head for a zombie, a husk, a drowned or a
zombie villager, a skeleton skull for a skeleton, a stray, a bogged or a parched, a wither skeleton skull for a
wither skeleton, a creeper head for a creeper, a piglin head for a piglin or a piglin brute, a dragon head for the
ender dragon and, for a player, a player head with their name and skin. Every other entity drops none, a zombified
piglin included. A wither skeleton drops its skull at `odds: 25`, a quarter of the chance, so in 12.5% of the kills
at level V. A death drops at most one head, also when two enchantments ask for one, and none when its drops already
hold that head, such as the skull a wither skeleton drops by itself or the head the blast of a charged creeper
knocks off. A kill is a death the server credits to the player, also when the last damage came from an enchantment,
such as the lightning of Paralyze. The head joins the drops at the HIGH priority of the death event, so a graves
plugin that collects the drops later keeps it with the rest, and one that collects them earlier leaves it at the
body. Under keepInventory it still drops at the body. A plugin that cancels the death takes the head away with it,
and armor stands and mannequins never drop one. To change which entities drop a head and at what odds, edit
`heads.yml` and run `/glintwork reload`.

Inquisitive adds at most 1000 points to one death, so a drop of 500 points becomes 1500 at level V, not 3000. A
player killed drops their usual XP; set `players: true` in the file to multiply it too. A death that drops no XP
still drops none, and Inquisitive and another `kill_xp` on one death do not add up: the one that gives the most XP
counts. A plugin that cancels the death takes the extra XP away with it.

Recover and Charge answer every kill the server credits to the player, also when the last damage came from an
enchantment, and Revenge answers every death of its holder: a fall, lava, a mob or a player. They give their potion
effects only once the death stands: a plugin that cancels the death, as a mob stacker or a minigame that revives
players does, leaves everyone without them. Destroying an armor stand or a mannequin gives nothing. A player who
kills themselves, such as with their own arrow, starts no kill, so Recover and Charge give nothing for it.

Around the wearer, SelfDestruct reaches and spares whom Boom and Lightning do around the landing spot (see
[Who Boom and Lightning reach](#who-boom-and-lightning-reach)), with the wearer in place of the shooter: statues,
the wearer's pets and mount, friends, whatever stands behind a block, and villagers, animals, other players' pets
and named or leashed mobs are spared, a friend who killed the wearer included. Mobs that were attacking the wearer
get no exception, since the server stops reporting what a mob attacks once the wearer has died. With `foes: all` in
the file it reaches villagers and animals too. Every entity it reaches takes real damage with the wearer as the
attacker, so protection plugins decide for it, and takes one of `engine.budget.targets`. The blast is only a look:
it breaks no block, starts no fire and leaves every item, dropped or in a frame, where it lies. A death from damage
an enchantment deals on its own, such as Cactus, Paralyze or Boom around the entity struck or another blast, sets
off no blast, so blasts never chain; damage an enchantment adds to the killing hit, such as the share of Paralyze
or Boom on the entity struck, counts as that hit. A death the server credits to no player sets off nothing, nor
does a death the wearer caused, such as by their own arrow.

On Folia, a killer in a part of the world another thread runs gets the kill on its own thread once the death
stands, and is not the `attacker` of the death. Recover and Charge give their potion effects then, but Headless,
Decapitation and Inquisitive change no drop and no XP, since the death has dropped them by then, and
`/glintwork explain` says so. SelfDestruct still blasts around the wearer and never reaches that killer. A killer
who died or left the server first gets nothing. The Combat section of `/glintwork diagnostics` counts both cases;
see [Diagnostics](#diagnostics).

### Lightning and pushes

- **Paralyze.** A sword hit may give the victim Slowness I and Mining Fatigue I for 3 seconds, show a lightning
  bolt on it and deal 5 damage (2.5 hearts) to the hostile mobs and players within 2 blocks of it, knocked away
  from the victim. The victim takes the 5 as part of its own hit, with one knockback, when it is a player, a mob
  attacking the holder or, for a player holder, a hostile mob, also when it is named, leashed or a friend. A
  villager gets the potion effects and the bolt only, and so does an animal, a golem or another player's pet that
  does not attack the holder.
- **StormCaller.** Armor hit in melee may show a lightning bolt on the attacker and deal 5 damage to it, knocked
  away from the wearer, and to the hostile mobs and players within 2 blocks of it, knocked away from the attacker.
  An arrow, a trident, an explosion, Thorns, fire, a fall and magic set nothing off. On several pieces it strikes
  once per hit, at its highest level.
- **BattleCry.** An axe hit may push the hostile mobs and players within 3 blocks of the holder away from the holder
  at 0.7 blocks a tick and 0.4 up, about as far as a hit with Knockback I. The victim is pushed too, without asking
  protection plugins, when it is a player, a mob attacking the holder or, for a player holder, a hostile mob, also
  when it is named, leashed or a friend.

Around the victim or the attacker, Paralyze and StormCaller reach and spare whom Boom and Lightning do around the
landing spot (see [Who Boom and Lightning reach](#who-boom-and-lightning-reach)), with the holder in place of the
shooter: the holder, statues, the holder's pets and mount, friends, whatever stands behind a block, and villagers,
animals, other players' pets and named or leashed mobs that do not attack the holder are spared. With `foes: all`
in the file they reach villagers and animals too. Every entity they reach besides the victim takes real damage with
the holder as the attacker, so protection plugins decide for it, and takes one of `engine.budget.targets`. The bolt
of Paralyze and StormCaller is only a look: it sets no fire, powers no lightning rod and scrapes no copper, and no
creeper, pig, villager or mooshroom changes. Players nearby still hear its thunder; set `look: none` in the file to
show no bolt. The damage StormCaller deals starts no StormCaller, so two wearers never strike each other back and
forth.

Around the holder, BattleCry pushes whom Paralyze and StormCaller strike around the victim or the attacker, and
leaves whom they spare. With `foes: all` in the file it pushes villagers and animals too. Every entity it pushes
besides the victim is pushed only when protection allows moving it (see [Protection](#protection)), and takes one of
`engine.budget.targets`. The push sets the speed of each entity on its next tick, so for the victim it takes the
place of the sideways knockback of the hit, a sprinting hit included, and knockback resistance does not lessen it.

### Friends nearby

- **Leadership.** On armor, a melee hit by the wearer may deal 0.5 more damage (a quarter heart) for each friend
  within 8 blocks of the wearer, counting at most 8 friends, so at most 4 more (2 hearts). An arrow or a trident
  sets nothing off. On several pieces it adds once per hit, at its highest level.

Only friends count, by default the players on the wearer's scoreboard team with friendly fire off (see
[Friends](#friends)), so for a player on no team Leadership adds nothing, and `/glintwork explain` says why. Players
in spectator mode, players the wearer cannot see, players who cannot see the wearer and the victim of the hit never
count. What Leadership adds is not multiplied by `damage_multiply` or `rage`, as with `damage_add`.

Charge and Revenge count friends the same way, within 8 blocks of the killer or of where the holder fell, and give
each friend the potion effects once, taking one of `engine.budget.targets` for each friend given one. Charge gives
the killer Speed too, through `holder: true` in its file, without taking from the budget. A friend who already has
as much of an effect keeps theirs. For a player on no team, Charge speeds up the killer alone and Revenge gives
nothing, and `/glintwork explain` says why. They never give to the player killed or to the killer of the holder,
even a friend.

### Hits on players

- **Disarmer.** A sword hit on a player may move one of the armor pieces they wear, picked at random, into a free
  slot of their inventory: 5% of the hits at level I and 1% more with each level, so 7% at level III.
- **Disorder.** A sword hit on a player may shuffle their hotbar, on 1% of the hits: each of the nine slots takes
  the item of another, the slot in their hand included, so what they hold changes unless the slot it takes from is
  empty too or holds the same item.
- **DemonForged.** An axe hit on a player may wear down one of the armor pieces they wear, picked at random: 5
  durability at level I and 5 more with each level, so 25 at level V, on 10% of the hits at level I and 5% more
  with each level, so 30% at level V.
- **SkillSwipe.** A sword hit on a player may move 5 of their experience points to the attacker at level I and one
  more with each level, so 9 at level V, on 5% of the hits at level I and 5% more with each level, so 25% at level
  V.

Disarmer, Disorder, DemonForged and SkillSwipe act only on the player a hit struck, and only once the hit stands:
never on an armor stand, a mannequin, a mob, a villager or a non-player character such as a Citizens shopkeeper,
and never on anyone nearby. Protection plugins decide on the hit itself: a hit that a plugin or a region cancels
changes nothing, and a hit that stands is not checked again for the player it struck (see
[Protection](#protection)). Friends are not spared. None of the four ever drops an item: Disarmer and Disorder move
items only inside the player's own inventory, DemonForged wears a piece down as the server wears armor, and
SkillSwipe moves points from one bar to the other. A mob that holds a Disarmer, Disorder or DemonForged weapon
while `engine.mobs` is on uses it on players too; SkillSwipe needs a player holder.

The piece goes into the first empty slot of the main inventory, then of the hotbar, never into the slot in the
player's hand, where a right click would put it straight back on. With no free slot the piece stays on, so Disarmer
never drops or loses an item. Only the `armor` item group counts, so a carved pumpkin, a head and an elytra stay
on, and so does a piece with Curse of Binding. Disarmer leaves alone a hit a shield blocks, a hit that would kill,
a player in creative or spectator mode, a player with a container open or an item on the cursor or in the crafting
grid, a non-player character such as a Citizens shopkeeper, and every entity that is no player, armor stands and
mannequins included.

Disorder leaves the off hand as it is, so a shield or a totem there keeps working, and the slot the player holds
stays selected. Drawing a bow, loading a crossbow, eating or anything else done with the main hand stops, as when
the player picks another slot. Nothing is dropped, lost or copied. Disorder leaves alone whom Disarmer leaves
alone, so a hit that would kill shuffles nothing and a totem in the main hand still saves the player.

DemonForged wears the piece as the server wears armor, so Unbreaking lessens the wear as it does for any hit, and a
piece worn out breaks as from any wear. An unbreakable piece is never picked, and only the `armor` item group
counts, so an elytra, a carved pumpkin and a head are not worn. DemonForged leaves alone a hit a shield blocks, a
player in creative or spectator mode, a non-player character and every entity that is no player. It moves no item,
so it also wears a player with a container open, and a hit that would kill still wears the piece.

SkillSwipe moves points and makes none: the attacker gains exactly what the other player loses, counted as the game
counts them, and a player with fewer points gives what they have. The points go onto the attacker's bar, never into
Mending, and no experience change event fires for them. The attacker must be a player in survival or adventure
mode, so a mob, a creative player and a non-player character move nothing. SkillSwipe leaves alone a hit a shield
blocks, a victim in creative or spectator mode, a non-player character and every entity that is no player. It moves
no item, so it also moves the points of a player with a container open, and a hit that would kill still moves them.

### Rage

- **Rage.** On a sword, every hit that stands and hurts a foe builds rage, and each later hit deals more damage:
  10% more for each hit built at level I, 15% at level II and 20% at level III, for up to 5 hits, so 1.5, 1.75 or 2
  times the damage from the sixth hit on. The first hit deals its usual damage.

A foe is a player, a hostile mob or a mob attacking the holder, also when it is named or leashed. Hits on armor
stands, mannequins, the holder's pets and mount, and villagers, animals and golems that do not attack the holder
neither use nor build rage, so a display room, a trading hall or an animal pen never charges it; with `foes: all`
in the file villagers and animals count too. A hit a shield or full resistance stops, a hit a plugin or a region
cancels, a dodge of Maneuver and the damage an enchantment deals, such as Paralyze around the victim, neither use
nor build it. Rage multiplies the damage of the hit itself, not what other enchantments add to it, such as the
share of Paralyze or what Leadership adds.

Rage belongs to the player, not to the sword, so switching items keeps it and two swords with Rage share it, each
with its own numbers. It ends 5 seconds after the last hit that built it, when damage another entity deals takes
health or absorption from the holder, such as a hit, an arrow, an explosion or Thorns, and when the holder dies,
changes world or leaves the server. Fall, fire, lava, poison and damage the holder causes themselves leave it; set
`reset: any` in the file to end it on any damage. A teleport within a world keeps it.

Rage shows above the hotbar after each hit that builds it, such as `Rage x1.1 (1/5)` after the first hit at level
I, and `Rage lost` shows there when damage ends it; `combat.rage.bar` and `combat.rage.lost` in `lang/en.yml` write
these lines. Set `display: boss_bar` in the file to show it in a red bar at the top of the screen instead, which
fills with each hit and hides when rage ends, or `display: none` to show nothing. Rage never writes in chat. A mob
that holds a Rage sword while `engine.mobs` is on uses it too, counting its hits on players and on mobs attacking
it, and is shown nothing. `/glintwork explain` shows what rage did to each hit.

### Diagnostics

`/glintwork diagnostics` has a Combat section after the Projectiles section, with these lines in order:

- **Kills and deaths:** Heads added, Deaths given extra XP, Extra XP points, Kills handled after the death, Far
  kills lost and Deaths revived after a change. Kills handled after the death counts the kills of a killer in
  another part of the world on Folia, Far kills lost those whose killer left or died first, and Deaths revived
  after a change the deaths a plugin cancelled after a head or extra XP was added.
- **Hits on players:** Disarm, Hotbar shuffle, Armor wear and XP steal, each with what the effect did and the
  hits it left alone.
- **Rage:** Holders with rage, Hits that built rage, Hits rage made stronger, Hits rage left alone, Hits that dealt
  no damage, Rage ended by damage, Rage ended after idle time, Rage ended by death, world change or leaving and
  Rage bars shown. Holders with rage and Rage bars shown count the rages and bars there are now.

### Known limits

The combat enchantments have these limits:

- An enchantment on several items tests its conditions only on the item that holds its highest level, so a
  condition only another of those items meets does not count; see [When effects run](#when-effects-run).
- A mob stacker that cancels a death and drops the loot itself, as for one mob of a stack, leaves that death
  without a head, extra XP and the effects of `kill` and `death` when it cancels before Glintwork handles the
  death, at the HIGH priority of the death event. One that cancels later and drops the loot and XP the event holds
  drops the head and the extra XP Glintwork added, while the waiting effects of `kill` and `death` do not run, and
  `/glintwork diagnostics` counts the death under Deaths revived after a change. A stacker that multiplies the
  drops of a death after Glintwork added a head may multiply the head too.
- A graves plugin that empties the inventory of a player who died before Glintwork handles the death, at the HIGH
  priority of the death event, leaves nothing for `death` to read, so Revenge and SelfDestruct do nothing, and a
  head Headless or Decapitation adds for that death drops at the body instead of going into the grave. Whether
  common graves plugins do so is untested.
- SelfDestruct cannot tell which mobs were attacking the wearer, since the server stops reporting what a mob
  attacks once the wearer has died, so it spares a named or leashed mob, an iron golem or a tamed wolf that was
  attacking the wearer, as it spares them when they were not.
- On Folia, a killer in a part of the world another thread runs changes no drop and no XP, so Headless,
  Decapitation and Inquisitive do nothing for that kill; see [Kills and deaths](#kills-and-deaths).
- Under keepInventory a head still drops where the player died, while the rest of the inventory is kept.
- A non-player character of a plugin such as Citizens is a player to the kill and death enchantments, so killing
  one may drop a player head or give Charge's Speed. This is untested.
- BattleCry's push takes the place of the sideways knockback of the hit, so a sprinting hit, or Knockback another
  plugin put on the axe, knocks the victim no farther than the push, and knockback resistance does not lessen it.
- StormCaller worn in an AFK spot of a mob farm kills the mobs with the wearer's credit, so they drop the XP and
  the loot of a player kill, as with Thorns, up to `engine.budget.targets` mobs a strike.
- An entity hurt in the last half second, such as an attacker the wearer just hit, takes from Paralyze, StormCaller
  and SelfDestruct only the part of their 5 damage above what it took then, as for any two hits in quick
  succession, and often nothing.
- Each entity BattleCry pushes besides the victim is checked, under the default
  `protection.unhooked-pvp-check: probe`, with a zero-damage probe (see [Protection](#protection)), which
  combat-tag plugins may count as a hit between the holder and a player pushed.
- The lightning bolt of Paralyze and StormCaller is only a look but still thunders for the players nearby, often in
  a busy fight or a mob farm. `look: none` in the file shows no bolt and plays no thunder.
- Leadership, Charge and Revenge find friends only through scoreboard teams, and Glintwork reads no party, clan or
  faction plugin. On a server where no team makes friends (see [Friends](#friends)), Leadership and Revenge do
  nothing and Charge speeds up the killer alone.
- On Folia, the entities and friends near a fight in a part of the world another thread runs are left out, and
  `/glintwork explain` says so.
- Disorder moves an item another plugin keeps in a hotbar slot, such as a lobby compass or a menu item, as it moves
  any other.
- A piece Disarmer moves still protects against the hit that moved it, because the server counted the armor before
  Glintwork acts, and it takes none of that hit's wear.
- SkillSwipe writes the level and the bar directly, so no experience change event fires. The server fires its level
  change event on the player's next tick when the level changed, so jobs and skills plugins that count experience
  gained see only that.
- Only Curse of Binding keeps a piece from Disarmer; a datapack enchantment that keeps armor on the same way is not
  read.
- A mob that holds a Disarmer, Disorder, DemonForged or Rage weapon while `engine.mobs` is on reaches players in a
  WorldGuard region that denies `pvp` but lets mobs hurt players, as every hit enchantment a mob holds does. Set
  `engine.mobs: false` to keep them to players.
- A player on a modified client who fights with a container open is never disarmed or shuffled; a vanilla client
  cannot attack with a container open.
- Two enchantments of your own that both use `rage` on one weapon each multiply the hit and each build rage.
- Damage another plugin deals as the player's own attack, such as a skill of a skills plugin, starts `melee_hit` as
  a hit does, so Rage multiplies it and it builds rage, as it may start any other hit enchantment. Which plugins do
  so is untested.
- A foe's Thorns, or Cactus on its armor, ends the holder's rage when it hurts the holder, as damage another entity
  deals does under `reset: attacked`.
- Rage counts every hit that hurts a foe, charged or not, so quick clicks across a crowd of mobs build it to the
  full 5 hits in five clicks.
- Another plugin that writes above the hotbar, such as a skills plugin, takes turns with the rage line there; set
  `display: boss_bar` or `display: none` in the file.
- Whether an ender dragon kill drops its head, where the head lands and whether Inquisitive multiplies its XP is
  untested.

## Movement and auras

Nursery, Implants and HellForged act while the wearer moves, Commander and Angel give potion effects to the friends
near the wearer, and Blizzard, AcidRain, SandStorm, Radiant and Intimidate are auras on the players near the wearer
who are not friends. All ten answer the `interval` trigger, a check once a second that runs only for a player who
wears or holds one of them; see [Checked each second](#checked-each-second).

Nursery, Implants and HellForged act only while the wearer moves on their own, as the `moving` condition tests (see
[Moving](#moving)), and HellForged repairs with the `repair` effect; see
[Nursery, Implants and HellForged](#nursery-implants-and-hellforged). Commander and Angel give their potion effects
with `friends_potion` (see [Commander and Angel](#commander-and-angel)), and the auras reach the players near the
wearer with `aura_potion` and `aura_fire` (see [Who auras reach](#who-auras-reach)). Their known limits are listed
under [Movement and aura known limits](#movement-and-aura-known-limits).

### Checked each second

`interval` fires once a second for each player who wears or holds, in a slot where it counts, an item with an
enchantment that answers it, such as armor in its armor slot or a sword in the main hand. Each such player has one
check, which runs on the player's own thread; on Folia that is the thread of the part of the world the player is
in. A player who wears or holds none has no check and costs nothing. The first check comes 1 to 2 seconds after the
item goes on, so the checks of many players spread over the ticks of a second.

What a player wears is read again on join, on respawn, on a change of world, on every change of equipment,
durability included, after `/glintwork reload`, and within two seconds after a deny permission changes, and each
read starts the check or stops it. The check stops when the last such item comes off, when its enchantment is
switched off or removed at a reload, when `glintwork.deny.<id>` withholds it, when the player leaves, and when
Glintwork stands by (see [Coming from CrazyEnchantments](#coming-from-crazyenchantments)). A check skips a player
who is dead or in spectator mode. Mobs, armor stands and mannequins never run `interval`, also with `engine.mobs`
on.

Each enchantment makes one attempt a check, at its highest level, as on every trigger: one chance roll, one
cooldown and one run (see [When effects run](#when-effects-run)). A `cooldown` counts for each wearer apart. When
every effect of an attempt changed nothing, such as an aura that reached no one or Commander with no friend near,
its cooldown is not used.

`interval` takes no options. It fires outside any event, so `on-generated` changes nothing under it. `moving` and
`repair` load under `interval` only: a file that uses them under another trigger is not loaded, and the console
says to move them under `trigger: interval`.

`/glintwork explain <player> <enchantment>` keeps these checks apart from the attempts of other triggers, so a key
checked every second never pushes the hits of a fight out of it. After the attempts it shows, under Checked each
second, the latest check of each `interval` trigger of that enchantment, and the last check that fired when that
came before it.

### Moving

`moving` holds when the wearer moved on their own since the check a second before:

- They moved at least `blocks`, 1 by default, from where they stood at that check, climbing and falling included.
- They steered: a movement key or jump was pressed at the check, they sprinted, glided or swam, or they turned the
  view by half a degree or more since the check before.
- They ride nothing: a horse, a boat, a minecart, a pig and a strider all count as riding.
- They turned the view within `turned-within`, 1 minute by default.
- They moved no more than 64 blocks, since a longer move counts as a teleport, in the same world. The first check
  after the check starts, such as on join, and the first in another world do not count.

So walking, running, swimming, climbing and gliding count, while standing still, riding, being carried by a water
stream or a bubble column without steering, and a key held down by a weight for more than a minute do not.
`/glintwork explain` names the first rule that failed. `moving` loads under `interval` only.

| Option | Condition | Default | Does |
| --- | --- | --- | --- |
| `blocks` | `moving` | `1` | The least distance since the check before, from 0.1 to 16 blocks |
| `turned-within` | `moving` | `60s` | How recently the view must have turned, from 1 second to 10 minutes. A player at the keyboard turns it often, a key held down by a weight does not |

### Nursery, Implants and HellForged

- **Nursery.** On armor, while the wearer moves, each check may heal half a heart: 5% of the checks at level I and
  5% more with each level, so 25% at level V. It rolls only while the wearer is under full health. On several
  pieces it tries once a check, at its highest level.
- **Implants.** On a helmet, while the wearer moves, each check may restore 1 food point at level I and 1 more with
  each level, so 5 at level V, on 5% of the checks at level I and 5% more with each level. It gives no saturation
  and rolls only while the food bar is under full.
- **HellForged.** On any item that wears out, while the wearer moves, each check may give durability back to every
  worn or held item that carries it in a slot where it counts: 1 point at level I and 1 more with each level, each
  item at the level it holds itself. The chance is 5% of the checks at level I and 5% more with each level, so 20%
  at level IV, rolled once a check at the highest level the player has.

HellForged repairs only the items that carry it: an item without it is never repaired, whatever else the player
wears, and it needs no other enchantment, Angel included. It leaves alone an unbreakable item, an item that has
lost no durability and the items of a player in creative or spectator mode, and it gives an item at most what it
has lost. It writes the durability of the item in its slot after reading again that the item there still carries
HellForged, so an item another plugin put in the slot in between is left alone. An armor stand, a mannequin or an
item frame holding a HellForged item repairs nothing.

A check that finds the wearer still, at full health, on a full food bar or with nothing to repair stops at that
condition and rolls no chance, and `/glintwork explain` names it.

### Commander and Angel

- **Commander.** On a helmet, each check gives the friends within 5 blocks of the wearer, one block more with each
  level, so 9 at level V, Haste I for 16 seconds.
- **Angel.** On armor, each check gives the same friends Regeneration I for 16 seconds, which heals half a heart
  every 2.5 seconds, as a potion of Regeneration does.

A friend is given the effect only once 11 seconds or less of it are left, as `renew: 11s` in the files says, so it
never runs out and its icon never blinks while they stay near, and it fades 11 to 16 seconds after they leave. A
stronger or longer effect a friend already has, such as Haste II from a beacon or one an armor piece gives while
worn, is kept and never sent again. They count friends as `friends_potion` does (see
[Combat effects](#combat-effects)): the players [Friends](#friends) makes friends, nearest first, never players in
spectator mode, players the wearer cannot see or players who cannot see the wearer. Each friend given something
takes one of `engine.budget.targets`. The wearer gets nothing, and a player without friends, such as one on no
team, gives nothing: `/glintwork explain` shows that check as `unchanged`, with the reason. Neither needs the
wearer to move, no other key needs Angel, and on several pieces each gives once a check, at its highest level. They
only help, so they ask no protection.

### Who auras reach

Blizzard, Intimidate, AcidRain, SandStorm and Radiant are armor that acts on the players within 3 blocks of the
wearer who are not friends, at most once every 5 seconds:

- **Blizzard.** Slowness I for 3 seconds.
- **Intimidate.** Weakness I for 3 seconds, 4 seconds at level II.
- **AcidRain.** Poison I for 4 seconds, which takes 1.5 hearts and never kills, on 5% of the checks at level I and
  5% more with each level, so 15% at level III.
- **SandStorm.** Blindness for 3 seconds, on 5% of the checks.
- **Radiant.** Fire for 2 seconds at level I and 1 second more with each level, so 4 seconds at level III.

The 5 seconds are the `cooldown: 5s` of each file, counted for each wearer and each key. A check that reached no
one does not use them, so an aura acts within a second of a player coming near. With the shipped `foes: players`,
an aura reaches players only: every other entity is passed over before anything about it is read, so a mob farm, a
trading hall or an animal pen next to a wearer costs nothing.

| Entity | `foes: players` (shipped) | `foes: hostile` | `foes: all` |
| --- | --- | --- | --- |
| Players in clear sight of the wearer who are not friends | yes | yes | yes |
| A mob attacking the wearer | no | yes | yes |
| Hostile mobs, neutral ones such as zombified piglins, piglins, endermen and spiders included | no | yes | yes |
| Villagers, animals, golems and other players' pets | no | no | yes |
| Mobs that are named, leashed, in a boat or a minecart, or converting, and hostile mobs kept from despawning, unless they attack the wearer | no | no | no |
| Friends (see [Friends](#friends)), players in creative or spectator mode, and players the wearer cannot see | no | no | no |
| Non-player characters, such as a Citizens shopkeeper, and players with `glintwork.bypass.aura` | no | no | no |
| Anything behind a block from the middle of the wearer | no | no | no |
| The wearer, the wearer's own pets, the mount they ride and the others on it | no | no | no |
| Armor stands and mannequins | no | no | no |
| Items, XP orbs, item frames, paintings, end crystals, boats, minecarts | no | no | no |

Each player an aura reaches asks protection first (see [Protection](#protection)): the rules there, then
`protection.unhooked-pvp-check`, so a player in creative mode is left alone, a plugin that cancels damage between
the wearer and the player stops it, and a WorldGuard region that denies PvP stops it on a player inside the region,
and on every player while the wearer stands inside it. Radiant then sets the player on fire through the server's
own fire event, which protection plugins can cancel too. The fire lasts as long as the server makes any fire last
on that player, so Fire Protection shortens it, and it is entity fire, which never spreads to blocks.

A player who already has as much of an aura is passed over before anything is asked: the same effect at that level
or higher with at least as long left, or, for Radiant, Fire Resistance, enough Fire Protection to burn for no time,
standing in water, rain or powder snow, which put fire out, or a fire that lasts as long already. The undead take
no poison, so with `foes: hostile` AcidRain passes them over. So an aura never sends its effect again while it
lasts, and two wearers of one aura near one player ask for that player once. Each entity an aura reaches takes one
of `engine.budget.targets` and gives it back when nothing changed, so players passed over never use up the budget
of others. Non-player characters and players with `glintwork.bypass.aura` are spared (see
[Commands and permissions](#commands-and-permissions)). `/glintwork explain` says how many players each check
spared, passed over and stopped, and why.

### Movement and aura options

`food_below` holds while the player's food level is under `food`, and never for a mob; it loads under any trigger.
`repairable` has no options: it holds when an item that carries the enchantment, worn or held in a slot where it
counts, has lost durability it can regain, for a player in survival or adventure mode, and loads under any trigger.
`repair` gives each such item `amount` at the level that item holds, at most what it has lost, and loads under
`interval` only. `aura_potion` gives the listed harmful potion effects and `aura_fire` sets on fire, as
[Who auras reach](#who-auras-reach) says; both load under any trigger and never run with `on-generated: true`.
`repair`, `aura_potion` and `aura_fire` report that they changed nothing when they repair or reach nothing (see
[When effects run](#when-effects-run)).

| Option | Condition or effect | Default | Does |
| --- | --- | --- | --- |
| `food` | `food_below` | required | The food level it must be under, from 1 to 20; a full food bar is 20 |
| `amount` | `repair` | required | The durability each item regains at the level it holds, from 1 to 1000, rounded to a whole number |
| `potions` | `aura_potion` | required | The harmful potion effects, such as `slowness` or `poison`. A helpful effect, an instant one or an omen is refused when the file loads |
| `level` | `aura_potion` | `{base: 1, per-level: 1}` | The level of the potion effects, from 1 to 256: the level of the enchantment unless set |
| `duration` | `aura_potion` | required | How long they last, 1 hour at most |
| `duration-per-level` | `aura_potion` | `0s` | What each level above the first adds to the duration |
| `radius` | `aura_potion` | `3` | How far from the wearer it reaches, from 1 to 16 blocks |
| `foes` | `aura_potion` | `players` | `players`, `hostile` or `all`, as in [Who auras reach](#who-auras-reach) |
| `duration` | `aura_fire` | required | How long the fire lasts, 5 minutes at most; Fire Protection shortens it as it shortens any fire |
| `duration-per-level` | `aura_fire` | `0s` | What each level above the first adds to the duration |
| `radius` | `aura_fire` | `3` | How far from the wearer it reaches, from 1 to 16 blocks |
| `foes` | `aura_fire` | `players` | `players`, `hostile` or `all`, as in [Who auras reach](#who-auras-reach) |

### Movement and aura diagnostics

`/glintwork diagnostics` has a Movement and auras section after the Combat section, with these lines in order:

- **The check each second:** Interval tasks, Interval tasks ended and Interval checks. Interval tasks counts the
  players whose check runs now and the checks started, Interval tasks ended why a check stopped (nothing left to
  run, the player left or died, standby, found stopped or an error), and Interval checks the checks run and those
  skipped because the player was dead or in spectator mode.
- **Repairs:** the items `repair` gave durability back to, the points it gave, and the items that carry its
  enchantment it left as they were: undamaged, unbreakable, changed before the repair, or held by a player in
  creative or spectator mode.
- **Auras:** Aura runs, with the runs that reached nobody, and Aura targets: the entities an aura changed, those
  that already had as much of it or could not take it, those protection stopped it on, those the server or a plugin
  refused it for, and the non-player characters and players with `glintwork.bypass.aura` it spared.
- **Flight:** Flight and Flight ended. Flight counts the players Wings lets fly now, the flights it gave, the enemy
  warnings, the moves it stopped at the border of the area and the landings whose fall damage it cancelled. Flight
  ended counts why a flight it gave ended: an enemy near, outside the area, the item off, a quit, taken by a
  plugin, or reset by the server at a respawn or a change of world or game mode.

### Movement and aura known limits

The movement and aura enchantments have these limits:

- `moving` needs a turn of the view within the last minute by default, so a player who travels without looking
  around, such as with a key held down, gets nothing from Nursery, Implants and HellForged after a minute.
- A macro or a modified client that walks and turns the view counts as moving, as a player at the keyboard does.
- Riding never counts as moving, horses included, so Nursery, Implants and HellForged do nothing on a long ride.
- The chances are rolled once a second, not on each step as in CrazyEnchantments, so the pace differs.
- Only players run these enchantments: a mob, an armor stand or a mannequin wearing them does nothing, also with
  `engine.mobs` on.
- Under the default `protection.unhooked-pvp-check: probe`, each player an aura reaches is checked with a
  zero-damage probe (see [Protection](#protection)), which combat-tag plugins may count as a hit between the wearer
  and that player each time the aura acts.
- A player in a WorldGuard region that denies PvP, or a wearer standing in one, makes the probe fail, and
  WorldGuard tells the wearer that PvP is off there. A cancelled probe for an aura is kept for 30 seconds, so the
  message comes about once every 30 seconds for each such player near the wearer, and an aura can stay off a player
  for up to 30 seconds after they leave the region. `deny` stops every aura on other players.
- Glintwork does not read WorldGuard's `pvp` flag itself, and whether that flag stops an aura between two connected
  players is untested; see [Tested protection plugins](#tested-protection-plugins).
- With `protection.unhooked-pvp-check: allow`, auras reach players in regions that deny PvP; Glintwork logs a
  warning at startup when WorldGuard is hooked.
- The probe answers of every effect share 4096 places, and a cancelled answer for an aura keeps its place for 30
  seconds; while every place is taken, an effect that needs a new probe is stopped.
- On Folia, the auras, Commander and Angel never reach a player in a part of the world another thread runs, and
  `/glintwork explain` says so.
- Commander's Haste and Angel's Regeneration last up to 16 seconds after a friend walks away.
- Commander and Angel find friends only through scoreboard teams, and Glintwork reads no party, clan or faction
  plugin.
- Members of a scoreboard team with friendly fire on are not friends by default, so auras reach them;
  `relations.scoreboard-teams: all` makes every team friends (see [Friends](#friends)).
- Radiant's fire hurts as any fire does, so a player who stays near a Radiant wearer, such as one AFK at a farm,
  keeps burning and may die; make them friends, or deny PvP there.
- HellForged repairs only the items that carry it, so the rest of a kit wears down as usual.
- A plugin that keeps a durability of its own on an item, as some custom item plugins do, is not read, so
  HellForged repairs only the server's durability of that item. This is untested.
- Implants sets the food level directly, as FeedMe and Nutrition do, so no food level change event fires and
  plugins that watch hunger do not see it.
- `/glintwork explain` keeps, for each key checked every second, only its latest check and the last that fired, for
  at most 32 such triggers a player.
- While CrazyEnchantments is on the server, Glintwork stands by and no check runs; the checks start again once
  CrazyEnchantments is removed and the server restarted.

## Ally summons

Tamer, Guards, Infestation, Necromancer and BeeKeeper are armor that calls allies when a mob or a player hits the
wearer in melee or with a projectile and the hit stands: wolves, iron golems, endermites and silverfish, zombies or
bees, which appear next to the wearer and fight the attacker. Each acts at most once every 30 seconds for each
wearer, and a hit that calls no ally does not use the wait. They call allies with the `summon` effect (see
[Ally options](#ally-options)), and their known limits are listed under [Ally known limits](#ally-known-limits).

- **Tamer.** 1 wolf, 1 more with each level, so 5 at level V, fights the attacker for 30 seconds. The wolves are
  wild and angry, not tamed, so no one can sit, feed, breed or keep them.
- **Guards.** 1 iron golem, 1 more with each level, so 3 at level III, fights the attacker for 30 seconds. They are
  not player-made golems, so they also fight players who are foes. They never attack creepers, as no iron golem
  does, and need room 3 blocks high next to the wearer.
- **Infestation.** 3 endermites and 3 silverfish, 3 more of each with each level, so 6 and 6 at level II, fight the
  attacker for 30 seconds. The silverfish never enter or break blocks. On Peaceful difficulty none comes.
- **Necromancer.** 2 zombies, 2 more with each level, so 6 at level III, fight the attacker for 30 seconds. They
  are adults that do not burn in daylight, break no doors, pick up nothing and never turn into drowned. On Peaceful
  difficulty none comes.
- **BeeKeeper.** 1 bee, 1 more with each level, so 2 at level II, stings the attacker once. A sting poisons on
  Normal and Hard difficulty, as a bee's does, and the bee goes right after; a bee that has not stung goes after 30
  seconds. Ally bees enter no hive, grow no crop and never call the bees of a farm.

Only a player in survival or adventure mode calls allies: a mob, an armor stand or a mannequin wearing these calls
none, also with `engine.mobs` on. Allies spawn without the random gear and traits of a natural spawn, are never
saved with the world, and each one takes one of `engine.budget.targets` from the hit that called it. Worn on
several pieces, each of these calls once, at its highest level.

### Who allies fight

Allies fight only the wearer's foes. The attacker whose hit called them is one. So, for 30 seconds, is each player,
hostile mob or mob that has the wearer as its target that hurts the wearer or one of the wearer's allies, or that
the wearer hits. An ally without a target takes on a new foe within 16 blocks of the hit that made it. Allies never
attack:

- the wearer, the wearer's own pets, the mount the wearer rides and the others on it;
- friends (see [Friends](#friends)), and the allies of the wearer and of friends;
- armor stands, mannequins and non-player characters, such as a Citizens shopkeeper.

A target that is not a hostile mob, such as a player, another player's pet or a villager, asks protection first, as
an aura does: the rules under [Protection](#protection), then `protection.unhooked-pvp-check`, so allies leave
alone a player in a WorldGuard region that denies PvP. An ally that picks a target it may not have, as a zombie
picks the nearest player, is turned away, and a hit by an ally on such a target is stopped. The wearer, friends and
the animals either of them tamed cannot hurt allies: such a hit is stopped too. `/glintwork explain` names why a
summon called fewer allies than its count, or none.

### When allies go

Each ally stays for the 30 seconds of its file's `lifetime`. It goes sooner, on the next tick, when the wearer
leaves the server, dies, goes to another world or goes into creative or spectator mode, and a bee goes on the tick
after its sting stands. Standby, a reload that turns an ally's enchantment off and disabling Glintwork remove
allies too. Allies are never saved, so none is left after a restart; a mob that still carries the mark of an ally,
such as after a crash, is removed when its chunk loads and at the next start.

An ally drops nothing and no XP when it dies, and its death starts no `kill` or `death` trigger. A kill by an ally
is not the wearer's kill either, so it starts no `kill` trigger of the wearer's.

`engine.allies.per-player` (16) caps the allies one player has out, from every enchantment together, and
`engine.allies.per-chunk` (24) the allies of every player called from any square of 3 by 3 chunks. A summon that
would pass a cap calls only as many as fit, and none once the cap is reached. `per-player` takes 1 to 64 and
`per-chunk` 1 to 256; another value is a mistake in `config.yml`, which keeps what it had in effect.

### Allies and player builds

Allies are kept from changing what players built:

- A silverfish enters no stone and wakes no infested block, a bee grows no crop, and a zombie breaks no door.
- Allies press no pressure plate, trip no tripwire, and trample no farmland or turtle egg.
- A bee enters no hive, and a hurt ally bee or zombie calls no other bee or zombie, so the bees of a farm and the
  zombies of a cave stay as they were.
- Allies ride nothing and nothing rides them, they go through no portal, and a teleport that would take one to
  another world is refused. A zombie never turns into a drowned.
- A right click on an ally does nothing, so no one leashes, names, feeds, tames, breeds, dresses, repairs or rides
  one, and allies pick up no item.
- The death of an ally drops nothing, plants no wither rose and spreads no sculk.

An ally appears on one of 8 spots 2 blocks around the wearer, at the height of the wearer's feet, one block up or
one block down: on the ground, out of liquid, with room for its body, and never inside the wearer. Each spot asks
protection as the wearer placing a mob there: allies appear only where the wearer may build, and through the
server's spawn event, which WorldGuard's `mob-spawning` and `deny-spawn` flags can stop. A refused spot is skipped
for the next, and when no spot is left, no ally comes and the wait is not used. On Folia only the spots in the part
of the world the wearer's thread runs are used.

### Ally options

`summon` calls allies of one kind next to the player who has the enchantment and sends them against the target, as
[Who allies fight](#who-allies-fight) says. It loads under `damage_taken`, `melee_hit` and `projectile_hit` only,
never runs with `on-generated: true`, and reports that it changed nothing when no ally came (see
[When effects run](#when-effects-run)).

| Option | Effect | Default | Does |
| --- | --- | --- | --- |
| `mob` | `summon` | required | The kind of ally: `wolf`, `iron_golem`, `zombie`, `silverfish`, `endermite` or `bee` |
| `count` | `summon` | required | How many allies appear, by level, from 1 to 16; each takes one of `engine.budget.targets` |
| `lifetime` | `summon` | `30s` | How long each ally stays, from 5 seconds to 2 minutes |
| `target` | `summon` | `attacker` | The entity the allies fight first |

### Ally summons diagnostics

`/glintwork diagnostics` has an Ally summons section after the Movement and auras section, with these lines in
order:

- **Allies alive:** the allies out now and the number of players they fight for.
- **Allies summoned** and **Allies not summoned:** the allies that came, by kind, and those that did not, by
  reason: the cap per player, the cap per chunk, Peaceful difficulty, no free spot near the wearer, protection, or
  a plugin that cancelled the spawn.
- **Allies removed:** why allies went: their lifetime ended, the wearer quit, died, changed world or went into
  creative or spectator mode, a bee stung, standby, a reload that turned their enchantment off, the plugin was
  disabled, the wearer was gone when the ally chose a target or hit, the ally was killed, or it left the world
  another way, as when its chunk unloaded.
- **Ally targets refused**, **Ally hits stopped** and **Hits on allies stopped:** the targets allies were kept
  from, the hits by allies that were stopped, and the hits on allies by their wearer or friends that were stopped.
- **Stray allies removed:** mobs that still carried the mark of an ally with no ally behind it, such as after a
  crash, removed when their chunk loaded or at the next start.

### Ally known limits

The ally enchantments have these limits:

- Allies do not follow the wearer: they fight where they appeared and go after 30 seconds, or when their chunk
  unloads.
- Village iron golems attack ally zombies, silverfish and endermites, which are hostile mobs, and the allies do not
  fight back, since such a golem is no foe of the wearer. An ally golem near villagers delays their own golem for
  up to 30 seconds.
- Guards golems never attack creepers, as no iron golem does.
- On Peaceful, Necromancer and Infestation call nothing, and allies of those kinds that are out when a world turns
  Peaceful vanish. On Easy a bee's sting does not poison.
- Endermite allies draw endermen, and an enderman that hits an ally becomes a foe.
- Allies ignore whoever hurts them unless that is a foe of the wearer, and call no other mob of their kind.
- A hit that kills the wearer still calls allies, and they go with the wearer's death.
- Kills by allies are not the wearer's: they start no `kill` trigger, and the death message names the mob.
- A plugin that stacks or merges mobs may merge allies.
- Under the default `protection.unhooked-pvp-check: probe`, each player, pet or other mob that is not hostile an
  ally goes for is checked with a zero-damage probe from the wearer (see [Protection](#protection)), which
  combat-tag plugins may count as a hit between the two.
- Ally targets refused climbs fast near zombie allies: a zombie keeps choosing the nearest player, often the
  wearer, and is turned away each time.
- On Folia, an ally whose wearer is in a part of the world another thread runs attacks no one until it goes, and an
  ally that such a thread runs when Glintwork is disabled stays until its chunk unloads or the next start.
- While CrazyEnchantments is on the server, Glintwork stands by and no ally is called.

## Wings

Wings is an enchantment for boots that lets a player in survival or adventure fly in the worlds and regions its
file lists. It answers the `interval` trigger, a check once a second for a player who wears it (see
[Checked each second](#checked-each-second)), with the `flight` effect (see [Wings options](#wings-options)). What
it did shows in the Flight lines of the diagnostics (see
[Movement and aura diagnostics](#movement-and-aura-diagnostics)), and its known limits are listed under
[Wings known limits](#wings-known-limits).

- **Where.** As shipped, Wings flies in the world named `world` only, so not in the Nether or the End. List other
  worlds or regions in `enchantments/wings.yml`; without a region plugin, a world list alone is enough. Each check
  asks protection whether flight is allowed where the wearer is (see [Protection](#protection)), and so does each
  block a flying wearer moves into.
- **Taking off.** Once a check allows it, the wearer may fly: a double jump takes off, as in creative. A player who
  may already fly, in creative or spectator mode or through another plugin such as `/fly`, gets nothing from Wings,
  and Wings never takes that flight away.
- **The border.** A flying wearer cannot fly out of the area: a move from a block where flight is allowed into one
  where it is not is refused, and the wearer stays in the air on the allowed side. To leave, land and walk out. A
  wearer who walks or falls out of the area without flying may fly no more from the first block outside it, and
  takes the fall damage of such a fall.
- **Enemies.** Another player who is not a friend (see [Friends](#friends)), in survival or adventure, within 25
  blocks and in clear sight of the wearer, is an enemy. A flying wearer sees
  `An enemy is near. Your flight ends in 3s.` above the hotbar, and the flight ends 3 seconds later, even if the
  enemy is out of sight by then; a wearer who is not flying may fly no more at once. While an enemy is near, Wings
  gives no flight, and it gives it again at the first check with none. A player a vanish plugin marks as vanished
  (EssentialsX, SuperVanish and PremiumVanish) and a non-player character, such as a Citizens shopkeeper, is no
  enemy. The rule is off where the world's `pvp` game rule is false, for a wearer with `glintwork.bypass.wings` set
  to true, and for a vanished wearer.
- **Landing.** When the flight Wings gave ends with the wearer in the air, because an enemy came near, the boots
  came off, the game mode changed or Glintwork stood by, the fall damage of that landing is cancelled. A player who
  quits in the air while Wings lets them fly lands without damage after the next join. The cushion lasts until the
  wearer lands, in water, on a ladder or on the ground, and at most 30 seconds from the first move after the flight
  ended.

Glintwork marks the flight it gave in the player's data and takes away only that flight. A plugin that turns flight
off while Wings' flight stands wins: Wings gives that player no flight until the boots come off. A respawn and a
change of world or game mode are not counted as such a plugin, so the fly reset of EssentialsX at a change of world
does not stop Wings in the next world. Wings never cancels a take-off, so a plugin that blocks flight in combat
still blocks it.

The lines `movement.flight.warning`, `movement.flight.ended` and `movement.flight.left` of `lang/en.yml` show above
the hotbar when an enemy comes near a flying wearer, when the flight ends because of it, and when it ends because
the wearer may not fly there. An empty line shows nothing.

### Wings and player builds

Wings changes no block, and asks protection for each place it lets a player fly:

- **A claim next to the area.** A flying wearer is held at the border of the area, so Wings never carries a player
  over a claim wall or into a claim outside the area. Only a wearer who stops flying above the border and falls
  past it comes down on the other side, with the fall damage of that fall.
- **A build over lava or the void at the border.** A flying wearer is held in the air on the allowed side rather
  than dropped.
- **Spawn and other shared regions.** List them in `regions`; `<world>:<id>` names the region of one world only, so
  a player who may create regions, as with `/rg claim`, cannot fly by naming a region of another world after a
  listed one.

### Wings options

`flight` loads under `interval` only. The trigger that holds it takes no `chance`, `cooldown` or `conditions`, so
each check runs, and an enchantment holds one `flight` effect at most: a file that sets one of those or holds a
second `flight` is not loaded, and the console says what to remove. It never runs with `on-generated: true`, and
reports that it changed nothing on a check that gave and ended no flight (see
[When effects run](#when-effects-run)).

| Option | Effect | Default | Does |
| --- | --- | --- | --- |
| `worlds` | `flight` | `[]` | The worlds where the wearer may fly, by name; `*` stands for any run of characters, so `['*']` is every world. Wings ships `[world]` |
| `regions` | `flight` | `[]` | The WorldGuard regions where the wearer may fly, by id, or as `<world>:<id>` for the region of that world only, compared without regard to case |
| `enemy-radius` | `flight` | `25` | How far from the wearer, from 0 to 64 blocks, an enemy ends the flight; `0` turns the enemy rule off |
| `warning` | `flight` | `3s` | The time from the warning to the end of the flight, 30 seconds at most; `0s` ends it at once |

### Wings known limits

Wings has these limits:

- Enemies are looked for once a second, so a wearer may fly for up to a second after an enemy comes into sight.
- WorldGuard's `pvp` flag is not read: an enemy in a region that denies PvP still ends the flight. Only the world's
  `pvp` game rule turns the rule off.
- A plugin that lets a player fly while Wings' flight stands cannot be told apart from Wings, so that flight ends
  too when Wings' does, as when the boots come off. A vanish plugin that lets staff fly at `/vanish` is one such
  plugin.
- While Wings lets a player fly, that player takes no fall damage, as with any flight the server allows, also from
  a jump or a fall without flying inside the area.
- Regions where the wearer is an owner or member do not count by themselves, unlike the own territory of
  CrazyEnchantments' Wings: list each region by id. The Wings settings in CrazyEnchantments' `config.yml` are not
  read.
- A wearer held at the border is moved back, which the client may show as a small jump back.
- Whether the wearer is in the air when a flight ends, and when the landing comes, is read from the ground state
  the client reports, which the server reads fall damage by too.
- On Folia, a player in a part of the world another thread runs is no enemy.
- While CrazyEnchantments is on the server, Glintwork stands by: the flight Wings gave ends, with the landing
  cushioned, and Wings gives no flight. 

## Protection

Effects that reach an entity other than the one an enchantment hit ask first.

| What the effect does to another entity | How it is checked |
| --- | --- |
| Deals damage, including lightning on the entities nearby | Real damage from the player, so protection plugins see a normal attack and can cancel it. A friend is spared before any damage |
| Sets on fire | The server's own fire event from the player, which protection plugins can cancel |
| Gives a harmful potion effect, removes a helpful one, pushes, pulls or launches | The rules below |
| Calls allies that attack it | Each ally appears where the player may build, through the server's spawn event, and attacks only when the rules below let an aura of the player reach the target |

Effects on the entity a hit or a shot struck are not asked again: they run only after every plugin that may cancel
the hit (any priority up to HIGHEST, before or after Glintwork), and only when the hit stands. An enchantment whose
own `damage_cancel` cancelled the hit still runs its other effects, and asks for each of them on the entity it
struck, as for any other entity. Effects on the player who has the enchantment, healing, feeding, putting out fire,
helpful potion effects other than instant health, and removing potion effects none of which is helpful are never
asked, and they too run only when the hit stands or when the enchantment's own `damage_cancel` cancelled it (see
[When effects run](#when-effects-run)).

A harmful potion effect given, a helpful one removed, a push, a pull or a launch on another entity has no server
event, so Glintwork checks, in order:

1. The target is dead, invulnerable, or a player in creative or spectator mode: the effect stops.
2. Between two players: PvP is off in the world, or both are on a team with friendly fire off: the effect stops.
3. The target is a friend (see [Friends](#friends)): the effect stops.
4. `protection.unhooked-pvp-check` decides.

The first three rules also stop fire on another entity before its event fires, and for the fire of an aura, such as
Radiant's, `protection.unhooked-pvp-check` decides next, before the event.

| Key | Default | Does |
| --- | --- | --- |
| `protection.unhooked-pvp-check` | `probe` | `probe`, `deny` or `allow`: what decides when the rules above let an effect through |

- `probe` fires one damage event of 0 from the player to the target and lets the effect happen only when no plugin
  cancels it, so plugins that cancel damage between the two can stop it. A pair is probed at most once a second: an
  allowed answer is kept for one second and a cancelled one for five. A cancelled answer for an aura is kept for 30
  seconds, apart from the answers for other effects between the same two, which keep their five. Plugins that react
  to any damage event see the probe: combat tag plugins may tag both players, damage logs, quests and damage
  indicators may count it, and other plugins' on-hit abilities may run. A plugin that cancels it may tell the
  player why: WorldGuard sends its message that PvP is off here, and a claim plugin may send its own. On a
  WorldGuard server the probe also passes WorldGuard's check of the item in the player's hand, so blacklist rules
  that log or notify on item use can react. Glintwork's own enchantments ignore the probe.
- `deny` stops every such effect that reaches another entity. Choose it when the side effects of the probe matter
  more than auras and reflections.
- `allow` lets every such effect through. Glintwork does not read the pvp flag of WorldGuard regions itself, so with
  `allow`, regions that deny PvP do not stop these effects. Glintwork logs a warning at startup, and after a reload
  that sets it, when WorldGuard is hooked and this is `allow`.

An effect that comes from an arrow or a trident is judged on the entity the projectile struck, and the effects
around it on the entities near that place. Each entity Boom and Lightning reach besides the one struck is a damage
event from the player, as a hit is. So is each entity Paralyze and StormCaller reach besides the one a hit struck,
and each entity the blast of SelfDestruct reaches, with the holder as the attacker. BattleCry asks the rules above
before it pushes each entity besides the one a hit struck. Disarmer, Disorder, DemonForged and SkillSwipe act only
on the player a hit that stands struck, and Rage, Leadership, Headless, Decapitation, Inquisitive, Recover, Charge
and Revenge only change a hit or the drops of a death or give helpful potion effects, so none of them asks.
Blizzard, AcidRain, SandStorm and Intimidate ask the rules above for each player they reach, and Radiant asks them
and then fires the server's fire event for each; see [Who auras reach](#who-auras-reach). Nursery, Implants,
HellForged, Commander and Angel act only on the wearer, the wearer's own items or friends, and give only what
helps, so none of them asks. Sticky-Shot places its web with the server's place event for the player who shot,
holding a cobweb, so a region where the player may not build gets no web. Tamer, Guards, Infestation, Necromancer
and BeeKeeper spawn their allies only where the player may build, and through the server's spawn event, which
WorldGuard's `mob-spawning` and `deny-spawn` flags can stop; a refused spot is skipped for the next. An ally
attacks a player, another player's pet or a mob that is not hostile only when the rules above and
`protection.unhooked-pvp-check` let an aura of its owner reach it, since region plugins see an untamed mob and not
its owner. `/glintwork explain` names the reason for every effect that was stopped or dealt nothing.
`/glintwork diagnostics` shows whether WorldGuard is hooked, the check in use, whether WorldGuard's damage handlers
run before Glintwork's, and how often each kind of action was allowed or stopped.

### Tested protection plugins

| Plugin | Version | What was checked |
| --- | --- | --- |
| WorldGuard | 7.0.22 with WorldEdit 7.4.6, on Paper 26.3 | Glintwork hooks it at start. A block a player may not build on is not placed, and the `build`, `block-place`, `block-break` and `mob-spawning` flags stop the block and spawn actions of a mob. A reflected potion, damage and fire from or to an animal follow the `build` and `damage-animals` flags. Checked on a test server without a connected player |
| WorldGuard | 7.0.18 with WorldEdit 7.4.6, on Paper 26.1.2 | The same as 7.0.22 |

Not yet checked with a connected player: the `pvp` flag between two players, and the `mob-damage` and `invincible`
flags for a player who is hit. A protection plugin that is not in this table is untested, and Glintwork makes no
claim for it. WorldGuard does not run on Folia.

## Friends

Players on one scoreboard team count as friends when the team has friendly fire off. Effects that harm an entity
other than the one an enchantment hit spare friends: harmful potion effects given, helpful ones removed, fire,
pushes such as BattleCry's, pulls, launches, damage such as Cactus reflects, and lightning and area damage on the
entities nearby. The `friendly` condition holds when its target is a friend of the player with the enchantment.
Allies that Tamer, Guards, Infestation, Necromancer and BeeKeeper call never attack friends or their allies, and
friends cannot hurt them (see [Who allies fight](#who-allies-fight)).

To make two players friends:

    /team add red
    /team modify red friendlyFire false
    /team join red Alex
    /team join red Sam

| Key | Default | Does |
| --- | --- | --- |
| `relations.scoreboard-teams` | `friendly-fire-off` | `friendly-fire-off`, `all` or `off`: which teams make friends |

- `friendly-fire-off` counts a team only when its friendly fire is off. Nametag and tab list plugins often put the
  players of one rank on a shared team with friendly fire on; such teams make no friends. Players on a team with
  friendly fire off cannot hit each other, so a hit between them starts no enchantment, except Doctor's
  `projectile_friend` (see [Doctor and friends](#doctor-and-friends)).
- `all` counts every team.
- `off` reads no team, so no one is a friend.

Teams are read from the scoreboard the player has, which is the scoreboard the server reads for friendly fire. A
plugin that gives each player a scoreboard of its own, such as a sidebar plugin, decides which teams that player
has; `/team` changes only the main scoreboard. On Folia every player has the main scoreboard, but Folia has no
`/team` command and its API makes no new team, so the teams there are those the world's scoreboard already holds. A
mob, an animal or another entity that is not a player is a friend when a team holds it with the player, as
`/team join` does.

Lightning and area damage on the entities nearby skip players in spectator mode and players the player with the
enchantment cannot see. When a vanish plugin marks that player as vanished, they also skip players who cannot see
them. A player who hides other players is still struck. A player in spectator mode strikes no entity nearby. When a
mob has the enchantment, players a vanish plugin marks as vanished are skipped.

Around their centre, lightning and area damage never reach armor stands, mannequins, the player's own pets, the
mount they ride or the others on it, or an entity with a block between it and the centre. They leave mobs there that
are named, leashed, in a boat or a minecart, converting, or hostile and kept from despawning, unless the mob attacks
the player. Lightning strikes the entity a hit struck when it is the target, and area damage reaches a friend or such
a mob that a hit struck when `foes` reaches its kind. BattleCry pushes and spares as area damage does.

Doctor heals the friends an arrow or trident reaches; see [Doctor and friends](#doctor-and-friends).

Leadership, Charge, Revenge, Commander and Angel count only friends: Leadership adds to the wearer's hit for each
friend nearby, Charge gives the killer and the killer's friends nearby Speed, Revenge gives potion effects to the
friends near a holder who died, Commander gives the friends near the wearer Haste, and Angel gives them
Regeneration. For a player without friends, such as one on no team, Charge speeds up the killer alone and the
others do nothing, and `/glintwork explain` says why; see [Friends nearby](#friends-nearby) and
[Commander and Angel](#commander-and-angel).

`/glintwork explain` says when a friend was spared and when a relation could not be read. `/glintwork diagnostics`
shows whether teams are read, failed reads, and how often each relation was answered.

## Metrics

Glintwork sends pseudonymous usage statistics and error reports to FastStats, under a random server id:
the server and Java version, the player count, the number of enchantments, how often enchantments did something
and books were applied, whether messages follow each player's language, and errors Glintwork handled. It never
sends player names, addresses, items or the content of your files. Set `metrics.enabled: false` in `config.yml` to
turn it off.

## Build

```bash
./gradlew build
```

The jar is `build/libs/glintwork-<version>.jar`, and it is the only jar there. It carries its own copies of
[Taffy](https://alaz.so/taffy) and the metrics libraries, relocated under `so/alaz/glintwork/libs/`, so the
server needs no other jar.

| Module | Content |
| --- | --- |
| root | The plugin |
| `glintwork-api` | The public API, published to `https://repo.alaz.so/releases` as `so.alaz.glintwork:glintwork-api` with each release |

## License

MIT. See [LICENSE](LICENSE).
