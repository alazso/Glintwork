# Glintwork

Custom enchantments for Paper servers, built as an independent replacement for CrazyEnchantments.

**Requires Paper 26.1.2 (build 66 or newer) and Java 25.** A server on 1.21.x must update before it can run
Glintwork. Folia is supported.

## Status

In development toward the first public alpha, 0.1.0. No release exists yet: to try it, build the jar from this
repository (see [Build](#build)) and use it on a copy of your server, never on the live one.

## What works in 0.1.0

- **57 enchantments** with the levels, categories and chances of CrazyEnchantments: the potion effects of worn
  armor, the sword, axe and bow effects on a hit, and the armor effects on being hit.
- **Enchantment books.** A book holds an enchantment, a level, a success percent and a destroy percent. Pick it
  up and click it on an item to apply it.
- **Your own enchantments**, written as one small file each, with no code.
- **One set of rules** for what may go on an item: item type, conflicts, highest level, a limit per item and an
  optional permission per enchantment.
- **`/glintwork`** (alias `/gw`) to add and remove enchantments, give books and items, reload and check files,
  and to see why an enchantment did or did not run.
- **Languages.** Every message, enchantment name and description is in `lang/en.yml`, and each player can see
  their own language.

Not in 0.1.0: the enchanter shop and other menus, scrolls, dust, scramblers, protection crystals, kits, the tool
enchantments that break or plant blocks, and an importer for CrazyEnchantments settings.

The shipped enchantments are: adrenaline, antigravity, berserk, blessed, blindness, burnshield, cactus,
confusion, crouch, cursed, cyborg, dizzy, doubledamage, drunk, enlightened, execute, famished, fastturn, feedme,
fortify, freeze, gears, glowing, haste, hulk, icefreeze, insomnia, lifesteal, lightweight, maneuver, mermaid,
molten, ninja, nutrition, obliterate, overload, oxygenate, paingiver, piercing, pull, rekt, rocket, savior,
shockwave, slowmo, smokebomb, snare, sniper, springs, systemreboot, trap, valor, vampire, venom, viper, voodoo
and wither.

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
| `config.yml` | Lore, the rules for enchanting, books, languages and metrics. Every key has a comment |
| `enchantments/<id>.yml` | One enchantment each |
| `groups.yml` | The sets of items an enchantment fits, such as `sword` or `chestplate` |
| `categories.yml` | The tiers: Common, Rare, Legendary and Mythical, with their book rates and colors |
| `lang/en.yml` | Messages, enchantment names and descriptions |

After an edit, `/glintwork validate` lists the mistakes in the files without changing anything, and
`/glintwork reload` puts the files in effect. A file with a mistake keeps what it had in effect, or is left out when it is new. Every other file takes effect.

## Coming from CrazyEnchantments

**Remove CrazyEnchantments before you run Glintwork.** Both plugins would act on the same items. If Glintwork
finds CrazyEnchantments on the server it stands by: no enchantment runs, no item is changed, and the console and
`/glintwork status` say why. It runs again once CrazyEnchantments is removed and the server restarted.

What this build does with items that CrazyEnchantments enchanted:

- **It reads them where they are.** A sword, a piece of armor or a book from CrazyEnchantments works in Glintwork
  wherever it turns up: an inventory, a chest, a vault plugin, an auction listing. Nothing is scanned or
  converted. The 57 shipped enchantments, white scroll and crystal protection, the slot count and the rates of a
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
- **Other CrazyEnchantments items are recognised and protected, not usable yet.** Dust, scrolls, lost books,
  scramblers, crystals and tinkerer bottles cannot be used up in an anvil, a grindstone, an enchanting table, a
  crafting grid, a brewing stand, a smithing table or a trade, and cannot be placed, thrown or fed to an animal. Using them for what they are for comes in later releases.

Lost slots that CrazyEnchantments stored on an item are counted, also where its `Enable-SlotCrystal` setting was
off.

A book keeps its two rates, and Glintwork applies them as shares of all uses: a book with 90 success and 10 destroy
destroys on 10 of 100 uses. CrazyEnchantments rolled destroy only after the success roll failed.

The lore lines CrazyEnchantments wrote are replaced by Glintwork's when Glintwork first changes an item. Glintwork
reads the names from `plugins/CrazyEnchantments/Enchantments.yml` and the protection lines from its `config.yml`
to find them, so leave that folder where it is.

Going back to CrazyEnchantments, with everything as it was (items, balances, kit cooldowns and settings), means
restoring the backup from step 1. Nothing else is a full rollback.

Glintwork does not read the CrazyEnchantments settings files. The shipped enchantments start with the
CrazyEnchantments default numbers; changes you made there need to be made again in `plugins/Glintwork`.

## Commands and permissions

The player comes last in a command and defaults to you.

| Command | Does | Permission |
| --- | --- | --- |
| `/glintwork help` | Lists the commands you may use | `glintwork.player.help` (everyone) |
| `/glintwork add <enchantment> [level] [player]` | Puts an enchantment on the held item | `glintwork.admin.add` |
| `/glintwork remove <enchantment> [player]` | Takes an enchantment off the held item | `glintwork.admin.remove` |
| `/glintwork book <enchantment> [level] [amount] [player] [success] [destroy]` | Gives enchantment books | `glintwork.admin.book` |
| `/glintwork give <item> <enchantment> [level] [player]` | Gives an item with an enchantment | `glintwork.admin.give` |
| `/glintwork reload` | Reads every file again | `glintwork.admin.reload` |
| `/glintwork validate` | Lists the mistakes in the files | `glintwork.admin.validate` |
| `/glintwork inspect [player]` | Lists the enchantments on held and worn items, and whether each is active | `glintwork.admin.inspect` |
| `/glintwork explain <player> <enchantment>` | Shows the last ten attempts of an enchantment and what decided each | `glintwork.admin.explain` |
| `/glintwork diagnostics` | Writes a file with versions, file errors, counters and recent log lines | `glintwork.admin.diagnostics` |
| `/glintwork status` | Says whether Glintwork runs or stands by | `glintwork.admin.status` |
| `/glintwork transactions` | Lists the transactions that need an admin | `glintwork.admin.transactions` |
| `/glintwork transactions resolve <reference>` | Marks one of them resolved | `glintwork.admin.transactions` |

The admin permissions default to operators, and `glintwork.admin.*` grants all of them.

| Permission | Meaning |
| --- | --- |
| `glintwork.enchant.<id>` | Needed to add that enchantment when `enchanting.require-permission` is on. Where it is not set, `glintwork.enchant.*` decides |
| `glintwork.deny.<id>` | A player with it gets nothing from that enchantment |
| `glintwork.bypass.policy` | Lets an admin command go past the enchanting rules. Each use is written to the log |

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

Nothing in this version charges a price yet. The shop is the first thing that will. Every exchange ends in
one of six ways:

- **Success.** The price is taken and the player has the goods.
- **Refused.** A check said no before anything was touched: too little balance, no room in the inventory, an
  item that moved, no economy installed, or Glintwork standing by. The player is told why.
- **Payment failed.** The economy declined. Nothing is taken and nothing is given.
- **Reverted.** The price was taken but the goods could not be given, for example because another plugin filled
  the inventory during the payment. The price is refunded and items go back to the slots they came from.
- **Payment unknown.** The economy plugin threw an error during the payment, so nobody knows whether it charged.
  Nothing is given, nothing is refunded and nothing is tried again. The player gets a reference.
- **Needs review.** The goods could not be given and the refund failed too. The player gets a reference.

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
  that must all hold, and `effects` that run in order.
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
| Triggers | `melee_hit`, `damage_taken`, `projectile_launch`, `projectile_hit`, `block_break`, `block_drop`, `interact`, `kill`, `death`, `equip_change`, `sneak`, `move_block`, `fish` |
| Conditions | `damage_cause`, `health_below`, `health_at_most`, `lethal`, `sneaking`, `target_type`, `world`, `item_group`, `marked` |
| Effects | `potion`, `cleanse`, `heal`, `feed`, `damage`, `damage_multiply`, `damage_add`, `damage_reduce`, `damage_cancel`, `ignite`, `extinguish`, `launch`, `push`, `pull`, `lightning`, `message`, `sound`, `particle`, `mark` |
| Targets | `self`, `victim`, `attacker` |

## Metrics

Glintwork sends pseudonymous usage statistics and error reports to FastStats, under a random server id:
the server and Java version, the player count, the number of enchantments, how often enchantments ran and
books were applied, whether messages follow each player's language, and errors Glintwork handled. It never sends player names, addresses, items or the content
of your files. Set `metrics.enabled: false` in `config.yml` to turn it off.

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
