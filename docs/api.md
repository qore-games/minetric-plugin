# The API for developers

`com.minetric.api`, Java 17, no dependency. Compile against it, let Minetric provide it at runtime:

```kotlin
repositories { maven("https://jitpack.io") }
dependencies { compileOnly("com.github.qore-games.minetric-plugin:api:<version>") }
```

```yaml
# plugin.yml
softdepend: [Minetric]
```

```java
if (Minetric.isAvailable()) {
    Minetric minetric = Minetric.get();
}
```

Everything is queued and sent by Minetric's own thread: calls return at once. Methods that answer return a
`CompletableFuture` completed on that thread; go back to the server's thread before touching the game.

## Sales

```java
// Real money: minor units of an ISO currency, tax included
minetric.purchase(Purchase.money("mystore", orderId)
    .player(uuid, name)
    .product("vip", "VIP rank", "rank")
    .amount(999, "EUR").tax(166)
    .code(creatorCode)          // optional
    .build());

// Your premium currency: what players spent, never revenue
minetric.purchase(Purchase.premium("myshop", orderId)
    .player(uuid)
    .product("pass_s4", "Season 4 pass", "pass")
    .amount(950, "gems")
    .build());

minetric.purchaseStatus(PurchaseStatus.refunded("mystore", orderId, uuid));
```

`provider`, `transaction` and `line` name a sale's line: send the same again and it is one sale.

## Players

```java
minetric.milestone(uuid, "tutorial_done");
minetric.survey(uuid, "pixelwren");                  // "who sent you?"
List<Partner> creators = minetric.partners();        // as last read, every minute
```

A player's attribution and welcome gift, two ways:

```java
// As read when they joined (again every 10 minutes while it can change): no call to Minetric, any thread, every tick.
// Empty for a player not online here or not read yet. Game servers only
Optional<PlayerState> state = minetric.cachedPlayer(uuid);
state.map(PlayerState::partner);                     // the creator who brought them, or null

// Asked from Minetric now, on its thread
minetric.player(uuid).thenAccept(found -> found.ifPresent(s -> log(s.partner(), s.qualification())));
```

`PlayerState`: `partner()` (the creator who brought them), `sourceKind()` and `sourceName()` (where they first came
from), `qualification()`, `giftPartner()`, `giftReward()` and `giftClaimed()` (their welcome gift), `joinedVia()` (the
creator whose address they typed this time), `firstSeenAt()`. The same values are PlaceholderAPI's
(docs/placeholders.md).

## Markers

```java
minetric.marker(Marker.of(Marker.Kind.UPDATE, "Update 1.4: the new raid").withId("deploy-1.4"))
    .thenAccept(result -> log(result.created() ? "added" : "already there"));
```

## Welcome gifts

Minetric gives nothing by itself: a gift is claimed when the server decides (`/minetric claim`, or this), and the
commands of `gifts.commands` run only once Minetric recorded the claim. The player must be online.

```java
minetric.claimGift(uuid).thenAccept(result -> {
    switch (result.status()) {
        case CLAIMED: break;                         // gifts.commands ran; result.rewardId() is the gift (Studio › Rewards)
        case ALREADY_CLAIMED: case NO_GIFT: break;   // nothing ran
        case UNKNOWN_PLAYER: case FAILED: break;     // nothing ran, nothing marked: try again later
    }
});
```

To give it your own way, leave `gifts.commands` empty and give `result.rewardId()` on `CLAIMED`. A claim whose answer
was lost is remembered: the next one, answered "already claimed", counts as `CLAIMED`.

Versions: the API follows semantic versioning (docs/versioning.md).
