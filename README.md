# Glintwork

Custom enchantments for Paper servers. Glintwork is an independent replacement for CrazyEnchantments: it reads the
enchantments on existing CrazyEnchantments items in place, so gear keeps working after the switch.

## Status

In development. No release exists yet, and the plugin does nothing in game. The first public alpha is 0.1.0.

| Document | Content |
|---|---|
| [docs/ROADMAP.md](docs/ROADMAP.md) | What each release holds and the checks it must pass |
| [docs/PARITY.md](docs/PARITY.md) | Every CrazyEnchantments 2.9.0 enchantment, data format and workflow, and how Glintwork treats it |
| [docs/DECISIONS.md](docs/DECISIONS.md) | The architecture decisions |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | The package layout and the shared libraries in use |

## Requirements

- Paper 26.1.2 (build 66 or newer). A server on 1.21.x must update before it can run Glintwork.
- Java 25

## Build

```bash
./gradlew build
```

The jar is `build/libs/glintwork-<version>.jar`, and it is the only jar there. It carries its own copy of
[Taffy](https://alaz.so/taffy), relocated under `so/alaz/glintwork/libs/taffy/`, so the server needs no other jar.

## Modules

| Module | Content |
|---|---|
| root | The plugin |
| `glintwork-api` | The public API, published to `https://repo.alaz.so/releases` as `so.alaz.glintwork:glintwork-api` with each release |

## License

MIT. See [LICENSE](LICENSE).
