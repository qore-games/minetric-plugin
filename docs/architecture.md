# Architecture

## Modules

```
api/                 com.minetric.api        Java 17  what other plugins compile against: interfaces and values
core/                com.minetric.core       Java 17  the plugin itself, platform-neutral
platforms/bukkit/    com.minetric.bukkit     Java 21  Spigot, Paper, Purpur, Folia, 1.21 to 26.x
  src/main             the plugin, and SpigotCompat (plain Spigot)
  src/paper            PaperCompat: Paper, Purpur, Folia
platforms/bungee/    com.minetric.bungee     Java 17  BungeeCord, Waterfall
platforms/velocity/  com.minetric.velocity   Java 17  Velocity 3.x and 4.x
buildSrc/                                             the conventions: Java targets, shaded jars, the compatibility matrix
```

The core never sees a platform's types: a platform module implements `core.platform.Platform` (the data folder, the
scheduler, players, the console) and forwards its events to `MinetricCore` (`playerJoined`, `activity`,
`proxyConnected`…). Each plugin jar holds its platform module, the core, the API, and Gson and SnakeYAML moved under
`com.minetric.lib`, so they never meet the server's own copies.

## Roles

What an instance sends depends on where it runs (`core.platform.Role`, `role: auto` in the config):

- **standalone**: a game server on its own. Joins (the address the player typed, their IP, the server's online mode,
  their client), sessions with active time, placeholders.
- **backend**: a game server behind BungeeCord or Velocity (its forwarding is on). Sessions with active time and
  placeholders; the proxy sends the joins, once per player and Minetric server whichever backend they land on (the
  backend still reads the host typed, which BungeeCord's and Velocity's forwarding pass on, for placeholders).
- **proxy**: BungeeCord or Velocity. Joins, once a day per player and Minetric server; sessions on the backends that
  don't run Minetric (time connected: a proxy can't see AFK).

A backend tells its proxy it runs Minetric over plugin messaging (channel `minetric:bridge`, `core.proxy.BridgeMessage`)
as each player arrives; the proxy then drops its own session for that backend, so nothing is counted twice whatever
was installed where. The proxy cancels those messages: they never reach a client, and a client can't send one.

## Threads

Everything that talks to Minetric runs on the core's own thread, "Minetric": the queue's sends, the partner feed,
players' reads, claims, markers. A tick every second runs what is due (sessions sampled every 10 s, the queue flushed
every `flush-every`, sessions checkpointed every minute, the feed read every minute, players read when due, the spool
expired every hour). The
server's threads only record: an event queued, a player's activity (one map lookup and a write, on every movement
packet). What must touch the game (a console command, a message) goes back through the platform's scheduler: the
main thread, Folia's global region or the player's own region.

## Delivery

`core.queue.EventQueue`: events queued per Minetric server, sent in batches of 500, the spool's batches first. A
temporary failure (no answer, 429, 5xx) is retried with backoff, then the batch goes to the spool
(`plugins/Minetric/spool`, a JSON file per batch, readable by the server's user only). A key or server Minetric
refuses pauses sending five minutes (or until `/minetric reload`) and keeps everything; but a server `config.yml`
doesn't name (`game`, `servers:`) that Minetric doesn't know never holds the rest back: what the spool kept for it
(before its slug was fixed) goes to `game` when `config.yml` names that one server only, else it waits on disk
(`keep-days`) while the rest is sent (`EventQueue.Games`, read from the config at each flush). Event ids
(`core.event.Events`) make every repeat harmless: a join a day, a session by its start, a sale by its provider,
transaction and line. At shutdown, sessions end, the queue flushes once, the rest goes to disk.

## Sessions

`core.session.SessionTracker`: one session open per player. On a game server, active time is the part of each
interval within `afk-after` of the player's last activity (moving, looking around, chatting, a command, an
interaction). Sessions are cut at midnight UTC (Minetric counts active days) and written to `sessions.json` every
minute: after a crash they end at their last checkpoint.

## Players and placeholders

`core.player.PlayerCache`, on game servers: per online player, the address they typed (and its creator, from the
partner feed) and their state on Minetric (`GET /v1/players`), read at join, again after 10 s, 30 s and 90 s while
Minetric doesn't know them yet, then every 10 minutes while it can change (qualification pending or in review, a gift
not claimed). It reads nothing until something asks (a placeholder, the API's `cachedPlayer`, `claim-on-join`), at
most 20 players a tick. `core.player.Placeholders` turns it into `%minetric_…%` values without a call to Minetric;
the Bukkit module's `papi.MinetricExpansion` hands them to PlaceholderAPI, loaded only when the server has it.

## Gifts

`core.gift.GiftService`: Minetric gives nothing by itself. `/minetric claim`, the API's `claimGift` or
`claim-on-join` (when a read finds a gift waiting) claim it (`POST /v1/claims`; a player Minetric doesn't know gets the
queue sent first, then a second try), and only after Minetric's 200 do the commands of `gifts.commands` run, as the
console, with the creator's name and the gift's name stripped of what could break out of a command. A refusal runs
nothing. A claim with no answer (or a 5xx) is remembered (`gifts.json`): the next claim, answered `already_claimed`,
runs the commands then. Works on proxies too (proxy commands), for the server of the player's backend.

## Version adapters

What differs between versions of a platform sits behind an interface, one implementation per version line, picked at
start:

- **Bukkit** (`compat.BukkitCompat`): `SpigotCompat` for plain Spigot (the login event's host, the Bukkit
  scheduler); `paper.PaperCompat` (its own source set, compiled against Paper's API) on Paper, Purpur and Folia
  (Paper's chat event, the virtual host, the client's brand, the region schedulers Folia requires). `CompatLoader`
  loads it by name, so plain Spigot never reads Paper's types, and refuses servers older than 1.21.
- **Velocity**: the methods Minetric calls have the same descriptors in 3.x and 4.x, so one module serves both;
  `compatCheck` compiles it against 4.x to keep it so. A line that breaks them gets its own adapter, like Bukkit's.
- **The web API**: `core.protocol.ApiClient` is what the core needs from Minetric; `protocol.v1.V1Client` speaks
  `/v1`. A `/v2` would be a `protocol.v2` package, picked by the config's `api-version`.

docs/compatibility.md lists the versions and how each is checked; docs/versioning.md what versions mean.

## Files

`plugins/Minetric/`: `config.yml` (and `config.v<N>.yml.bak` after a migration), `spool/` (batches waiting),
`sessions.json` (open sessions), `gifts.json` (claims whose answer was lost).
