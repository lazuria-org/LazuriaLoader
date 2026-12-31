# Playtest

What a player gets, tested from outside the code. Tests of a class or an algorithm are in `src/test/java`.

| Folder | What it holds |
| --- | --- |
| `java` | the specs [Playtest](https://lazuria.org) finds and runs on the packaged JARs, with no game |
| `probes/accept` | programs that start the game with the loader: a host and guests, a drawn client, the StationAPI audit |
| `probes/oracle125` | the driver that plays a case on the original Minecraft 1.2.5 |
| [probes/plugins](probes/plugins/README.md) | local stock guest, claim and quarry checks, and optional Bukkit comparison |
| `probes/fixtures` | the small mods those programs load |
| `resources/oracle125` | the cases for the 1.2.5 driver |
| `resources/original` | the reviewed list for the [comparison with the original game](../../docs/guides/compare-with-the-original.md) |
| `rounds` | [one record for each round](rounds/README.md) of playing |

```sh
./lazuria check       # builds the JARs
./lazuria playtest    # runs the specs; the report is build/playtest/report.html
```

`playtest.toml` in the root sets the runner up. Put `playtest` on the PATH, or its path in `PLAYTEST`.
