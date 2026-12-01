# Placeholders

With [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) installed on a game server (Spigot, Paper, Purpur,
Folia), Minetric's values show anywhere placeholders work: holograms, scoreboards, menus, chat, tab. Nothing to set
up: restart once PlaceholderAPI is there, and check with `/papi parse me %minetric_creator%`.

| Placeholder | What it shows | Example |
|---|---|---|
| `%minetric_creator%` | The creator who brought the player to your server (their first join). Empty if none did. | `Pixelwren` |
| `%minetric_creator_id%` | The same creator's id, as in their links. | `pixelwren` |
| `%minetric_creator_code%` | That creator's store code. | `WREN10` |
| `%minetric_joined_via%` | The creator whose address the player typed to join this time. It can differ from the one who first brought them. | `Pixelwren` |
| `%minetric_joined_via_id%` | The same creator's id. | `pixelwren` |
| `%minetric_address%` | The address the player typed to join this time. | `pixelwren.lanternfall.example` |
| `%minetric_source%` | Where the player first came from: a creator's name, a server list, an ad, Direct. | `Minecraft-MP` |
| `%minetric_qualified%` | `yes` once the player counts for their creator (your program's rules), else `no`. | `no` |
| `%minetric_qualification%` | `pending`, `qualified`, `not_qualified`, or `review` while your team checks them. | `pending` |
| `%minetric_has_gift%` | `yes` when a welcome gift waits to be claimed. | `yes` |
| `%minetric_gift%` | The waiting gift's name. Empty once claimed. | `Starter crate` |
| `%minetric_gift_status%` | `none`, `ready` or `claimed`. | `ready` |
| `%minetric_creators%` | How many creators you have on this server. | `12` |

They (and every other plugin's placeholders) also work in `gifts.commands`, for the player getting the gift.

`yes` and `no` are PlaceholderAPI's own words: change them in its `config.yml` (`boolean`).

## Never slow

Placeholders never ask Minetric anything. A player's values are read once when they join and kept on the server
(again every 10 minutes while something can still change: their qualification, a gift not claimed yet), so a hologram
refreshed every tick costs nothing, from any thread. They come a second after the player joins.

A player's very first join takes a few seconds to reach Minetric: meanwhile, `%minetric_creator%` and the gift show
what that join will say, from the address they typed. Behind a proxy, `%minetric_joined_via%` and `%minetric_address%`
come from what the proxy passes on (BungeeCord and Velocity both do).

Minetric reads nothing until a placeholder is first asked for: a server that shows none of them costs nothing.

## Examples

A hologram line:

```
Welcome! You came with %minetric_creator%
```

A menu button only players with a gift see, which gives it (DeluxeMenus):

```yaml
view_requirement:
  requirements:
    gift:
      type: string equals
      input: "%minetric_has_gift%"
      output: "yes"
left_click_commands:
  - "[console] minetric claim %player_name%"
  - "[close]"
```
