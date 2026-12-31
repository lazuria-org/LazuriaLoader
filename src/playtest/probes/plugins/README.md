# Dedicated plugin tests

Run from a built checkout on Linux or WSL. All worlds, inventories and claim lists in these tests
are disposable. The probes deliberately change them. Never put test plugins in a live installation.
Build the local profiles in a separate LazuriaServer checkout with `./server dist` first.
All ZIP paths below are relative to its `target/server/dist/`. Run the game probes from LazuriaLoader.

## Stock protocol

```sh
./lazuria check
mkdir -p target/stock
javac -cp target/loader/game/client-named.jar -d target/stock \
  src/playtest/probes/plugins/lazuria/tools/bukkit/probe/StockGuest.java
```

Extract `lazuria-claims-local.zip` in an empty directory. Launch `java -jar server.jar` there.
Wait for Done. From the repository in a second terminal run the local protocol peer.

```sh
java -cp 'target/stock:target/loader/game/client-named.jar:local/loader-deps/*' \
  lazuria.tools.bukkit.probe.StockGuest 29391 self
```

It uses the original packet codec with no host extensions. Expect a successful Beta login, placement
echo, chunk delivery, claim in the guest's current chunk and release by the same guest. Then stop.

## Accounts

Build the [accounts profile](../../../../docs/reference/player-auth.md) and extract into a fresh
directory. Compile `StockAuth.java` the same way as `StockPair.java`. Run
`lazuria.tools.bukkit.probe.StockAuth 29391` with a temporary 12 to 40 character
`BETA_TEST_SECRET` selected only for the disposable trial. Restart the host, then run with
`29391 resume` and the same test value. The probe must confirm room isolation, first registration,
password change, protection of the existing session, player file spelling, home, claim and kit.
Never print the test value. Discard it after both runs.

The extended mode `29391 all` needs a fresh profile with `Operator` in ops.txt and
`user.owner.roles=admin` in the role file. At each CONSOLE instruction run that instruction
without the prefix in this test host's local terminal. The harness must confirm console-only
approval, lock, recovery and live role protection. `AccountClient.java` runs the Beta game
headlessly with the same null-GL setup as the loader's accept tests. Its in-game chat registers
a random password and verifies the transition into the real world. `SecureJoin.java` is for
a separate TLS listener bound to 127.0.0.2. Give a short-lived test certificate the SANs
`dns:play.lazuria.test,ip:127.0.0.2`. Map both `play.lazuria.test` and `wrong.lazuria.test`
to 127.0.0.2 with a temporary `-Djdk.net.hosts.file` for the test client only.
Run with the port alone without trusting the issuer, then with a JVM-local test trust store
and a second argument `trusted`. Require rejection of the untrusted issuer, incorrect name
and plain connection. Confirm TLS 1.3 by bare DNS name, bare IP and saved `tls+` name.
Repeat the in-game registration with both bare addresses. Repeat on 127.0.0.1 with an
updated SAN, hosts file and third probe argument `127.0.0.1`, setting the IP client's
`join_tls` to `"required"`.

## Automatic certificate renewal

`lazuria.multiplayer.RenewalProbe` is an isolated integration check. Use a fresh directory with
the pinned lego executable, a random disposable `LAZURIA_TLS_PASSWORD` and a local
[Pebble](https://github.com/letsencrypt/pebble) test CA. Bind its directory to 127.0.0.1:14655.
Map game.lazuria.test to loopback in Pebble's own test DNS. Set the validation HTTP port to
14657 and use a process-specific Java trust store containing only Pebble's issuance root.
Compile the probe against `target/loader/classes/host-adapter` and run it in the same class
path with two arguments, the temporary auth directory and the Pebble directory server's CA PEM.
The probe redirects the order to loopback and forces renewal only in the test process. Require
a different served certificate, uninterrupted I/O on the first session, rejection of a wrong
name and malformed replacement, and restart with the saved certificate while issuance fails.

## Native permissions, travel and kits

Extract `lazuria-native-local.zip` into a fresh
directory and start that server on loopback. No probes belong in this first run.

```sh
mkdir -p target/stock
javac -cp target/loader/game/client-named.jar -d target/stock \
  src/playtest/probes/plugins/lazuria/tools/bukkit/probe/StockPair.java
java -cp 'target/stock:target/loader/game/client-named.jar:local/loader-deps/*' \
  lazuria.tools.bukkit.probe.StockPair 29391 profile
```

Expect the default role, permission denial, a claim and release, travel and one kit. Stop the host.
Use a second fresh extraction for the two-guest trial. Under `[host]` in `lazuria.toml` set
`spawn_protection = 0` for deterministic test placement. Set `level-seed=421498` and
`allow-nether=false` in `server.properties`. Add `user.owner.roles=admin` to
`plugins/permissions/roles.properties` without granting operator status. Build and install
MenuProbe as described in the chest test below. Start the host.

Replace the final argument `profile` with `native` for the first visit. Require the live PASS.
Run `stop`, restart on the same save and use `resume` in place of `native`. Require the second
PASS. The visitor should still have 16 torches, one bread and one wooden pickaxe. The original
request must be gone. The home, warp, command spawn, role assignments and kit deadline must survive.
These tests require fresh player data for each initial visit.

## Public Beta API and boundaries

Build the [optional adapter](../../../tools/bukkit/README.md). Copy the bridge and reference into
`bridges/` and put `BetaProbe.jar` in `plugins/`. Use the same BetaProbe JAR on a separate loopback
Poseidon test server. On each server, run `betaprobe` at the console and the stock peer with only
the port argument. Compare the command reply, enable, scheduled task, join, guest and console op
flags, and disable. This test does not establish compatibility with other plugins.

On the Lazuria profile only, build a second plugin and copy `target/ClaimProbe.jar` to `plugins/`.

```sh
bash src/playtest/probes/plugins/quarry.sh intermediary ClaimProbe claimprobe
```

Restart and run the stock peer with `29391 claims`. Use one guest. Expect both replies. The probe
drives host internals on the game thread and checks real world state, a Bukkit cancellation outside
a claim, a cross-border double chest, machine access, block entity removal and replacement, metadata,
piston path, blast damage and ownership after an NBT round trip. The guest transports the command.
The individual block actions are in-process checks.

## Ownership change with two connected guests

Use a new loopback test profile, a fresh claim file and a fresh world. Set `spawn_protection = 0` in
`[host]` just for this test. Keep the self-service grant. Build and install `target/MenuProbe.jar` in
`plugins/` alongside the claims plugin. Start the host and run the second command pair after Done.

```sh
bash src/playtest/probes/plugins/quarry.sh intermediary MenuProbe menuprobe
javac -cp target/loader/game/client-named.jar -d target/stock \
  src/playtest/probes/plugins/lazuria/tools/bukkit/probe/StockPair.java
java -cp 'target/stock:target/loader/game/client-named.jar:local/loader-deps/*' \
  lazuria.tools.bukkit.probe.StockPair 29391
```

MenuProbe prepares a chest with one stone, places two guests in reach and reports the server's state.
The two protocol 14 peers operate the chest. Verify that a visitor can open it while free, loses
the menu on both ends when the other guest claims it, cannot take the item, reopen, claim or
release the chunk, and can use it after release. The owner can still open it. Repeat with the visitor
idle and require a close packet without waiting for a click.

## Quarry

Prepare a separate SilverPack host with the reviewed BuildCraft Factory 3.1.5, stock login disabled,
and the claims plugin. Use its normal clientOfficial namespace. Build the probe with
`bash src/playtest/probes/plugins/quarry.sh`. Add `target/QuarryProbe.jar` in `plugins/`. Run
`quarryprobe` on its console. This invokes the two installed quarries' arrival callbacks against
one target. It covers the delivery step of a mining cycle. Require the following results.

1. The denied quiet write and four denied arrivals preserve stone. Both chests remain empty.
   The entity count does not increase.
2. After release, two arrivals on the same target produce one item total. The target becomes air.
3. Stop after the probe restores the stone, empties the chest and claims the chunk again.
   Restart with `JAVA_TOOL_OPTIONS=-Dquarry.resume=true java -jar server.jar`, issue `quarryprobe`
   again and check the retained claim, target and inventory. No second delivery is expected.

## Friends distribution and inventory checks

In LazuriaServer run `./server friends GAME_DIR BORON_JAR NEW_FOLDER`.
Supply the clean SilverPack game directory and the exact Boron archive under test. Keep both
private. Compare the archives in client.zip and server.zip, then join a clean host from the
imported profile. Stop, extract a snapshot in a new folder and verify login and player state.

For a separate disposable test copy only, build the two additional console probes.

```sh
bash src/playtest/probes/plugins/quarry.sh clientOfficial ContentsProbe contentsprobe
bash src/playtest/probes/plugins/quarry.sh clientOfficial PipeBoundaryProbe pipes
```

Copy target/ContentsProbe.jar and target/PipeBoundaryProbe.jar into its plugins folder.
Run `contentsprobe` and `checkpipe`. Expect all seven inventories and the pipe lookup control
to pass. These commands change terrain and claims. Never install these probes on a real world.
