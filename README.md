# Lazuria Loader

**Unofficial Minecraft project. Neither Mojang nor Microsoft approves, sponsors or operates Lazuria.**

A mod loader for the original Minecraft Beta 1.7.3. It runs mods from three ecosystems in one game: classic
(jar-mods, ModLoader, ModLoaderMP and Forge for Beta), StationAPI and Babric, and Minecraft 1.2.5 mods through a
bridge. It can also host a modded world for other players.

Part of the [Lazuria](https://lazuria.org) ecosystem.

**Experimental.** [Download the installer](https://github.com/lazuria-org/LazuriaLoader/releases/tag/v0.1.0-preview.1)
or get [LazuriaServer](https://github.com/lazuria-org/LazuriaServer) for a single-file dedicated host.
Use a licensed copy of Minecraft Java Edition. The [Minecraft EULA](https://www.minecraft.net/eula)
and [usage guidelines](https://www.minecraft.net/usage-guidelines) apply.
Back up your world first and read
[what testers should know](docs/guides/test-an-experimental-build.md).

Most of the code is written with AI, directed and answered for by its author. It is checked by unit tests, by bots that play
whole mod packs in multiplayer, and against the original game with [Worldline](https://github.com/lazuria-org/Worldline).

## First game

With a built installer, start at [Install](docs/guides/install.md). For a world with friends use
[Host a modded world](docs/guides/host-a-modded-world.md). The installer's `server` mode starts
the original Beta server. The modded host runs the client without a window.

## Build and test

You need a JDK 21 and your own official Beta 1.7.3 JARs. No Mojang or mod file is in this repository.

```sh
mkdir -p local/game                        # copy minecraft-b1.7.3-client.jar and minecraft-b1.7.3-server.jar here
./lazuria fetch         # download the pinned libraries, checked by hash
./lazuria check         # build and test into target/loader/dist
./lazuria playtest      # run the specs on the built JARs
```

In PowerShell create `local/game` with `New-Item -ItemType Directory -Force local/game`,
put the two JARs there and run `java build/Build.java fetch` and `java build/Build.java check`
from the checkout. Skip fetch with the pinned libraries already under `local/loader-deps`.
The `lazuria` wrapper needs a POSIX shell. Playtest needs the separate runner on PATH.

## Read next

| You want to | Read |
| --- | --- |
| see how the ecosystems share one game | [Several mod ecosystems in one game](docs/concepts/mod-ecosystems.md) |
| host a world with mods of several ecosystems | [Host a modded world](docs/guides/host-a-modded-world.md) |
| require registration and login or connect with TLS | [Dedicated player accounts](docs/reference/player-auth.md) |
| run claims, homes, kits and player roles | [LazuriaServer and the native plugin API](docs/reference/native-plugins.md) |
| try dedicated plugins, claims or a stock guest | [Dedicated server plan and limits](docs/reference/server-plan.md) |
| install the loader | [install.md](docs/guides/install.md) |
| test an experimental build | [Test an experimental build](docs/guides/test-an-experimental-build.md) |
| write an adapter | [adapters.md](docs/reference/adapters.md) |
| work on multiplayer | [host.md](docs/reference/host.md) and its [contract](docs/reference/host-contract.md) |
| change the code | [The rules](docs/reference/rules.md) |
| check that the game still plays as the original | [Compare with the original](docs/guides/compare-with-the-original.md) |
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
| `src/test` | tests of the code, in plain Java |
| [`src/playtest`](src/playtest/README.md) | specs on the built JARs, and the programs and data of the runs in the game |
| `docs` | the rules, and guides for players |

In each part, `java` holds the loader's side and `game` the classes that touch the game's own.
