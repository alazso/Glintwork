# Getting help with Glintwork

- **Questions and setup help:** ask on the [Discord](https://discord.gg/m3AKQfrMS5), or read the [docs](https://alaz.so/glintwork/docs) and their [troubleshooting page](https://alaz.so/glintwork/docs/troubleshooting).
- **Bugs and ideas:** open an [issue](https://github.com/alazso/Glintwork/issues/new/choose).
- **A dupe or a protection bypass:** report it privately through [Report a vulnerability](https://github.com/alazso/Glintwork/security/advisories/new), not in an issue or a public channel, so players cannot copy it before a fix is out.

## Supported versions

| | Supported |
| --- | --- |
| Glintwork | The newest release. A fix goes into the next release, and older releases get none. |
| Server | Paper 26.1.2 build 66 or newer, Folia or Purpur, on a Minecraft version that the release lists on [Modrinth](https://modrinth.com/plugin/glintwork). |
| Java | 25 |

Glintwork is in alpha. A release can change a file, a setting or a command, and its changelog says what to do.

## What a bug report needs

1. **The diagnostics file.** `/gw diagnostics` writes `plugins/Glintwork/diagnostics/diagnostics-<time>.txt`. It hides passwords and tokens, but a player name in a log line stays, so read it before you share it. When Glintwork does not start, attach `logs/latest.log` instead. Nothing in that log is hidden, and it holds player names and IP addresses, so read it first and remove what you do not want public.
2. **The output of `/version`**, which names the server software and its build.
3. **The steps** that show the problem on your server, from the start.
4. **The output of `/gw explain <player> <enchantment>`** when an enchantment did not do what you expected, taken right after it happened.

## How soon a report is looked at

Glintwork has one maintainer, so these are times one person can keep.

| Report | Looked at | Fixed |
| --- | --- | --- |
| A dupe, lost items or money, a protection bypass, or a crash or failed start caused by Glintwork | Within 7 days | Before other work, in a patch release as soon as the fix is ready |
| Any other bug | In the order reports arrive | In a later release, sooner when it affects more servers |
| An idea | In the order ideas arrive | When it fits the roadmap |

A report that cannot be reproduced from its steps and diagnostics file waits until it has more detail.

## New Paper versions

Every Monday Glintwork is compiled and its tests run against the API of the newest Paper build, alpha and beta builds included, so a change to Paper's API that breaks Glintwork shows up before most servers update. That build starts no server, so a change in how Paper behaves while it runs shows up through reports. A Minecraft version is supported from the first Glintwork release that lists it on Modrinth. A release can load on a newer version before that, and a report from one is looked at like any other bug.
