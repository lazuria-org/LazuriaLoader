package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Installs the vanilla Minecraft Launcher version profile and local Lazuria loader artifacts. */
final class VanillaClientInstaller {
    static final String VERSION_ID = "lazuria-loader-" + DepsManifest.MINECRAFT_VERSION;

    private VanillaClientInstaller() {
    }

    static Path install(DepsManifest deps, Path mcDir) throws IOException {
        byte[] launchJar = deps.readPackagedLoaderJar(
                "lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar");
        byte[] clientModJar = deps.readPackagedLoaderJar(
                "lazuria-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar");

        Path versionDir = mcDir.resolve("versions").resolve(VERSION_ID);
        Path localLaunchJar = mcDir.resolve("libraries/org/lazuria/lazuria-loader-launch")
                .resolve(DepsManifest.LOADER_VERSION)
                .resolve("lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar");
        Path modsJar = mcDir.resolve("mods")
                .resolve("lazuria-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar");

        Files.createDirectories(versionDir);
        Files.createDirectories(localLaunchJar.getParent());
        Files.createDirectories(modsJar.getParent());

        Files.write(localLaunchJar, launchJar);
        Files.write(modsJar, clientModJar);
        Files.write(versionDir.resolve("NOTICES"), deps.readNotices());
        Files.write(versionDir.resolve("LICENSE"), deps.readLicense());

        String launchSha1 = ArchiveWriter.sha1Hex(launchJar);
        String json = versionJson(deps, launchSha1, launchJar.length);
        Path jsonPath = versionDir.resolve(VERSION_ID + ".json");
        Files.write(jsonPath, ArchiveWriter.utf8(json));
        return jsonPath;
    }

    private static String versionJson(DepsManifest deps, String launchSha1, int launchSize)
            throws IOException {
        return "{\n"
                + "  \"id\": \"" + VERSION_ID + "\",\n"
                + "  \"inheritsFrom\": \"" + DepsManifest.MINECRAFT_VERSION + "\",\n"
                + "  \"jar\": \"" + DepsManifest.MINECRAFT_VERSION + "\",\n"
                + "  \"type\": \"release\",\n"
                + "  \"mainClass\": \"lazuria.launch.Launch\",\n"
                + "  \"minecraftArguments\": \"client ${auth_player_name} ${auth_session} "
                + "--gameDir ${game_directory} --assetsDir ${game_assets}\",\n"
                + "  \"libraries\": [\n"
                + libraryEntry("org.ow2.asm:asm:9.10.1",
                        "org/ow2/asm/asm/9.10.1/asm-9.10.1.jar",
                        "ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236", 126151, deps.get("asm").url) + ",\n"
                + libraryEntry("org.ow2.asm:asm-analysis:9.10.1",
                        "org/ow2/asm/asm-analysis/9.10.1/asm-analysis-9.10.1.jar",
                        "8d49f14d51f632cb1d87c88d1ceaf50db0d8af1b", 35140, deps.get("asm-analysis").url) + ",\n"
                + libraryEntry("org.ow2.asm:asm-commons:9.10.1",
                        "org/ow2/asm/asm-commons/9.10.1/asm-commons-9.10.1.jar",
                        "4229e4c55fd8e01c23f9fe9884075cc628aacc50", 74840, deps.get("asm-commons").url) + ",\n"
                + libraryEntry("org.ow2.asm:asm-tree:9.10.1",
                        "org/ow2/asm/asm-tree/9.10.1/asm-tree-9.10.1.jar",
                        "e244332a17564c1d1572449399a842de35881be2", 51958, deps.get("asm-tree").url) + ",\n"
                + libraryEntry("org.ow2.asm:asm-util:9.10.1",
                        "org/ow2/asm/asm-util/9.10.1/asm-util-9.10.1.jar",
                        "7bb9d450e8d4cbf9f9e04096c44bbfe7fba80b15", 95628,
                        "https://repo1.maven.org/maven2/org/ow2/asm/asm-util/9.10.1/asm-util-9.10.1.jar") + ",\n"
                + libraryEntry("net.fabricmc:sponge-mixin:0.17.3+mixin.0.8.7",
                        "net/fabricmc/sponge-mixin/0.17.3+mixin.0.8.7/sponge-mixin-0.17.3+mixin.0.8.7.jar",
                        "41c4a3984a80f4679e759fb9f495587acc5cdac7", 1540060, deps.get("mixin").url) + ",\n"
                + libraryEntry("net.fabricmc:fabric-loader:0.19.3",
                        "net/fabricmc/fabric-loader/0.19.3/fabric-loader-0.19.3.jar",
                        "354dfaa02d0552e11867f85dff7cdbfaf813ba3e", 1976502, deps.get("fabric-loader").url) + ",\n"
                + libraryEntry("net.ornithemc:calamus-intermediary-gen2:b1.7.3:v2",
                        "net/ornithemc/calamus-intermediary-gen2/b1.7.3/calamus-intermediary-gen2-b1.7.3-v2.jar",
                        "76439f411af0898e4471c52721adfcb49a2069d0", 60180, deps.get("calamus").url) + ",\n"
                + "    {\n"
                + "      \"name\": \"org.lazuria:lazuria-loader-launch:" + DepsManifest.LOADER_VERSION + "\",\n"
                + "      \"downloads\": {\n"
                + "        \"artifact\": {\n"
                + "          \"path\": \"org/lazuria/lazuria-loader-launch/" + DepsManifest.LOADER_VERSION
                + "/lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar\",\n"
                + "          \"sha1\": \"" + launchSha1 + "\",\n"
                + "          \"size\": " + launchSize + "\n"
                + "        }\n"
                + "      }\n"
                + "    }\n"
                + "  ]\n"
                + "}\n";
    }

    private static String libraryEntry(String name, String path, String sha1, int size, String url) {
        return "    {\n"
                + "      \"name\": \"" + name + "\",\n"
                + "      \"downloads\": {\n"
                + "        \"artifact\": {\n"
                + "          \"path\": \"" + path + "\",\n"
                + "          \"sha1\": \"" + sha1 + "\",\n"
                + "          \"size\": " + size + ",\n"
                + "          \"url\": \"" + url + "\"\n"
                + "        }\n"
                + "      }\n"
                + "    }";
    }
}
