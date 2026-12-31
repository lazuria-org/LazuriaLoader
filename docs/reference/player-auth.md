# Player accounts in a dedicated Beta host

## Implementation plan

1. Keep the retired Beta verifier separate. Use `online-mode=false` and
   `[host]` with `player_auth = true`. Require an initialized account store. A protected
   profile must stop if its store is invalid or authentication is accidentally disabled.
2. Wait for `/register` or `/login` in a synthetic room on the original connection.
   No actual guest body, inventory, terrain, command routing, permission, mod payload or
   join callback may run before authentication. Check access lists and capacity again on entry.
3. Store only salted password verifiers. Run password operations on a bounded executor
   outside the game thread. Apply per-name and per-address limits across connections.
   Tie each decision to a live connection, an expiry and a specific account revision.
4. Protect existing names with local console approval. Include password changes,
   account recovery, locking and unlocking. Keep login commands out of chat and server logs.
5. Test registration, refusal, account collisions, recovery, restart, plugin privileges,
   inventory, blocked pre-login actions and the Windows ZIP. Verify the prior local profile
   still works. Ship no client software, player credentials or existing saves.

This is a server-local account. It does not establish Microsoft ownership. An unmodified
Beta client transmits chat in plaintext. Use that mode only on a trusted private network.
Use a password unique to this server.

## Run the private trial

Build in [LazuriaServer](native-plugins.md) with JDK 21 using `./server dist` or `server.cmd dist`.
Extract `target/server/dist/lazuria-auth-local.zip` in a **new** directory. Never replace an
existing account file with this blank one. Run `java -jar server.jar`, wait for Done and join
`127.0.0.1:29391` with a Beta 1.7.3 client. This profile accepts protocol 14, keeps its port
on loopback and uses the three native plugins. A content pack requires a separate modded
installation with `allow_vanilla = false`.

| Player command | Behavior |
| --- | --- |
| `/register <password> <repeat>` | Register a new name, or finish a recovery approved for this connection. |
| `/login <password>` | Prove the local account again on each new connection. |
| `/changepassword <current> <new>` | Change a password while connected, after verifying the current one. |

Use 12 to 40 characters from the Beta chat font with no spaces. Never reuse a password from
another service. Beta displays the input and may expose it to client mods, screen recordings or
network observers. The host consumes account commands before command logging or plugin routing.
Use only trusted mods. The stored verifier is PBKDF2-HMAC-SHA256 with 600000 iterations, a random
16-byte salt and a 32-byte output. A password cannot be recovered from an admin command.

Before login the client receives a synthetic platform and no saved items or commands. The host
accepts only authentication chat, waits at most 120 seconds and refuses a second authenticated
connection to an active name. Three wrong passwords end a waiting connection. At most five
password jobs per name and 20 per address may start within a minute. A successful check clears
the name counter. There are two workers and up to 12 queued jobs. Membership, bans, available
places and persisted account state are checked on the game thread before admission.

## Management and recovery

Only the server's standard input processes these commands. Do not give untrusted people console
or panel access. Codes identify pending connections. Verify the person through an independent
channel before approving any request. Never request a password.

| Console command | Effect |
| --- | --- |
| `auth status Alex` | Report new, reserved, registered or locked. |
| `auth approve Alex <code>` | Allow first registration on that connection. |
| `auth reset Alex <code>` | Allow an existing account to register a replacement password on that connection. |
| `auth lock Alex` | Persist a lock and remove the current player. |
| `auth unlock Alex` | Restore the ability to log in. |

Names are matched case insensitively and keep the spelling in the account store. Registration and
recovery codes are eight digits shown privately to the player in the waiting room. Use the exact
stored spelling for approvals. Closing a connection discards its approval. A failed recovery leaves
the old verifier intact. Lock a lost account first, then unlock it for a supervised recovery.

## Enable on an existing host

Back up player files, world, plugin data and account records together. Use the matching loader build.
While stopped, set `online-mode=false` in `server.properties`. Add these keys to the existing
`[host]` section in `lazuria.toml`.

```toml
[host]
player_auth = true
open_registration = false
player_tls = false
```

On a first installation only, create `auth/accounts.txt` with the single ASCII line
`lazuria-accounts-v1`. On subsequent starts restore the real store if missing. A missing or
invalid database stops a protected host. An existing account file also prevents a silent return
to the unauthenticated profile. Keep writes and backups private. One host owns the directory.

Closed registration is the default when enabling accounts. Keep it closed on migrated worlds
until all identities are verified. The local test ZIP opts into open registration. First use of an
existing player file, operator, whitelisted name, explicitly assigned role, claim, member, home
or kit record still needs approval. Add names for other mods to `auth/reserved.txt`, one per
line before startup. A plugin can also reserve a name at runtime. Conflicting player save files
that differ only in letter case require manual resolution with the owner.

## Optional TLS 1.3 for updated loader clients

For an encrypted listener, keep `player_auth = true` and set `player_tls = true`.
Choose automatic ACME management below or a manual certificate. For a manual identity, supply
the same `LAZURIA_TLS_PASSWORD` on every start.

For a manual certificate, install a PKCS12 file at `auth/server.p12` with one server key and its certificate chain, valid
for the address players enter. A DNS name needs a matching DNS subject alternative name.
A literal IPv4 address needs that exact IP address in an IP subject alternative name.
Supply the password to the server process in `LAZURIA_TLS_PASSWORD`.
The host refuses a missing identity, invalid key password or disabled TLS with this file present.
Keep the key private, renew the manual certificate and restart the host after replacement.

### Automatic issue and renewal

For a dedicated Windows or Linux x64 host with Java 21, use one DNS name or one public IPv4 address.
The client enters exactly that address. Allow public TCP 80 to reach the configured HTTP-01 port at
each renewal. By default forward port 80 to 8080 on this host. The game stays on its own port.
[HTTP-01 validation](https://letsencrypt.org/docs/challenge-types/) requires a publicly reachable
endpoint. A loopback or private IP is unsuitable. Use a different solution for a network behind
CGNAT without inbound forwarding. Do not run the game as root.

#### First start in a terminal

Run `java -jar server.jar` in the TLS profile. A manual `auth/server.p12` skips the wizard.
Enter `y` or `yes` to install lego. Enter one address without the game port, your email and the local
HTTP port. Read the [agreement](https://letsencrypt.org/repository/) and type `ACCEPT` only
if you accept it and authorize issuance and renewal. Declining the setup cancels the initial
launch. The server keeps TLS mandatory. The wizard saves `auth/acme.properties`. When
`LAZURIA_TLS_PASSWORD` is unset at setup, the wizard creates an owner-only random password
file at `auth/acme.password`. The environment takes precedence. Preserve the same password
source on future starts and keep the entire auth directory private.

After binding the game port, the console shows TLS and the certificate expiration in UTC.
On a cached start, a short HTTP self-check requests a unique, temporary response through the
certified address on TCP 80. The console distinguishes this route from the last recorded
external HTTP-01 validation by the CA. A cached order leaves that time unchanged. A NAT
gateway without loopback can make the local result inconclusive. This check is informational.
Renewal still runs and no third-party connectivity test service is used.

#### Optional setup without a terminal

Without a terminal the launcher never supplies consent or consumes service input. Prepare
the folder interactively first or use these steps.

1. From the host folder run `java -jar server.jar --install-acme` once. The launcher downloads
   [lego 5.10.3](https://github.com/go-acme/lego/releases/tag/v5.10.3), checks the archive digest
   and installs the helper only in this server's `auth/` directory. Linux needs `/usr/bin/tar`.
   The host checks the executable's digest again before every call. A repeat preserves existing files.
2. Copy `auth/acme.properties.example` to `auth/acme.properties`. Set `address` (without port),
   `email`, and `http_port`. Read the [subscriber agreement](https://letsencrypt.org/repository/).
   Set `accept_tos=true` only after acceptance. Issuance exposes the requested name or IP to public
   certificate transparency logs. Use only addresses under your control.
3. Preserve your manual identity offline before switching. The host refuses mixed modes. Set
   `LAZURIA_TLS_PASSWORD` through the service manager to a private, stable random password.
   Keep `player_auth = true`, `player_tls = true` and the account store as above. Start with
   `java -jar server.jar`. The first successful order precedes opening the game port.
4. Back up the private `auth/` directory and protect it with operating system permissions. In
   particular lego keeps account keys and PEM private keys there independently of the PKCS12
   password. Keep it off shared drives and out of packs and source control.

The server uses [short-lived certificates](https://letsencrypt.org/2026/01/15/6day-and-ip-general-availability)
for IPs. While running, it asks lego to check renewal every 4 to 6 hours, leaving the actual
renewal decision to the ACME client. A failed check retries in 30 to 60 minutes. Watch the
console for ACME errors and expiration dates. While stopped, the host performs no scheduled work.
With a valid saved identity, it starts immediately and checks in the background. Without one,
a failed initial order stops startup. Deleted settings with retained state also stop startup.

Before promotion the server negotiates a local TLS 1.3 connection using the JVM trust store
and the configured hostname or IP. Only an accepted certificate is atomically published to
`auth/acme/active.p12`. Existing players keep their connections. A failed update keeps the
last valid identity. Once that expires, new connections fail closed. The game never downgrades
to plaintext. The optional probe is documented in [plugin probes](../../src/playtest/probes/plugins/README.md).

### Joining from the game

Use Java 21 and matching updated LazuriaLoader client and launch builds. In the guest's
`lazuria.toml`, set `join = true` under `[host]`. Enter the server address as usual, for
example `play.example.org:29391` or `192.0.2.10:29391`. Port 25565 can be omitted.

| Guest setting under `[host]` | Behavior |
| --- | --- |
| `join_tls = "auto"` (default) | Require TLS for names and IPs including LAN servers. Only the exact local addresses `localhost`, `127.0.0.1` and `::1` use plain loopback. |
| `join_tls = "friends"` | Enter the VPN IPv4 and optional port. The client checks the connected socket's local address and active adapter before sending bytes. Both IPv4 addresses must match the recognized Tailscale (100.64.0.0/10) or Hamachi (25.0.0.0/8) adapter. Other remote addresses use TLS. The older explicit `vpn+` override still requires an independently verified tunnel. |
| `join_tls = "required"` | Require TLS even for local connections. Recommended for distributed account profiles. |
| `join_tls = "legacy"` | Allow the old plain protocol for a separate, trusted private profile. Keep credentials off that connection. |

An existing `tls+` address always requires TLS, even in the legacy profile. The loader applies
the same setting to the game and the preliminary plan query. It uses Java's trust store and
HTTPS endpoint identification. Certificate, network and handshake errors never trigger
a retry in plaintext. A CA trusted by the client's JDK requires no extra files on the player's
computer. A TLS-only port rejects a stock Beta client.
Plain and encrypted listeners are separate deployment choices. TLS does not cover RCON or
third-party mods' independent connections. No production certificate or private key is bundled.
