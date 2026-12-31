# Installing Lazuria Loader (Minecraft Beta 1.7.3)

Lazuria never redistributes Mojang game binaries. You must supply your own official Minecraft Beta
1.7.3 JAR. The server scripts check its SHA-256. The client installer writes a profile
and leaves the game download to the launcher. The installer is in `target/loader/dist`
after [building](../../README.md#build-and-test). Run the commands below from that folder.
The shell examples use a trailing backslash for line breaks. In PowerShell put the command
on one line without those backslashes. Use absolute paths for your game and pack files.

## 1. Prism Launcher / MultiMC (Client)

1. Build the Prism/MultiMC instance zip with the Java 8 installer:

   ```sh
   java -jar lazuria-loader-installer-0.1.0.jar prism --out lazuria-loader-b1.7.3-prism-0.1.0.zip
   ```

2. Open Prism Launcher (or MultiMC), choose **Add Instance -> Import**, and select
   `lazuria-loader-b1.7.3-prism-0.1.0.zip`.
3. Sign in with your Mojang/Microsoft account so Prism downloads official Minecraft `b1.7.3` and
   pinned Ornithe Calamus gen2 / Fabric Loader `0.19.3` / ASM `9.10.1` libraries.
4. Put your mods in the instance's `mods` folder: ModLoader, Forge and other jar-mods too. The loader finds out what
   each one is. Your mods go into this instance: Lazuria has to start before Fabric Loader, and an instance made for
   Fabric or Babric starts Fabric first. When two mods cannot both run, the loader asks which one you want before the
   game starts.
5. Launch the instance. Notices are included in `NOTICES` and `LICENSE`.

### A combined mod pack (joining a host)

To join a host, make a separate folder called `friend-files`. Copy only the mods and settings to share,
including the jar-mod order and the Babric mappings when used. Create a fresh `lazuria.toml` in that folder.

```toml
[host]
join = true
```

The default requires TLS for remote hosts. For a trusted LAN host without TLS, see
[guest transport settings](../reference/player-auth.md) before sharing a profile.

Follow [the host guide](host-a-modded-world.md#5-give-your-friends-an-instance) for the address and other
shared settings. The installer includes every file in the folder. It refuses common private files such as
worlds, server settings and account records. Check the contents yourself too, including mod configs.
Keep the output outside that folder. Omit `--libs extra-jars` if no extra libraries are needed.

```sh
java -jar lazuria-loader-installer-0.1.0.jar prism --out friend.zip \
  --pack friend-files --libs extra-jars --name "Our world"
```

| Option | What it does |
| --- | --- |
| `--pack` | ships the folder as the instance's `.minecraft` (mods, jar-mods, configuration files) |
| `--libs` | puts each JAR of the folder on the class path, shipped inside the instance |
| `--name` | the instance's name in the launcher |

The instance asks for Java 21 (Prism picks or downloads it; in MultiMC choose it under Edit, Settings, Java), keeps
the Java options a combined pack needs in its settings, and runs on Legacy Fabric's LWJGL 2.9.4 build, whose natives
load on Java 21 on Linux too. Its heap is 512 MB to 1.5 GB: a guest with mods of all three ecosystems walking into new chunks keeps
under 500 MB live. Players pass no options of their own. A pack with 1.2.5 mods also reads Minecraft 1.2.5's
own client JAR: the loader finds it where launchers keep it, or fetches it once from Mojang
([`fetch_jar`](../reference/lazuria-toml.md#bridge125-fetch_jar)).

## 2. Official Minecraft Launcher (Client)

1. Ensure vanilla `b1.7.3` has been launched once (Historical versions enabled in Launcher settings)
   so `<minecraft-dir>/versions/b1.7.3/` exists.
2. Run the installer against your `.minecraft` directory:

   ```sh
   java -jar lazuria-loader-installer-0.1.0.jar client --mc-dir ~/.minecraft
   ```

   On Windows use `java -jar lazuria-loader-installer-0.1.0.jar client --mc-dir "$env:APPDATA\.minecraft"` in PowerShell.

3. Reopen the launcher, create an installation for `lazuria-loader-b1.7.3` and start it. Use
   that same Minecraft directory for the game. The loader is installed under `mods/` there.
   If you pick a separate game directory, put the matching client loader there too.
   For a combined pack the Prism export includes the Java 21 settings and extra libraries.

## 3. Beta server

This installs the original server with the server loader. To host client mods or 1.2.5 mods,
use the installer's `host` mode ([Host a modded world](host-a-modded-world.md)) instead. These scripts run in their own
folder, even when started from elsewhere. They use sha256sum or shasum on Linux and macOS,
and certutil on Windows. The installer checks a supplied server JAR before changing the folder.

1. Obtain an official Beta 1.7.3 `minecraft_server.jar` with SHA-256
   `033a127e4a25a60b038f15369c89305a3d53752242a1cff11ae964954e79ba4d`.
2. Prepare the server directory (`--fetch` downloads pinned Fabric, Mixin, ASM, and Calamus
   libraries if not provided via `--deps-dir`):

   ```sh
   java -jar lazuria-loader-installer-0.1.0.jar server \
     --dir ./lazuria-b173-server \
     --server-jar /path/to/minecraft_server.jar \
     --fetch
   ```

3. Start the server using `./launch.sh` (Linux/macOS) or `launch.cmd` (Windows). Both scripts
   re-verify `minecraft_server.jar` SHA-256 before starting the JVM and refuse any modified JAR.
