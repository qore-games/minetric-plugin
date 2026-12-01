# Compatibility

| Platform | Versions | Java | Jar | Adapter |
|---|---|---|---|---|
| Spigot, CraftBukkit | 1.21 to 26.x | 21+ | `Minetric-Bukkit` | `SpigotCompat` |
| Paper, Purpur | 1.21 to 26.x | 21+ | `Minetric-Bukkit` | `PaperCompat` |
| Folia | 1.21 to 26.x | 21+ | `Minetric-Bukkit` | `PaperCompat` (region schedulers) |
| BungeeCord, Waterfall | 1.21 and later API | 17+ | `Minetric-Bungee` | |
| Velocity | 3.3 to 4.x | 17+ (4.x: 25) | `Minetric-Velocity` | |

1.21 and 26.x are 90% of the servers bStats counts (December 2026). A server older than 1.21 refuses to load the jar
(`Unsupported API version 1.21`, from `api-version` in plugin.yml; a fork that ignores it hears it from Minetric); a network on an older version installs it on its proxy alone, which sends joins (where players
came from), sessions (whole, AFK included) and the commands stores run, whatever its servers run. Without Minetric on
the servers, active time and placeholders are missing (welcome gifts can be claimed on the proxy, with proxy commands).

Players may join on any client version (ViaVersion and similar plugins change nothing for Minetric).

## How each version is checked

- The code is compiled against the **oldest** API of each line it supports (Spigot and Paper 1.21, BungeeCord
  1.21-R0.4, Velocity 3.4.0), for the oldest Java it runs on (21 on game servers, 17 for the core and the proxies): a
  method a supported version lacks fails the build.
- `./gradlew compatCheck` (part of `check`) compiles it again against later APIs, each with the Java it needs, so a
  method a newer version removed fails too:

  | Module | Checked against |
  |---|---|
  | Bukkit (main) | Spigot 1.21.11, 26.3 |
  | Bukkit (Paper adapter) | Paper 1.21.11, 26.3 |
  | BungeeCord | BungeeCord 26.1, Waterfall 1.21 |
  | Velocity | Velocity 4.3.1 |

- The core and the API run their tests on Java 17 and on Java 21 (`testOnRelease`, `test`).
- What compiling can't see (a method whose descriptor changed between versions that both have it) is checked by hand
  when a line is added: Velocity 3.4 and 4.3, and Adventure 4 and 5 under them, call the same descriptors.

## Adding a version

A new Minecraft or proxy version usually needs nothing: add it to its module's `compat { }` block
(`platforms/*/build.gradle.kts`) and run `./gradlew compatCheck`. When it fails, the difference goes behind the
platform's adapter interface: a new implementation (a source set compiled against that version's API, like
`src/paper`), picked at runtime by what the server has. Never call the new API from `main`.
