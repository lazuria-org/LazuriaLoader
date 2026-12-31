# Optional Beta Bukkit adapter

The target is the public Bukkit API of the Beta 1.7.3 era. The reference used here is
[Project Poseidon](https://github.com/retromcorg/Project-Poseidon). Poseidon-specific plugin
features are outside this first adapter. Neither the API nor the reference server is packaged.

| | |
| --- | --- |
| Starts at | BukkitBridge |
| Uses | `multiplayer` |

## Build and configure

```sh
./lazuria check
export POSEIDON_JAR=/absolute/path/to/poseidon.jar
sh src/tools/bukkit/build.sh
```

With the dedicated host stopped, put the generated `target/loader/dist/lazuria-bukkit.jar` and
your reference JAR, named `poseidon.jar`, in `bridges/`. Put trusted Beta plugins containing
`plugin.yml` directly in `plugins/`. The loader opens the bridge only if it finds a Bukkit plugin.
A missing dependency, rejected archive or propagated startup failure aborts startup. Keep backups.

Audit legacy archives without running them from a built checkout on Linux or WSL.

```sh
java -cp 'target/loader/classes/host-adapter:local/loader-deps/*' \
  lazuria.multiplayer.plugins.BukkitAudit /path/to/Plugin.jar
```

The audit reports direct CraftBukkit and NMS references, bundled API classes, unsupported event
constants and selected public server and manager calls. A clean scan still needs a live test.
It cannot predict reflective access or all API use. Plugins have process access. Never treat this
audit or a class loader as a sandbox.

## Coverage

The bridge handles hard dependencies, lifecycle, commands and aliases, synchronous tasks,
join and quit notifications and cancellable block break and placement events. It provides limited
views of online players, the world and blocks. The default world view is called `world`. A machine
has an unprivileged player view with its known owner or a synthetic name. A replacement may need
both break and place approval. Placement has no held item or original clicked face. Natural updates,
inventory interactions and metadata-only writes have no equivalent event here. Use the native
claims policy to cover these where supported. The adapter does not emulate CraftBukkit internals.

`BetaProbe.jar` and optional `PermissionProbe.jar` are disposable tests. Setting `PERMISSIONS_JAR`
to a local copy of Permissions 2.7.4 at build time also builds the latter. Install it alongside
Permissions on a test host, configure a default group and a non-op test user without a wildcard
grant, then run `/permissionprobe` as that user. It tests an initially absent permission, a grant
and a revocation through the Permissions handler. This does not replace the host's own
`permissions.properties`. See the [test procedures](../../playtest/probes/plugins/README.md).
