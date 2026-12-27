package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Builds a reproducible Prism Launcher / MultiMC importable instance zip for Beta 1.7.3. */
final class PrismPackager {
    private PrismPackager() {
    }

    static Path packageInstance(DepsManifest deps, Path outputZip) throws IOException {
        return packageInstance(deps, outputZip, null);
    }

    /** The loader instance; with {@code pack}, a combined pack's instance ({@link PackInstance}). */
    static Path packageInstance(DepsManifest deps, Path outputZip, PackInstance pack) throws IOException {
        byte[] launchJar = deps.readPackagedLoaderJar(
                "lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar");
        byte[] clientModJar = deps.readPackagedLoaderJar(
                "lazuria-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar");

        Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
        files.put("instance.cfg", ArchiveWriter.utf8(pack != null ? pack.instanceCfg() : instanceCfg()));
        files.put("mmc-pack.json", ArchiveWriter.utf8(mmcPackJson(pack != null ? PackInstance.LWJGL : "2.9.4-nightly-20150209")));
        files.put("patches/org.lazuria.loader-loader.json", ArchiveWriter.utf8(loaderPatchJson(deps, pack)));
        if (pack != null) {
            files.put("patches/org.lwjgl.json", ArchiveWriter.utf8(PackInstance.lwjglPatch()));
        }
        files.put("libraries/lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar", launchJar);
        // MultiMC reads only ".minecraft"; Prism reads either name
        files.put(".minecraft/mods/lazuria-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar",
                clientModJar);
        files.put("NOTICES", deps.readNotices());
        files.put("LICENSE", deps.readLicense());

        ArchiveWriter.writeZip(outputZip, files, pack != null ? pack.files() : new java.util.TreeMap<String, Path>());
        return outputZip;
    }

    private static String instanceCfg() {
        return "[General]\n"
                + "ConfigVersion=1.2\n"
                + "InstanceType=OneSix\n"
                + "JavaVersion=8\n"
                + "JvmArgs=-Dfabric.fixPackageAccess=true -Dfabric.gameVersion=b1.7.3\n"
                + "name=Lazuria Loader (Beta 1.7.3)\n"
                + "notes=Uses Ornithe Calamus gen2 and Fabric Loader 0.19.3 layout; "
                + "supply your own official Minecraft b1.7.3 via Prism/Mojang.\n";
    }

    private static String mmcPackJson(String lwjgl) {
        return "{\n"
                + "  \"components\": [\n"
                + "    {\n"
                + "      \"cachedName\": \"LWJGL 2\",\n"
                + "      \"cachedVersion\": \"" + lwjgl + "\",\n"
                + "      \"cachedVolatile\": true,\n"
                + "      \"dependencyOnly\": true,\n"
                + "      \"uid\": \"org.lwjgl\",\n"
                + "      \"version\": \"" + lwjgl + "\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"cachedName\": \"Minecraft\",\n"
                + "      \"cachedRequires\": [{\"suggests\": \"" + lwjgl + "\", \"uid\": \"org.lwjgl\"}],\n"
                + "      \"cachedVersion\": \"b1.7.3\",\n"
                + "      \"important\": true,\n"
                + "      \"uid\": \"net.minecraft\",\n"
                + "      \"version\": \"b1.7.3\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"cachedName\": \"Lazuria Loader\",\n"
                + "      \"cachedRequires\": [{\"equals\": \"b1.7.3\", \"uid\": \"net.minecraft\"}],\n"
                + "      \"cachedVersion\": \"" + DepsManifest.LOADER_VERSION + "\",\n"
                + "      \"uid\": \"org.lazuria.loader-loader\",\n"
                + "      \"version\": \"" + DepsManifest.LOADER_VERSION + "\"\n"
                + "    }\n"
                + "  ],\n"
                + "  \"formatVersion\": 1\n"
                + "}\n";
    }

    private static String loaderPatchJson(DepsManifest deps, PackInstance pack) throws IOException {
        return "{\n"
                + "  \"formatVersion\": 1,\n"
                + "  \"uid\": \"org.lazuria.loader-loader\",\n"
                + "  \"name\": \"Lazuria Loader\",\n"
                + "  \"version\": \"" + DepsManifest.LOADER_VERSION + "\",\n"
                + "  \"order\": 10,\n"
                // Prism picks (or downloads, java-runtime-delta) a Java the pack runs on
                + (pack == null ? "" : "  \"compatibleJavaMajors\": [" + PackInstance.JAVA_MAJOR + "],\n"
                        + "  \"compatibleJavaName\": \"java-runtime-delta\",\n")
                + "  \"requires\": [{\"equals\": \"b1.7.3\", \"uid\": \"net.minecraft\"}],\n"
                + "  \"+jvmArgs\": [\"-Dfabric.fixPackageAccess=true\", \"-Dfabric.gameVersion=b1.7.3\"],\n"
                // Beta runs in the launcher's applet frame, which ignores mainClass, unless noapplet is set
                + "  \"+traits\": [\"noapplet\"],\n"
                + "  \"mainClass\": \"lazuria.launch.Launch\",\n"
                + "  \"minecraftArguments\": \"client ${auth_player_name} ${auth_session} "
                + "--gameDir ${game_directory} --assetsDir ${game_assets}\",\n"
                + "  \"libraries\": [\n"
                + (pack == null ? "" : pack.libraryEntries())
                + "    {\"name\": \"org.ow2.asm:asm:9.10.1\", \"url\": \""
                + mavenBase(deps.get("asm").url) + "\"},\n"
                + "    {\"name\": \"org.ow2.asm:asm-analysis:9.10.1\", \"url\": \""
                + mavenBase(deps.get("asm-analysis").url) + "\"},\n"
                + "    {\"name\": \"org.ow2.asm:asm-commons:9.10.1\", \"url\": \""
                + mavenBase(deps.get("asm-commons").url) + "\"},\n"
                + "    {\"name\": \"org.ow2.asm:asm-tree:9.10.1\", \"url\": \""
                + mavenBase(deps.get("asm-tree").url) + "\"},\n"
                + "    {\"name\": \"org.ow2.asm:asm-util:9.10.1\", \"url\": \"https://repo1.maven.org/maven2/\"},\n"
                + "    {\"name\": \"net.fabricmc:sponge-mixin:0.17.3+mixin.0.8.7\", \"url\": \""
                + mavenBase(deps.get("mixin").url) + "\"},\n"
                + "    {\"name\": \"net.fabricmc:fabric-loader:0.19.3\", \"url\": \""
                + mavenBase(deps.get("fabric-loader").url) + "\"},\n"
                + "    {\"name\": \"net.ornithemc:calamus-intermediary-gen2:b1.7.3:v2\", \"url\": \""
                + mavenBase(deps.get("calamus").url) + "\"},\n"
                + "    {\"name\": \"org.lazuria:lazuria-loader-launch:" + DepsManifest.LOADER_VERSION + "\", "
                + "\"MMC-hint\": \"local\", "
                + "\"MMC-filename\": \"lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar\"}\n"
                + "  ]\n"
                + "}\n";
    }

    private static String mavenBase(String fullUrl) {
        int idx = fullUrl.indexOf("/org/");
        if (idx < 0) {
            idx = fullUrl.indexOf("/net/");
        }
        return idx > 0 ? fullUrl.substring(0, idx + 1) : fullUrl;
    }
}
