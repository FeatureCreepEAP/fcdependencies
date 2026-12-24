package featurecreep.fcdependencies.core.minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

import org.jboss.dmr.ModelNode;

/** Downloads the Minecraft files needed to launch one side of a version into a version directory. */
public final class MinecraftPreparer {

	private MinecraftPreparer() {
	}

	public static void prepare(String version, MinecraftSide side, Path root, Consumer<String> log) throws Exception {
		Files.createDirectories(root.resolve("natives"));

		Path metadata = root.resolve(LaunchPlanner.VERSION_JSON);
		ModelNode json;
		try {
			json = new MinecraftVersionManifestService().getVersionJson(version);
		} catch (java.io.IOException offline) {
			if (side != MinecraftSide.CLIENT || !Platform.current().isSolarisSparc()) throw offline;
			log.accept("WARNING: Cannot reach Mojang. Solaris SPARC requires cached version metadata and all required ports.");
			if (!Files.isRegularFile(metadata)) throw offline;
			json = ModelNode.fromJSONString(Files.readString(metadata));
			if (!MinecraftVersionSupport.resolveManifestVersion(version).equals(json.get("id").asString())) throw offline;
		}
		Files.writeString(metadata, json.toJSONString(true));

		MinecraftDownloader downloader = new MinecraftDownloader(log);
		downloader.downloadSide(json, side, root);

		if (side == MinecraftSide.CLIENT) {
			downloader.downloadLibraries(LibraryResolver.resolve(json, Platform.current()), root.resolve("libraries"));
			downloader.downloadAssets(json, root.resolve("assets"));
		}
		log.accept("Minecraft " + version + " " + side.name().toLowerCase() + " ready in " + root.toAbsolutePath());
	}
}
