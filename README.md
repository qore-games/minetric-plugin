# Minetric for Minecraft

The [Minetric](https://minetric.com) plugin: where your players come from, who stays, what they buy, and your
creators' welcome gifts.

Spigot, Paper, Purpur, Folia 1.21+ · BungeeCord, Waterfall · Velocity

**Docs: [minetric.com/docs/minecraft](https://minetric.com/docs/minecraft)**

## Install

1. Put the jar from the [releases](https://github.com/qore-games/minetric-plugin/releases) in `plugins/` and restart.
2. Paste your API key (Minetric › Settings › API keys) in `config.yml`.
3. Run `/minetric reload`, then `/minetric test`.

Behind a proxy, install it on the proxy and on every server.

## Commands

`/minetric` or `/mtr`, permission `minetric.admin`.

| Command | |
|---|---|
| `test`, `status`, `reload` | Check the setup |
| `player <player>` | What Minetric knows about a player |
| `claim <player>` | Give a player their welcome gift |
| `purchase`, `spend`, `refund` | Record sales |
| `milestone <player> <name>` | Record a milestone |
| `marker <title>` | Add a marker to your charts |

All commands: [docs/commands.md](docs/commands.md) · Placeholders: [docs/placeholders.md](docs/placeholders.md)

## Developers

```kotlin
repositories { maven("https://jitpack.io") }
dependencies { compileOnly("com.github.qore-games.minetric-plugin:api:v1.0.0") }
```

```java
Minetric.get().cachedPlayer(player.getUniqueId()).map(PlayerState::partner);
```

API: [docs/api.md](docs/api.md) · Build: `./gradlew build`

MIT · [Qore Games](https://qore.games)
