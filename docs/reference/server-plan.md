# Dedicated host delivery plan and compatibility record

The dedicated host still runs the Beta 1.7.3 client game without a window. One Java game thread owns
the authoritative world. The loader publishes a small synchronous contract across its class loader
boundary. Plugins can veto operations without depending on a mapping namespace, an installed mod or
a Bukkit implementation. Only code that must act before a particular mod's side effects belongs in
that mod's patch.

## Try it locally

Use a new directory and a disposable world. In the separate LazuriaServer checkout,
run the following with JDK 21.

```sh
./server dist
```

Extract `target/server/dist/lazuria-claims-local.zip`. In the extracted folder, run
`java -jar server.jar` and join `127.0.0.1:29391` after Done. Use `/claim` and `/unclaim`. This
profile accepts stock clients on loopback and enables self-service. **Names are unverified**.
Do not expose this profile to other machines. A verified login is necessary before relying on
name-based permissions outside a trusted test. The ordinary host keeps stock login off by default.

For a modded installation, follow [Host a modded world](../guides/host-a-modded-world.md).
Keep the matching loader and content mods on the guests, leave `allow_vanilla` off and copy
`lazuria-claims.jar` into `plugins/` if wanted. A stand-alone host without a bundled pack can be
generated from the installer with `java -jar lazuria-loader-installer-0.1.0.jar host --out server.jar`.
Never merge the local ZIP over an existing server. Keep its worlds and plugin data together.

## Implementation and acceptance

| Step | Implemented and checked | Boundary |
| --- | --- | --- |
| 1. Preserve the Java host | Original game, existing loader and guest simulation, ordinary `server.properties`, console and operator files. No-plugin control and loader regression checks. | The installer's separate `server` mode still means the official server. |
| 2. Add dedicated plugins | `plugins/`, deterministic discovery, lifecycle, game-thread commands and tasks, permissions, vetoes and optional end-of-tick observation. | Trusted code in the host JVM. Stop before changing JARs. |
| 3. Protect claims | Owner policy, shared chunk writes, guest actions, machines, menus, piston paths and explosion targets. Check the reviewed quarry before it generates output. | A policy check cannot roll back arbitrary earlier side effects. |
| 4. Support stock guests | Explicit `[host] allow_vanilla = true`, ordinary IDs and a stock save. The packaged trial accepts a protocol 14 peer. The normal profile rejects it and the content pack rejects the stock profile. | The archive check recognizes the loader and optional Boron. It cannot inspect the history of the save or certify arbitrary trusted code. |
| 5. Isolate compatibility | Beta Babric and StationAPI remain in `mods/`. The separate [Bukkit bridge](../../src/tools/bukkit/README.md) handles a public API subset. | No modern Fabric compatibility, blanket dedicated-only Fabric support, NMS or Poseidon extensions. |
| 6. Measure acceleration | Per-window tick CPU percentiles. Boron loaded independently and alongside the pack. | No evidence for a new native worker or a change in default scheduling. |
| 7. Recover | `restart` via the managed console and one optional retry via `--recover-once`. Tested clean save, restart and termination of a disposable child after a save. | Players reconnect. Continuous connections through a game process restart and recovery of unsaved transactions remain open. |

See the [native plugin plan](native-plugins.md) for the combined profile with optional roles,
a quota, homes, consent requests and kit delivery.

## Plugin contract

Compile against `lazuria-plugin-api-0.1.0.jar`. Implement
[ServerPlugin](../../src/multiplayer/java/lazuria/multiplayer/plugins/api/ServerPlugin.java) and add
the `Lazuria-Id` and `Lazuria-Plugin` manifest attributes as in the [LazuriaServer claims plugin](native-plugins.md).
Each native plugin has a separate class loader and data directory. Fabric metadata in this folder
is an error. A Bukkit JAR requires both bridge files. A startup error stops the host before guest
acceptance. Plugin commands follow the existing [command routing](host.md#commands).
For a named node the host checks an exact player override, then the optional
[permission provider](native-plugins.md), then the wildcard player entry,
then operator status. Both overrides live in the root `permissions.properties`.
The console is privileged. Commands may check subcommands.

Decisions are synchronous. The first refusal or a failing policy vetoes the edit. A policy must
avoid side effects and may read the world through the context. Nested edits from the contract
are refused while a decision runs. A scheduled task runs no earlier than the next tick.
Open block menus are checked before each click and at the end of a tick. On revocation the host
closes the window, sends the close packet for that window ID and resends the player's inventory.
An observer opts into coalesced final block states. A notification is neither a journal nor a
guarantee that a mod finished a recipe. Add protection before item extraction, inventory debit,
drop generation or multi-cell movement when a later veto could duplicate or destroy items.

Claims key on dimension and signed chunk X/Z. Query time is independent of the number of blocks
in the claim. A change in ownership rewrites the small claim list, never the world. Strict mode
denies automation, including an owner's machines. See [operating limits](native-plugins.md)
before enabling automation. Direct memory and inventory references, custom pipelines, non-block
effects, unusual containers, arbitrary entity attacks and crash consistency require additional
tests. An unreviewed mod can bypass these paths.

## Compatibility record

The reference server was Project Poseidon build `1.1.12-261108-0541-6943873` with SHA-256
`5a030a5bdfb9c4b7ee5b1a8777f3ef270796d8087ac0c21dfcd977beed5834bc`. The historical samples came
from the [Beta plugin collection](https://archive.org/details/BukkitMCBeta173). None are shipped.
This is a test selection, with no assumed popularity ranking.

| Sample | Result |
| --- | --- |
| BetaProbe | Same JAR on the two hosts. Both ran enable, scheduled task, join, guest and console commands with matching operator flags, and disable. A separate Lazuria test verified an actual break cancellation. |
| Permissions 2.7.4 | An isolated JVM with a test host context ran the bridge, the legacy plugin and PermissionProbe. The version command, initial denial, grant, lookup, revocation and shutdown passed. Native command grants remain independent. |
| WorldEdit 4.6 | Static refusal. Missing animation, command preprocessing, interaction and player matching. The scan found no direct dependency on internals in this sample. |
| WorldGuard 5.2.2 | Static refusal. Needs more server metadata and player matching as well as the WorldEdit path. Dynamic event requirements need further work. |
| Essentials 2.5.6 | Static refusal. References CraftBukkit and NMS and needs unsupported public events. |
| EssentialsGroupManager 1.0 alpha | Static refusal. Missing player matching and disable-plugin support. |

## Reproduction and performance

Use the [disposable test procedures](../../src/playtest/probes/plugins/README.md). The Windows ZIP
trial used JDK 21, a fresh folder and the unextended Beta codec. Two connected guests exercised claim acquisition and release while a chest was open. The visitor's
window closed, its attempted click left one stone in place, both takeover commands failed and the
owner retained access. The visitor could reopen the chest after release and also received a close
packet on a second claim while idle. The pack trial used the actual
BuildCraft Factory 3.1.5 arrival callback from two machines. Four denied arrivals yielded zero
deliveries. Once released, two arrivals on the same block gave one item total. On reopening the
reclaimed world, the test found stone and an empty output chest. This exercises delivery, including
a negative control. It does not exercise every animation, recipe or region save failure.

Boron was built independently at `dfe264b`. On WSL, a preliminary A/B/B/A check used four copies
of one save, the claims plugin, no guests, 625 loaded chunks and the last six 40-tick windows per
run. The median of window means was 1.7 ms of tick-thread CPU on both profiles. The medians of
window p95 values were 2.43 ms without and 2.38 ms with Boron. Other comparisons were running.
These observations establish that both profiles ran. They are insufficient for a speed claim.
Keep Boron optional and validate additional native work on a representative loaded server before
changing the default. No Boron source tree or pack needs to be changed for this integration.
