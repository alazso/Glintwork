# Glintwork architecture

The proposed architecture in `enchantment-research/01_RESEARCH_AND_PRODUCT_DESIGN.md`, checked against source on 2026-12-14. `docs/DECISIONS.md` holds the rulings; this file holds the evidence and the resulting shape. Refs are listed at the top of `docs/DECISIONS.md`.

## 1. What the research got right

- CrazyEnchantments is maintained and is the competitor to match. 2.9.0 shipped 2026-11-29 and `origin/main` has 14 commits since.
- Config-authored enchantments are the structural gap. CE instantiates enchantments only from its built-in enum, and effect numbers are hardcoded.
- Stored data over registry enchantments, lore as presentation only, one eligibility policy for every route, derived equipment state, stored versus active.
- Migration is the adoption lever, and a way back matters as much as the way in.
- No claims about CE defects without reproduction.

## 2. What source changed

| Research assumption | What source shows | Effect |
| --- | --- | --- |
| CE item layout unknown; plan for scanners and a journaled conversion | Every CE item is self-describing in its own persistent data, format unchanged since 2.0.0 | Read in place, with CE data kept in step until finalize (ADR-006). Four migration cards become one reader and writer and one finalize switch |
| Taffy capabilities unverified; build services in the plugin | Taffy 0.4.22 has the config reader with path-level problems and keep-old-snapshot reload, the Folia scheduler, MiniMessage messages with per-player locale, menus with click guards, importer and report types, diagnostics file, metrics, cooldowns, weighted picker, inventory fit, recipe guard | Adopt (ADR-004). Six cards shrink to use sites |
| Slate and Tradefloor are Taffy plugins with importers to copy | Neither is on Taffy on its main branch, and neither has an importer in source. The only implemented importer is ProVouchers' CrazyVouchers one; the newest build pattern is `taffy-template` | Glintwork is the first plugin born on the Taffy Gradle plugins. Expect to find Taffy gaps first |
| Item safety needs a transaction planner, escrow rules and a recovery journal | CE's loss reports trace to menus and tasks that hold items. Paper has a kept-items list for deaths | Hold nothing, and run every exchange of value through one coordinator with compensation (ADR-009) |
| Protection needs a hook per claims plugin | CE uses its eight hooks for two questions: allowed here, and friendly. Events answer the first for every plugin | Checks by action plus a relation provider (ADR-011) |
| 105 keys need verification before any design | All 105 verified; 60 are trigger plus simple effect, 45 need a mechanic | Two-tier engine (ADR-007); catalog split across 0.1.0 and 0.3.0 |
| Parity means matching CE | Several CE behaviours differ from CE's own descriptions at 2.9.0 | Parity follows intent, differences listed (ADR-008) |
| CE 4.0.0 is a roadmap signal | The 4.0.0 branch implements two enchantments and has been idle since 2026-04-13 | Compete with 2.x |
| Conduit for economy, Vault as an optional bridge | CE servers run Vault; Taffy's `EconomyProvider` covers Vault, PlayerPoints and CoinsEngine; Conduit is not a Vault bridge | Vault family in 1.0, Conduit after (ADR-012) |
| Kits can wait for R3 | CE cannot run beside Glintwork, so a kit-using server cannot switch without kits | Kits in 0.4.0 (ADR-010) |

## 3. Shared-library matrix

| Need | Source | Glintwork writes |
| --- | --- | --- |
| Build, toolchain, shading, coverage gate, runtime libraries | `so.alaz.taffy.settings`, `so.alaz.taffy.paper-plugin`, `alaz` catalog | `build.gradle.kts` only |
| Thread ownership on Paper and Folia | taffy-platform `Scheduler`, `TaskGate` | Nothing; no Bukkit scheduler call anywhere (CI text check) |
| Definition and config files | taffy-config `YamlFolder`, `ConfigReader`, `ConfigProblem`, `ConfigHolder`, `ConfigUpgrade`, `AtomicWriter` | The definition loader and the cross-file checks (unknown group, conflict target, category) |
| Messages and locale | taffy-platform `Messages`, `Text`, `LegacyText` | Keys and the key scan test |
| Menus | taffy-gui `Menus`, `Menu`, `Pager`, `ClickGuard`, `Prompts`, `MenuTesting` | Menu definitions; the selection pattern for the blacksmith and the tinkerer |
| Item data access | taffy-platform `PdcKey`, `ItemBuilder`, `ItemSource`, taffy-config `ItemSpec` | The enchantment codec and the CE reader (Taffy rules out a generic item codec) |
| Vanilla consumer guard | taffy-platform `RecipeGuard` (crafting, crafter, smithing) | Anvil, grindstone, enchanting table and merchant listeners |
| Capacity checks | taffy-platform `InventoryFit`, `Items.giveOrDrop` | The exchange coordinator: validate, take, recheck, give, compensate |
| Money | taffy-hooks `EconomyProvider` | The `Currency` port and the two XP currencies |
| Regions | taffy-hooks `RegionProvider` (WorldGuard only: regions and build) | The action check, the fallback, the relation provider |
| Bedrock detection, custom item sources | taffy-hooks `BedrockProvider`, `CustomItems` | Use sites |
| Chance, cooldowns | taffy-platform `WeightedPicker`, `CooldownManager`, `Durations` | The seeded roll and the band rule for books |
| Importer shape | taffy-platform `Importer`, `Importers`, `ImportReport` | The CE config reader and the backup of replaced files |
| Diagnostics | taffy-platform `DiagnosticReport`, `DiagnosticFile`, `Redaction`, `ErrorReports` | Sections for definitions, hooks, CE-format counts |
| Metrics | taffy-metrics `MetricsBuilder` | Chart list |
| Unit test kit | taffy-test, `FakeDispatcher`, `MenuTesting`, `RaceRunner` | Tests |
| Commands | none (Taffy has helpers only; a command module is deferred to its 1.0) | Brigadier tree with `CommandHelpers` |
| Kit cooldown storage | taffy-storage (ADR-010) | One table |
| Real-server harness | `taffy-harness` is a private pattern, not a dependency | `docs/LIVE-TEST.md`, run by the owner |

Gaps found in Taffy that are generic and should be raised as TFY cards when Glintwork reaches them, not built locally first:

- Guards for the anvil, grindstone, enchanting table and merchant in `RecipeGuard`.
- A relation interface (friendly or not) beside `RegionProvider`.
- A PvP or flag query on `RegionProvider`, which today answers regions and build only.
- A paper-api override in the Taffy Gradle plugin for a compile against the floor, if it has none.
- A selection-menu pattern in taffy-gui, if the blacksmith and tinkerer code proves reusable.

Not gaps: input-slot menus and a durable delivery journal. ADR-009 removes the need for both; the exchange coordinator is enchantment-shop logic and stays in the plugin.

## 4. Shape

One deployable jar. Two Gradle modules: the plugin and `glintwork-api`.

```
so.alaz.glintwork
  definition   definition files, groups, categories, the immutable registry snapshot, CE alias table
  item         stored data codec, lore and glint rendering, eligibility policy, books and consumables
  engine       trigger listeners, activation (deny node, conditions, cooldown, chance), effects, worn state
  mechanic     built-in mechanics: block planner, drop transforms, farming, projectiles, auras, summons, flight, rage
  enchanter    shop, lost books, dust, scrolls, scrambler, crystals, blacksmith, tinkerer, kits
  ce           CE item reader, config importer, report, finalize, import-only mode
  hook         currency port, exchange coordinator, protection checks, relation provider, soft-dependency hooks
  gui          menu definitions on taffy-gui
  command      Brigadier tree, CE aliases
```

Rules that hold across packages:

- One reader and one writer for item state, in `item`. Everything else asks it. The CE format is a second input to the same reader and a mirrored output of the same writer, never a second code path in a feature. After any Glintwork write the two formats on an item agree, and an emptied item carries neither.
- One eligibility function. The book, the commands, the blacksmith, kits and the API call it.
- The registry is an immutable snapshot swapped whole. A failed reload keeps the running snapshot.
- Nothing holds a player's item, and every exchange of value ends in one of six named outcomes (ADR-009).
- Effects on anything but the direct target go through the protection check for their action (ADR-011).
- Every activation runs in an execution context; what Glintwork causes activates no trigger unless the trigger opts in, one level deep at most (ADR-007).
- The engine counts activations, time per trigger and live state, and shows them in diagnostics.
- Passive effects are derived from equipment and recomputed, never toggled by events alone. Glintwork removes only what it added.
- State per player (cooldowns, rage, summons, tasks, flight grant) is removed on quit and on disable.
- Every world and inventory call runs on the owning thread through the Taffy `Scheduler`.
- Triggers, conditions, effects, targets and mechanics are types in registries, each with a typed option schema; built-ins register the same way an add-on will (ADR-007). No code switches over a fixed list of types.
- `glintwork-api` exposes stored and active views, the eligibility check, events and the relation source registration. No Taffy type, no mutable registry.

## 5. Definition format

As GW-16 reads it. The effect, condition and mechanic types shown arrive with their own cards:

```yaml
config-version: 1
id: stormguard
max-level: 3
groups: [armor]
slots: [chest]
categories: [rare, legendary]
conflicts: [shockwave]
triggers:
  - trigger: damage_taken
    chance: {base: 10, per-level: 5, max: 30}
    cooldown: 4s
    conditions:
      - {type: damage_cause, values: [melee]}
    effects:
      - {type: potion, target: self, potion: resistance, duration: 2s, amplifier: 0}
      - {type: message, target: self, channel: action_bar, key: enchant.stormguard.proc}
```

A mechanic-backed definition replaces `triggers` with one block:

```yaml
config-version: 1
id: veinminer
max-level: 6
groups: [pickaxe]
categories: [mythical]
conflicts: [blast]
mechanic:
  type: vein_break
  blocks: ores
  max-blocks: {base: 6, per-level: 6, max: 64}
  durability: per-block
```

Every `type`, `trigger` and `mechanic.type` value is a registry id, and the options beside it are checked against that type's schema. Scaled numbers accept a plain number or `{base, per-level, max}` everywhere: `base` is the value at level 1, each further level adds `per-level`, and `max` caps it.

The key that names the trigger is `trigger`, not `on`: YAML reads a bare `on` as the boolean true.

The file name is the id, so `id` is optional and must match when present. A file with any error is not loaded, and each error names the file, the path of the key and a fix. At startup the other files load; a reload with any error keeps the running snapshot.

Display names and descriptions live in the lang files under `enchant.<id>.name` and `enchant.<id>.description`.

## 6. Missing from the research

- A CE-coexistence rule. Both plugins on one server act on the same items; GW-66 makes Glintwork import-only while CE is enabled.
- The default-zero slot limit in CE and what a fresh Glintwork install should default to (GW-39).
- Command and permission continuity for server owners with existing scripts, ranks and shop plugins that run `/ce book` (GW-67).
- Signed `Limit_Reducer` values on items from CE 2.2.8 to 2.7.0 (GW-19).
- Both `Data.yml` cooldown layouts (GW-68).
- The Taffy production gate as a condition of 1.0 (GW-80).
- Metrics and a public alpha from the first release, so use is visible early (GW-30, GW-32).

## 7. Risks

| Risk | Where it is handled |
| --- | --- |
| Stored key casing differs from the expected lowercase form | GW-15 before GW-19 |
| A protection plugin that Glintwork has no provider for | GW-47: real event paths cover breaks, placement, damage and spawns; the fallback for non-damaging effects is configurable; the docs list only tested plugins |
| A payment whose result is unknown | ADR-009: nothing given, nothing refunded, listed for an admin |
| Newer Paper API used by accident on the floor build | GW-14 compiles against the floor; gates run feature checks there |
| Drag and drop of one item onto another on Bedrock touch | GW-75, with a click-to-select path through `BedrockProvider` |
| Glintwork is the first consumer of several Taffy modules together | GW-13 finds build gaps early; the Taffy gate in GW-80 |
| CE changes its item format in a 2.x release | The CE reader is one class with fixtures per CE version; the weekly job in GW-79 can read the newest CE tag's keys |
| One maintainer, 90 cards | Each release is usable on its own and ends in a public tag; `docs/ROADMAP.md` names what can be cut from each |
