# Native plugins and the dedicated server

LazuriaLoader owns the [plugin API](../../src/multiplayer/java/lazuria/multiplayer/plugins/api/ServerPlugin.java),
the game thread, protection hooks, transport, authentication and the optional
[Bukkit adapter](../../src/tools/bukkit/README.md). The loader calls plugins before a supported world
change. A mod that writes fields directly or produces output before the hook requires separate review.

**LazuriaServer** owns Claims, Essentials, Permissions, the local profiles and the friends distribution.
Open that repository for plugin changes. Its `docs/reference/native-plugins.md` contains the feature
inventory, command limits and verification notes. The three plugin guides are under `src/plugins/`.
The private LazuriaPacks checkout supplies pack inputs only when assembling a modded trial.

## Work on the host

Run `./lazuria check` with the normal Loader inputs. It generates these artifacts in
`target/loader/dist/` for the Server repository.

| File | Purpose |
| --- | --- |
| `lazuria-plugin-api-0.1.0.jar` | The only Loader dependency used to compile a native plugin |
| `lazuria-plugin-testkit-0.1.0.jar` | Native host runtime for tests with a simulated world. Bukkit probes use the full host. |
| `lazuria-loader-installer-0.1.0.jar` | Builds the headless host and matching client |

Update the three artifacts and their SHA-256 pins together in LazuriaServer after a contract change.
Run both repositories' checks and the relevant [game probes](../../src/playtest/probes/plugins/README.md).
The Server build has no dependency on this working tree.

## Try the plugins

In **LazuriaServer**, use `./server dist` or `server.cmd dist` with JDK 21. The three local
ZIPs appear in `target/server/dist/`. Unpack one into an empty folder and run
`java -jar server.jar`. Keep these trials on loopback. The claims and native trials accept
unverified names. The auth trial includes [player accounts](player-auth.md).

Use the Server's `src/profiles/experimental/` for the friends profile. See
[host configuration](host.md) and [compatibility boundaries](server-plan.md) for the game-side details.
