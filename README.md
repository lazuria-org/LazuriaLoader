# Lazuria Loader

A mod loader for the original Minecraft Beta 1.7.3. It runs mods from three ecosystems in one game: classic
(jar-mods, ModLoader, ModLoaderMP and Forge for Beta), StationAPI and Babric, and Minecraft 1.2.5 mods through a
bridge. It can also host a modded world for other players.

Part of the [Lazuria](https://lazuria.org) ecosystem. The code comes from the `loader/` folder of `lazuli-mc`, with
its history, and still uses the old name `lazuli-loader` in packages, settings and archive names.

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
| install the loader | [INSTALL.md](docs/INSTALL.md) |
| write an adapter | [ADAPTER_SPI.md](docs/ADAPTER_SPI.md) |
| work on multiplayer | [HOST.md](docs/HOST.md) and its [contract](docs/HOST_CONTRACT.md) |
| work on the 1.2.5 bridge | [BRIDGE_125.md](docs/BRIDGE_125.md) |

## Where things are

| Folder | What it holds |
| --- | --- |
| `src/api` | the contract an adapter follows |
| `src/launch` | reads the mods and settles the plan before the game starts |
| `src/core` | transforms classes and fires events |
| `src/hooks` | the places in the game the loader listens to, and their generator |
| `src/fabric` | the entry through Fabric Loader |
| `src/multiplayer` | the host and its guests, and their wire formats |
| `src/mods` | one folder per ecosystem, and `patches` for single mods |
| `src/tools` | the world kit, the installer and the LWJGL with no window |
| `tests` | unit tests, acceptance runs, the comparison with 1.2.5 and round records |

In each part, `java` holds the loader's side and `game` the classes that touch the game's own.

## Not moved yet

- The commit and structure checks. They ran in the Rust `xtask` of `lazuli-mc`, so
  `docs/architecture/responsibilities.toml` is not enforced here.
- The comparison with the original game. Worldline still tests a pinned older build of the loader.
- Some links in the documents point to pages that stayed in `lazuli-mc`.
