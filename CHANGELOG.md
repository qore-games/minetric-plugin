# Changelog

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
