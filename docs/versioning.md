# Versioning

Four things carry a version, each with its own rules.

## The plugin and its API (`gradle.properties` `version`)

One version for every jar and the `api` artifact, [semantic](https://semver.org): a **patch** fixes, a **minor** adds
(a command, an API method, a config key, a platform), a **major** may remove or change. The `api` module keeps to it
strictly: within a major, a plugin compiled against an older `minetric-api` works with every newer plugin; methods
carry `@since` and are deprecated a major before they go. A release is a tag `v<version>`; the changelog says what
changed for owners (CHANGELOG.md).

## The config (`config-version`)

`core.config.ConfigMigrations`: a release that renames, moves or changes the meaning of a key bumps `CURRENT` and adds
a migration from the version before. Starting with an older file, the plugin runs every step in order, keeps the old
file as `config.v<N>.yml.bak` and writes the new one. A key a release only adds needs no migration: its default comes
from the bundled template. A config newer than the plugin (a downgrade) is refused rather than guessed at.

## Minetric's web API (`api-version`)

The plugin speaks `/v1` (`core.protocol.v1`). Minetric keeps `/v1` working; a `/v2` would come as a new
`core.protocol.v2` package next to it, picked by `api-version`, so each server moves when its owner does.

## The bridge between servers and proxies (`BridgeMessage.VERSION`)

The plugin messages a game server sends its proxy are JSON with their own version `v`. A proxy reads the versions it
knows and ignores newer ones; a new field is added without bumping it; a change of meaning bumps it and the proxy
learns it first. Servers and proxies can then be updated in any order.
