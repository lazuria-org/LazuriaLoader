# Lazuria Loader

A mod loader for the original Minecraft Beta 1.7.3. It runs mods from three ecosystems in one game: classic
(jar-mods, ModLoader, ModLoaderMP and Forge for Beta), StationAPI and Babric, and Minecraft 1.2.5 mods through a
bridge. It can also host a modded world for other players.

Part of the [Lazuria](https://lazuria.org) ecosystem. The code comes from the `loader/` folder of `lazuli-mc`, with
its history. Until then it was called `lazuli-loader`; a game folder from that time is moved to the new names at the
next start.

## Build and test

You need a JDK 21, a Java 8 for MangoPack on its own, and your own official Beta 1.7.3 JARs. No Mojang or mod file is
in this repository.

```sh
mkdir -p local/game                        # copy minecraft-b1.7.3-client.jar and minecraft-b1.7.3-server.jar here
./lazuria fetch         # download the pinned libraries, checked by hash
./lazuria check         # build and test into target/loader/dist
```

## Read next

| You want to | Read |
| --- | --- |
| see how the ecosystems share one game | [Several mod ecosystems in one game](docs/concepts/mod-ecosystems.md) |
| host MangoPack, Pitstop and 1.2.5 mods together | [Host several mod packs](docs/guides/host-several-mod-ecosystems.md) |
| install the loader | [install.md](docs/guides/install.md) |
| write an adapter | [adapters.md](docs/reference/adapters.md) |
| work on multiplayer | [host.md](docs/reference/host.md) and its [contract](docs/reference/host-contract.md) |
| work on the 1.2.5 bridge | [bridge-125.md](docs/reference/bridge-125.md) |

## Where things are

Each part has a card that says what it is, what is not there, where it starts and what it uses.

| Folder | Part |
| --- | --- |
| [`src/api`](src/api/README.md) | Adapter contract |
| [`src/launch`](src/launch/README.md) | Launch and mod plan |
| [`src/core`](src/core/README.md) | Core |
| [`src/hooks`](src/hooks/README.md) | Game hooks |
| [`src/fabric`](src/fabric/README.md) | Fabric entry |
| [`src/multiplayer`](src/multiplayer/README.md) | Multiplayer |
| [`src/mods/jarmod`](src/mods/jarmod/README.md) | Jar-mods |
| [`src/mods/jarmodagent`](src/mods/jarmodagent/README.md) | JarModAgent mods |
| [`src/mods/modloader`](src/mods/modloader/README.md) | ModLoader |
| [`src/mods/stationapi`](src/mods/stationapi/README.md) | StationAPI and Babric |
| [`src/mods/bridge125`](src/mods/bridge125/README.md) | Minecraft 1.2.5 mods |
| [`src/mods/wideids`](src/mods/wideids/README.md) | Wide block numbers |
| [`src/mods/patches`](src/mods/patches/README.md) | Single-mod patches |
| [`src/tools/worldkit`](src/tools/worldkit/README.md) | World kit |
| [`src/tools/installer`](src/tools/installer/README.md) | Installer |
| [`src/tools/nullgl`](src/tools/nullgl/README.md) | LWJGL with no window |
| `tests` | unit tests, acceptance runs, the comparison with 1.2.5 and round records |
| `docs` | the rules, and guides for players |

In each part, `java` holds the loader's side and `game` the classes that touch the game's own.

## Not moved yet

- The commit and structure checks. They ran in the Rust `xtask` of `lazuli-mc`, so
  `docs/architecture/responsibilities.toml` is not enforced here.
- The comparison with the original game. Worldline still tests a pinned older build of the loader.
- Some links in the documents point to pages that stayed in `lazuli-mc`.
