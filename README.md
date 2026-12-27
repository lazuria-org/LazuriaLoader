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
java loader/build/Build.java fetch         # download the pinned libraries, checked by hash
java loader/build/Build.java check         # build and test into target/loader/dist
```

## Read next

| You want to | Read |
| --- | --- |
| see how the ecosystems share one game | [Several mod ecosystems in one game](docs/concepts/mod-ecosystems.md) |
| host MangoPack, Pitstop and 1.2.5 mods together | [Host several mod packs](docs/guides/host-several-mod-ecosystems.md) |
| install the loader | [INSTALL.md](loader/docs/INSTALL.md) |
| write an adapter | [ADAPTER_SPI.md](loader/docs/ADAPTER_SPI.md) |
| work on multiplayer | [HOST.md](loader/docs/HOST.md) and its [contract](loader/docs/HOST_CONTRACT.md) |
| work on the 1.2.5 bridge | [BRIDGE_125.md](loader/docs/BRIDGE_125.md) |

## Not moved yet

- The commit and structure checks. They ran in the Rust `xtask` of `lazuli-mc`, so
  `docs/architecture/loader-responsibilities.toml` is not enforced here.
- The comparison with the original game. Worldline still tests a pinned older build of the loader.
- Some links in the documents point to pages that stayed in `lazuli-mc`.
