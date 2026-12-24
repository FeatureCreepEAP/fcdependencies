package featurecreep.fcdependencies.core.minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

import org.jboss.dmr.ModelNode;

/** Resolve ports from Mojang coordinates, not a Minecraft release table. */
final class SolarisLwjgl {
	static final String PREFIX = "jp/egoism/asbestosstar/lwjgl/solaris/sparc64/";
	private static final String BASE = "http://asbestosstar.egoism.jp/sparcsolarisports/lwjgl/";
	private static final String NATIVE = "-natives-solaris-sparc64.jar";
	static final String WARNING = "WARNING: Solaris SPARC LWJGL3 ports are a work in progress. Hashes are omitted until the ports are complete. HTTP downloads are unauthenticated and can be modified in transit.";
	private final Map<String, String> versions = new LinkedHashMap<>();
	private final Set<String> natives = new LinkedHashSet<>();

	boolean collect(ModelNode library) {
		if (!library.hasDefined("name")) return false;
		String[] parts = library.get("name").asString().split(":");
		if (parts.length < 3 || !parts[0].equals("org.lwjgl") || !parts[2].startsWith("3.")) return false;
		String module = parts[1];
		String version = parts[2].replaceFirst("-mojang$", "");
		if (!module.matches("[A-Za-z0-9_-]+") || !version.matches("3[.][A-Za-z0-9._+-]+")) {
			throw new IllegalArgumentException("Invalid LWJGL coordinate: " + library.get("name"));
		}
		String previous = versions.putIfAbsent(module, version);
		if (previous != null && !previous.equals(version)) {
			throw new IllegalArgumentException("Conflicting LWJGL versions for " + module + ": " + previous + " and " + version);
		}
		if (parts.length > 3 && requiresNative(parts[3])) natives.add(module);
		if (library.hasDefined("downloads", "classifiers") && library.get("downloads", "classifiers").keys().stream().anyMatch(SolarisLwjgl::requiresNative)) natives.add(module);
		return true;
	}

	private static boolean requiresNative(String classifier) {
		return classifier.startsWith("natives-") && !classifier.startsWith("natives-macos");
	}

	void appendTo(List<LibraryResolver.Artifact> artifacts) {
		if (versions.isEmpty()) return;
		String core = versions.get("lwjgl");
		if (core == null) throw new IllegalArgumentException("Missing org.lwjgl:lwjgl core version in Mojang metadata");
		versions.forEach((module, version) -> artifacts.add(port(module, version, ".jar")));
		if (versions.containsKey("lwjgl-vma")) natives.add("lwjgl-rpmalloc");
		for (String module : natives) artifacts.add(port(module, versions.getOrDefault(module, core), NATIVE));
	}

	private static LibraryResolver.Artifact port(String module, String version, String suffix) {
		String path = PREFIX + module + "/" + version + "/" + module + "-" + version + suffix;
		return new LibraryResolver.Artifact(path, BASE + path, null, -1);
	}

	static Path nativeDir(Path libraryDir) {
		return libraryDir.resolve("featurecreep/solaris-sparc64").toAbsolutePath();
	}

	static void unpack(Path jar, Path directory, Set<String> extracted) throws IOException {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			if (!jar.toString().endsWith(NATIVE)) {
				if (zip.stream().noneMatch(e -> e.getName().matches("org/lwjgl/.+[.]class"))) {
					throw new IOException("No LWJGL classes in " + jar);
				}
				return;
			}
			var entries = zip.stream().filter(e -> e.getName().matches("(.*/)?lib[A-Za-z0-9_+-]+[.]so")).toList();
			if (entries.size() != 1) throw new IOException("Expected one shared library in " + jar);
			var entry = entries.get(0);
			String name = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
			if (!extracted.add(name)) throw new IOException("Duplicate Solaris native: " + name);
			Files.createDirectories(directory);
			Path temp = Files.createTempFile(directory, name, ".part");
			try (var in = zip.getInputStream(entry)) {
				if (Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING) == 0) throw new IOException("Empty native: " + name);
				Files.move(temp, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
			} finally {
				Files.deleteIfExists(temp);
			}
		}
	}
}
