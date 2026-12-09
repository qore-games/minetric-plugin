# Changelog

## 1.0.2 (2026-12-09)

- Minecraft 26.4 joins: the address a player typed is read from the handshake's new properties (`host?key=value`):
  a client that followed an SRV record puts the SRV target first and the address typed in `_o`, which is now the
  one a creator's address is matched on (placeholders, gifts), on plain Spigot too (whose login event appends the
  port after them). Joins are sent with the host as the handshake has it, properties included: Minetric reads them
  the same way.

## 1.0.1 (2026-12-08)

- Events kept on disk while `game` named a server Minetric doesn't have (a slug fixed since) go to the server
  `config.yml` names now, instead of holding every later event back. Before, fixing the slug wasn't enough: the
  oldest of them was tried again first, refused again, and sending paused.
- With several servers named (`servers:`), events for one Minetric doesn't know wait on disk (up to
  `delivery.keep-days`) while every other server's are sent; each unknown server is logged once a run.

## 1.0.0 (2026-12-01)

- Spigot, Paper, Purpur and Folia from 1.21 to 26.x; BungeeCord and Waterfall; Velocity 3.x and 4.x (older networks:
  on the proxy alone).
- Joins with the address players typed, sessions with active time, sales in money and in a premium currency,
  milestones, surveys, markers.
- Creators' welcome gifts: `/minetric claim <player>` (or `gifts.claim-on-join`) runs your `gifts.commands` once
  Minetric recorded the claim (PlaceholderAPI's placeholders filled in for the player); nothing runs when it can't
  be reached.
- PlaceholderAPI placeholders (`%minetric_creator%`, `%minetric_has_gift%`…), read when players join, never live.
- `/minetric` for stores, NPCs and menus; `minetric-api` for developers.
- A queue that retries and keeps events on disk through an outage.
