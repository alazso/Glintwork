# Glintwork

Custom enchantments for Paper servers. Glintwork is an independent replacement for CrazyEnchantments: it reads the
enchantments on existing CrazyEnchantments items in place, so gear keeps working after the switch.

## Status

In development. No release exists yet, and the plugin does nothing in game. The first public alpha is 0.1.0.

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
