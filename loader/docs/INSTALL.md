# Installing Lazuli Loader (Minecraft Beta 1.7.3)

Lazuli never redistributes Mojang game binaries. You must supply your own official Minecraft Beta
1.7.3 client or server JAR, which is verified by SHA-256 before loading.

## 1. Prism Launcher / MultiMC (Client)

1. Build the Prism/MultiMC instance zip with the Java 8 installer:

   ```sh
   java -jar lazuli-loader-installer-0.1.0.jar prism --out lazuli-loader-b1.7.3-prism-0.1.0.zip
   ```

2. Open Prism Launcher (or MultiMC), choose **Add Instance -> Import**, and select
   `lazuli-loader-b1.7.3-prism-0.1.0.zip`.
3. Sign in with your Mojang/Microsoft account so Prism downloads official Minecraft `b1.7.3` and
   pinned Ornithe Calamus gen2 / Fabric Loader `0.19.3` / ASM `9.10.1` libraries.
4. Launch the instance. Notices are included in `NOTICES` and `LICENSE`.

## 2. Official Minecraft Launcher (Client)

1. Ensure vanilla `b1.7.3` has been launched once (Historical versions enabled in Launcher settings)
   so `<minecraft-dir>/versions/b1.7.3/` exists.
2. Run the installer against your `.minecraft` directory:

   ```sh
   java -jar lazuli-loader-installer-0.1.0.jar client --mc-dir ~/.minecraft
   ```

3. Select version `lazuli-loader-b1.7.3` in a launcher installation and start the game.

## 3. Dedicated Server

1. Obtain an official Beta 1.7.3 `minecraft_server.jar` with SHA-256
   `033a127e4a25a60b038f15369c89305a3d53752242a1cff11ae964954e79ba4d`.
2. Prepare the server directory (`--fetch` downloads pinned Fabric, Mixin, ASM, and Calamus
   libraries if not provided via `--deps-dir`):

   ```sh
   java -jar lazuli-loader-installer-0.1.0.jar server \
     --dir ./lazuli-b173-server \
     --server-jar /path/to/minecraft_server.jar \
     --fetch
   ```

3. Start the server using `./launch.sh` (Linux/macOS) or `launch.cmd` (Windows). Both scripts
   re-verify `minecraft_server.jar` SHA-256 before starting the JVM and refuse any modified JAR.
