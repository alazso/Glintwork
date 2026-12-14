# Glintwork roadmap

Five releases, no dates. Each is a Plane cycle on the Glintwork board (GW) and ends in a release-gate card. A release is done when its gate passes, and every release from 0.1.0 is published, so use is visible from the first one. Scope and decisions are in `docs/DECISIONS.md`; the parity target is `docs/PARITY.md`.

The owner approved the twelve decision cards GW-1 to GW-12 on 2026-12-14. One owner action precedes the CE reader: GW-15, capturing CE item fixtures from a real 2.9.0 server.

## 0.1.0 Foundation

Goal: a server owner copies a CrazyEnchantments server, removes CE, installs Glintwork, and existing gear keeps working for 57 enchantments. Books apply. A new enchantment can be written as a file.

In scope (GW-13 to GW-31, GW-43, GW-66):
- Repository, CI (including a compile against the floor paper-api), release workflow on the Taffy Gradle plugins.
- CE item fixtures from a real 2.9.0 server, plus built fixtures for the two historical format differences (GW-15).
- Definition files, item groups (including crossbow, trident, mace, spear), categories.
- Stored item data, the CE reader with its authority rules and mirror mode, lore and glint rendering.
- Trigger pipeline with bounded execution and the explain trace, worn-item state, combat and status effects.
- Import-only mode while CrazyEnchantments is enabled (GW-66).
- Vanilla consumer guards for Glintwork and CE books and tokens (GW-43).
- A ten-key slice proven on a live server first (Glowing, OverLoad, LifeSteal, Viper, DoubleDamage, Savior, Cactus, Venom, Rocket, Obliterate), then the other 47 declarative keys and one authoring example.
- The eligibility policy and book application.
- Admin commands, inspect, explain, diagnostics with engine counters, locale catalog, metrics, README.

Out of scope: shop and consumables, mechanics, effects on secondary targets (Paralyze, StormCaller, BattleCry), config import.

Gate (GW-32): CI green; the feature checks below pass on Paper 26.1.2 build 66 and on 26.3; Folia smoke test clean; every CE fixture reads; a CE server copy works for the 57 keys; an item Glintwork only read is byte-identical; an item Glintwork changed reads the same in CE and in Glintwork, and an item emptied by Glintwork is empty in both; with CE enabled Glintwork runs nothing; a librarian cannot take a Glintwork or CE book; two players with reflect enchantments end after one exchange; seeded book outcomes; no stale effect after swap, death, respawn or world change; a broken definition reports file and path; charts visible in FastStats. Tagged `v0.1.0` as a GitHub pre-release and Modrinth alpha.

Can be cut if capacity is short: Crowdin setup (keep the catalog and key scan), the authoring example beyond one file. Explain is not cuttable: it is how the engine is debugged.

## 0.2.0 Enchanter

Goal: every CE player workflow exists, and none of them holds a player's item.

In scope (GW-33 to GW-45):
- Currency port: XP levels, XP points, Vault-family money.
- The exchange coordinator: validate, take, recheck, give, compensate, with named outcomes and an admin review list.
- Category shop, lost books, dust, the three scrolls, scrambler.
- Slot limits and slot crystals, protection crystals on Paper's kept-items list.
- Blacksmith and tinkerer as selection menus.
- Info menu, list and search.
- Dupe and loss tests for every menu and drag path.

Gate (GW-46): each workflow present; no menu holds an item; dupe and loss tests and the live checklist pass on Paper and Folia; a give that fails after a withdrawal refunds it; a provider that throws ends as an unknown payment in the review list with nothing given; CE-format consumables work in every workflow and stay in step with CE data in mirror mode. Tagged `v0.2.0` as a pre-release.

Can be cut: transmog scroll, scrambler animation (keep the reroll), search.

## 0.3.0 Full Catalog

Goal: all 105 CE keys, with area and block effects that respect protection plugins, and a first set of enchantments CE does not have.

In scope (GW-47, GW-48, GW-50 to GW-59, GW-90):
- Protection checks by action: real break, place, damage and spawn paths, region provider queries, and the configurable fallback for non-damaging effects on secondary targets; relation provider with scoreboard teams.
- Blast, VeinMiner, TreeFeller over one block planner with configurable block groups.
- AutoSmelt, Furnace, Experience, Telepathy.
- The four farming enchantments.
- Projectile enchantments with crossbow and trident.
- Kill, death, area and player-versus-player enchantments, Rage, and the three declarative keys held back from 0.1.0.
- Movement and aura enchantments, ally summons, Wings.
- Up to eight Glintwork originals as definition files only (GW-90): fishing, tactical combat, mace, trident and crossbow.
- The generated parity table; repeatable performance checks: engine timing and retained-state tests in CI, and seven live scenarios with recorded numbers (GW-59).

Gate (GW-60): 105 keys load and are marked supported or excluded with approval; region borders respected by block, aura, area and projectile effects; ally effects work with teams; nothing survives its owner quitting or a restart; the tested protection plugins are listed with versions and no other is claimed; the seven performance scenarios are recorded with no per-tick full scan and no retained state; the originals needed no engine change. Tagged `v0.3.0` as a pre-release.

Can be cut with an approved exclusion in the parity table: ally summons, Wings. Both are the costliest keys per user and can ship in a 0.3.x. The originals pack can shrink to four.

## 0.4.0 Switch

Goal: a real CE server moves over with its own settings, and can go back.

In scope (GW-49, GW-61 to GW-72):
- Importer for `Enchantments.yml`, `Enchantment-Types.yml`, `config.yml`, `Tinker.yml`, `BlockList.yml`, `HeadMap.yml`; dry run and report.
- Finalize, which ends mirror mode and starts removing CE data from items.
- CE command aliases and the permission map.
- Kits and the kit importer (GW-10, approved).
- Claim and party relation hooks that beta servers ask for.
- Docs site with the migration guide and the differences page.
- The import run on real CE servers; the beta channel.

Gate (GW-73): default 2.9.0 and 2.8.1 configs import with no unexpected unmapped key; a dry run writes nothing; the real-server run passed, including going back to CE before finalize with changed and emptied items, and a full restore from backup; kits imported and working; aliases work; docs live; beta channel open. Released as a public beta, described as a beta.

Can be cut: menu layout import (keep values), the LuckPerms command list in the report.

## 1.0.0 Production

Goal: a release a server owner can depend on.

In scope (GW-74 to GW-79): live test plan on Paper, Folia and Purpur; Bedrock check through Geyser; zh-CN review; `glintwork-api` published; Modrinth and Hangar; support and triage policy.

Gate (GW-80): no open integrity or security card; no known reproducible dupe, loss, protection bypass or crash; live test plan passed on every listed server, with feature checks on the floor build; the review list of unknown payments is empty or explained on the beta servers; the performance scenarios were re-run on the release build; Bedrock statement matches what was tested; parity table complete; one beta server owner completed the migration guide end to end; the shaded Taffy release has passed TFY-102 and Glintwork's build ran seven days on the test server with no unhandled error; API published; listings ready; owner approval. Tagged `v1.0.0`.

## Post-1.0 candidates

GW-81 fishing and mob pack (CE-941), GW-82 tactical combat pack (CE-902), GW-83 definition editor, GW-84 vanilla acquisition, GW-85 native registry evaluation, GW-86 shield bash and enchanted mobs, GW-87 Conduit currency, GW-89 opening effect, trigger and mechanic registration to add-ons. GW-88 (Fabric or legacy port) is Cancelled.

## Dependency spine

```
GW-1..12 decisions
   |
GW-13 scaffold --- GW-14 CI
   |
GW-16 definitions --- GW-17 groups, categories
   |
GW-18 item data --- GW-15 fixtures --- GW-19 CE reader --- GW-66 import-only mode, GW-43 consumer guards
   |                                      |
GW-21 pipeline --- GW-22 worn state       |
   |          \--- GW-23 effects          |
GW-24 ten-key slice, then 57 enchantments |
GW-25 policy --- GW-26 books --- GW-27 commands
   |
GW-32 gate 0.1.0
   |
GW-33 currency --- GW-34..44 workflows --- GW-45 tests --- GW-46 gate 0.2.0
   |
GW-47 protection checks, GW-48 relations --- GW-50..57 mechanics, GW-90 originals --- GW-58 parity, GW-59 performance --- GW-60 gate 0.3.0
   |
GW-62, 63 import --- GW-64 report --- GW-65 finalize --- GW-71 real servers --- GW-73 gate 0.4.0
   |
GW-74..79 --- GW-80 gate 1.0.0
```

## Seed map

Every card in `enchantment-research/04_PLANE_BACKLOG.md` is carried by at least one GW card, and each GW card names its seed.

| Seed | GW cards | Change |
| --- | --- | --- |
| ENCH-001 | 4, 13 | Audit done; becomes the Taffy decision and the scaffold |
| ENCH-002 | 3 | Decision |
| ENCH-003 | 2 | Decision |
| ENCH-004 | 6, 15, 19 | Audit done; one fixture capture remains |
| ENCH-005 | 8, 58 | Audit done; becomes the parity policy and the generated table |
| ENCH-006 | 5, 85 | Decided on constraints; spike moved after 1.0 |
| ENCH-007 | 8, 15, 72 | Reproduction phase dropped; adopter input comes from the beta |
| ENCH-008 | 1, 7 | Split into scope and engine decisions |
| ENCH-009 | 13, 14 | Split |
| ENCH-010, 011 | 16, 17 | Merged; built on taffy-config |
| ENCH-012 | 25 | Kept |
| ENCH-013, 017, 018 | 21 | Merged; scheduler comes from Taffy |
| ENCH-014 | 18, 19 | Split into own format and CE reader |
| ENCH-015, 016 | 9, 33 | Replaced by the no-escrow rule and the exchange coordinator |
| ENCH-019 | 11, 47, 48 | Split into probes and relations |
| ENCH-020 | 22 | Kept |
| ENCH-021 | 23 | Kept |
| ENCH-022 | 50, 51 | Split |
| ENCH-023 | 24 | A ten-key slice first, then the 57 declarative keys that need no secondary-target check |
| ENCH-024 | 12, 33, 87 | Vault family now, Conduit later |
| ENCH-025 | 20, 29 | Split into rendering and locale |
| ENCH-026 | 27, 67 | CE aliases added |
| ENCH-027 | 28 | Kept; support bundle comes from Taffy |
| ENCH-028 | 45 | Narrowed to slot-level tests |
| ENCH-029 | 32 | Becomes the 0.1.0 gate |
| ENCH-030 | 34, 35 | Split |
| ENCH-031 | 26 | Moved to 0.1.0 |
| ENCH-032 | 36, 37, 38 | Split |
| ENCH-033 | 41 | Selection menu |
| ENCH-034 | 42 | Selection menu |
| ENCH-035 | 43 | Kept |
| ENCH-036 | 37, 39, 40 | Split |
| ENCH-037 | 61, 62, 63, 64 | Split by file, with an umbrella |
| ENCH-038 | 19, 64 | Scanner removed |
| ENCH-039 | 19, 65, 66 | Journal removed; mirror mode, finalize and import-only mode |
| ENCH-040 | 24, 55, 56, 57 | Split by mechanic |
| ENCH-041 | 24, 53, 54 | Split by mechanic |
| ENCH-042 | 50, 51, 52 | Split by mechanic |
| ENCH-043 | 17, 53 | Mostly configuration; moved earlier |
| ENCH-044 | 44 | Kept |
| ENCH-045 | 29, 76 | Split |
| ENCH-046 | 75 | Kept |
| ENCH-047 | 49 | Relations only; protection is covered by probes |
| ENCH-048 | 46, 71, 73 | Split across gates |
| ENCH-049 | 28, 59 | Counters, repeatable tests and seven live scenarios; no bot rig |
| ENCH-050 | 31, 70 | Split |
| ENCH-051 | 10 | Moved to the first decisions |
| ENCH-052 | 68, 69 | Split; approved by GW-10 |
| ENCH-053 | 58, 60 | Kept |
| ENCH-054 | 74 | Kept |
| ENCH-055 | 78, 80 | Split |
| ENCH-056 | 81, 90 | A few fishing originals move before 1.0 |
| ENCH-057 | 82, 90 | A few combat originals move before 1.0 |
| ENCH-058 | 83 | Kept |
| ENCH-059 | 84, 85 | Split |
| ENCH-060 | 86 | Kept |
| ENCH-061 | 77 | Moved into 1.0 |
| ENCH-062 | 88 | Cancelled |
| ENCH-063 | 30, 79 | Split |

New cards with no seed: none. GW-30 (metrics) and GW-66 (import-only mode) carry seeds ENCH-063 and ENCH-039 but are new work the research did not describe.
