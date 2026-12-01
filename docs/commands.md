# Commands

Every command starts with `/minetric`, or `/mtr` for short. Operators and players with the `minetric.admin`
permission can run them, and so can the console: that's how stores, NPCs and menus run them. Name a player by their
name when they're online on this server, or by their UUID from anywhere.

With several Minetric servers on one proxy, add `game=` and a server's id to any command to aim at that server (on a
proxy, a player's own server is used by default).

## Check that it works

**`/minetric test`**: checks your API key with Minetric right now. Run it after pasting the key: it answers with the
number of creators it found.

**`/minetric status`**: how Minetric is doing on this server: the server it counts for, what waits to be sent and
when it last sent, your creators, how welcome gifts are given, and whether placeholders are in use.

**`/minetric player <player>`**: what Minetric knows about a player, asked right now: where they came from, the
creator who brought them, whether they count for that creator yet, and their welcome gift.

```
/minetric player Alex
```

**`/minetric partners`**: your creators on this server, with their store code, their welcome gift and the addresses
that lead to them.

**`/minetric reload`**: reads `config.yml` again after you changed it. No restart needed (only `role` waits for one).

**`/minetric flush`**: sends what waits right away instead of in a few seconds. Handy before a restart, or to check
that sending works.

## Welcome gifts

**`/minetric claim <player>`**: gives a player their welcome gift. Minetric records the claim, then the commands of
`gifts.commands` in `config.yml` run, as the console. Nothing runs when the player has no gift (no creator brought
them, or theirs offers none here), already claimed it, or when Minetric can't be reached: then nothing is marked
either, and the same command can simply be run again later. The player must be online on this server.

```
/minetric claim Alex
```

Run it when the player should get their gift: from an NPC, a menu button (`%minetric_has_gift%` shows it only to
players who have one, see [placeholders](placeholders.md)), the end of your tutorial. Or set `gifts.claim-on-join:
true` to give it as soon as they join.

```yaml
gifts:
  # {player} and {uuid} the player, {creator} and {creator_id} their creator, {reward} and {reward_id} the gift
  commands:
    - "give {player} diamond 3"
    - "lp user {player} permission set kits.starter true"
    - 'tellraw {player} {"text":"A gift from {creator}!","color":"gold"}'
  claim-on-join: false
```

With PlaceholderAPI, its placeholders work in these commands too, for that player (`%player_name%`,
`%luckperms_prefix%`, `%minetric_creator%`…), filled in after Minetric's own `{…}`.

A player whose name could change a command (spaces, symbols: some offline or Bedrock names) isn't claimed when a
command uses `{player}`: use `{uuid}` there.

## Sales

**`/minetric purchase <player> <product> <price> <currency> [name=] [category=] [code=] [tx=]`**: records a sale in
real money: your studio's Sales page and your creators' earnings count it. Put it in your store's delivery commands.

- `price` as stores write it (`9.99`, `9,99`), `currency` an ISO code (`EUR`, `USD`).
- `name=` the product's name, `category=` groups products on your Sales page (`rank`, `crate`, `pass`).
- `code=` the creator code typed at checkout.
- `tx=` the store's order number: **always pass it**, so the same order delivered twice counts once (without it, each
  run is a new sale). Also `tax=` (included in the price), `line=` (one order's lines), `provider=` (the store's name,
  `store` by default).

```
/minetric purchase Alex vip 9.99 EUR name="VIP rank" category=rank tx=order-1042
```

**`/minetric spend <player> <product> <amount> <currency> [name=] [category=] [tx=]`**: records a purchase in your
in-game currency (gems, coins): what players spend it on shows on your Sales page. `amount` is a whole number of it,
`currency` your own word for it.

```
/minetric spend Alex lantern_trail 350 gems name="Lantern trail" category=cosmetic
```

**`/minetric refund <player> <tx> [status=refunded|chargeback|disputed]`**: marks a sale as refunded, charged back or
disputed: it leaves your revenue and your creators' earnings. Give the same `tx` (and `provider`) as the sale;
`status=paid` puts it back.

```
/minetric refund Alex order-1042
```

### Tebex

In each package's commands (run on purchase, the player online or not):

```
minetric purchase {id} vip {price} {currency} name="VIP rank" category=rank tx={transaction} provider=tebex
```

and in its chargeback commands:

```
minetric refund {id} {transaction} provider=tebex status=chargeback
```

`{id}` is the player's UUID; check your store's placeholder list for the exact names.

### A shop selling for your in-game currency

When a menu sells an item for gems, its purchase action runs:

```
minetric spend %player_uuid% lantern_trail 350 gems name="Lantern trail" category=cosmetic tx=%order_id%
```

(placeholders as your shop plugin writes them).

## Players' progress

**`/minetric milestone <player> <name>`**: records a step a player reached: they finished the tutorial, reached level
10. Your creator program can require one before a player counts for their creator. Letters, digits, `_ . : -`.

```
/minetric milestone Alex tutorial_done
```

**`/minetric survey <player> <creator>`**: records the answer to "Who sent you?": a player who came without a
creator's address is credited to that creator (their id, as in `%minetric_creator_id%`), if they answer within 24 hours
of their first join.

```
/minetric survey Alex pixelwren
```

## Your charts

**`/minetric marker <title> [kind=] [starts=] [ends=] [note=] [id=]`**: adds a marker to your studio's charts, to see
what an update, an event or a sale changed. `kind` is `update` (the default), `event`, `promotion`, `creator`,
`marketing`, `outage` or `other`; `starts=` and `ends=` take days like `2026-12-24`; the same `id=` again makes no
second marker.

```
/minetric marker "Season 4 launch" kind=update
```

A deploy script can post its update as a marker: `minetric marker "Update 1.4: the new raid" id=deploy-1.4`.
