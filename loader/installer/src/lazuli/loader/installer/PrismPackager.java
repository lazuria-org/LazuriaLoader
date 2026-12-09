package lazuli.loader.installer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Builds a reproducible Prism Launcher / MultiMC importable instance zip for Beta 1.7.3. */
final class PrismPackager {
    private PrismPackager() {
    }

    static Path packageInstance(DepsManifest deps, Path outputZip) throws IOException {
        byte[] launchJar = deps.readPackagedLoaderJar(
                "lazuli-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar");
        byte[] clientModJar = deps.readPackagedLoaderJar(
                "lazuli-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar");

        Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
        files.put("instance.cfg", ArchiveWriter.utf8(instanceCfg()));
        files.put("mmc-pack.json", ArchiveWriter.utf8(mmcPackJson()));
        files.put("patches/org.lazuria.lazuli-loader.json", ArchiveWriter.utf8(loaderPatchJson(deps)));
        files.put("libraries/lazuli-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar", launchJar);
        // MultiMC reads only ".minecraft"; Prism reads either name
        files.put(".minecraft/mods/lazuli-loader-b1.7.3-client-" + DepsManifest.LOADER_VERSION + ".jar",
                clientModJar);
        files.put("NOTICES", deps.readNotices());
        files.put("LICENSE", deps.readLicense());

        ArchiveWriter.writeZip(outputZip, files);
        return outputZip;
    }

    private static String instanceCfg() {
        return "[General]\n"
                + "ConfigVersion=1.2\n"
                + "InstanceType=OneSix\n"
                + "JavaVersion=8\n"
                + "JvmArgs=-Dfabric.fixPackageAccess=true -Dfabric.gameVersion=b1.7.3\n"
                + "name=Lazuli Loader (Beta 1.7.3)\n"
                + "notes=Uses Ornithe Calamus gen2 and Fabric Loader 0.19.3 layout; "
                + "supply your own official Minecraft b1.7.3 via Prism/Mojang.\n";
    }

    private static String mmcPackJson() {
        return "{\n"
                + "  \"components\": [\n"
                + "    {\n"
                + "      \"cachedName\": \"LWJGL 2\",\n"
                + "      \"cachedVersion\": \"2.9.4-nightly-20150209\",\n"
                + "      \"cachedVolatile\": true,\n"
                + "      \"dependencyOnly\": true,\n"
                + "      \"uid\": \"org.lwjgl\",\n"
                + "      \"version\": \"2.9.4-nightly-20150209\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"cachedName\": \"Minecraft\",\n"
                + "      \"cachedRequires\": [{\"suggests\": \"2.9.4-nightly-20150209\", \"uid\": \"org.lwjgl\"}],\n"
                + "      \"cachedVersion\": \"b1.7.3\",\n"
                + "      \"important\": true,\n"
                + "      \"uid\": \"net.minecraft\",\n"
                + "      \"version\": \"b1.7.3\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"cachedName\": \"Lazuli Loader\",\n"
                + "      \"cachedRequires\": [{\"equals\": \"b1.7.3\", \"uid\": \"net.minecraft\"}],\n"
                + "      \"cachedVersion\": \"" + DepsManifest.LOADER_VERSION + "\",\n"
                + "      \"uid\": \"org.lazuria.lazuli-loader\",\n"
                + "      \"version\": \"" + DepsManifest.LOADER_VERSION + "\"\n"
                + "    }\n"
                + "  ],\n"
                + "  \"formatVersion\": 1\n"
                + "}\n";
    }

    private static String loaderPatchJson(DepsManifest deps) throws IOException {
        return "{\n"
                + "  \"formatVersion\": 1,\n"
                + "  \"uid\": \"org.lazuria.lazuli-loader\",\n"
                + "  \"name\": \"Lazuli Loader\",\n"
                + "  \"version\": \"" + DepsManifest.LOADER_VERSION + "\",\n"
                + "  \"order\": 10,\n"
                + "  \"requires\": [{\"equals\": \"b1.7.3\", \"uid\": \"net.minecraft\"}],\n"
                + "  \"+jvmArgs\": [\"-Dfabric.fixPackageAccess=true\", \"-Dfabric.gameVersion=b1.7.3\"],\n"
                // Beta runs in the launcher's applet frame, which ignores mainClass, unless noapplet is set
                + "  \"+traits\": [\"noapplet\"],\n"
                + "  \"mainClass\": \"lazuli.loader.launch.Launch\",\n"
                + "  \"minecraftArguments\": \"client ${auth_player_name} ${auth_session} "
                + "--gameDir ${game_directory} --assetsDir ${game_assets}\",\n"
                + "  \"libraries\": [\n"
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
                + "    {\"name\": \"org.lazuria:lazuli-loader-launch:" + DepsManifest.LOADER_VERSION + "\", "
                + "\"MMC-hint\": \"local\", "
                + "\"MMC-filename\": \"lazuli-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar\"}\n"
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
