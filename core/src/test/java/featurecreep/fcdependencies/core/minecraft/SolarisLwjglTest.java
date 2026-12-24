package featurecreep.fcdependencies.core.minecraft;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.jboss.dmr.ModelNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SolarisLwjglTest {
	private static final Platform SPARC = new Platform("solaris", "sparc64");
	@Test
	@org.junit.jupiter.api.parallel.ResourceLock(org.junit.jupiter.api.parallel.Resources.SYSTEM_PROPERTIES)
	void detectsOnlySolarisSparc() {
		String os = System.getProperty("os.name");
		String arch = System.getProperty("os.arch");
		try {
			for (String name : List.of("SunOS", "Solaris")) {
				System.setProperty("os.name", name);
				for (String alias : List.of("sparcv9", "sparc64", "sun4v")) {
					System.setProperty("os.arch", alias);
					assertTrue(Platform.current().isSolarisSparc());
				}
				System.setProperty("os.arch", "amd64");
				assertFalse(Platform.current().isSolarisSparc());
			}
			System.setProperty("os.name", "Linux");
			System.setProperty("os.arch", "sparc64");
			assertFalse(Platform.current().isSolarisSparc());
		} finally {
			System.setProperty("os.name", os);
			System.setProperty("os.arch", arch);
		}
	}

	private static ModelNode version() {
		return ModelNode.fromJSONString("""
			{"id":"27.1","mainClass":"Main","assetIndex":{"id":"27"},
			 "arguments":{"jvm":["-Djava.library.path=old","-Dorg.lwjgl.librarypath=old"],"game":[]},
			 "libraries":[
			 {"name":"other:a:1","downloads":{"artifact":{"path":"a.jar","url":"u","sha1":"abc","size":7}}},
			 {"name":"org.lwjgl:lwjgl:3.4.3-mojang","downloads":{"artifact":{"path":"stock.jar","url":"u","sha1":"def","size":6}}},
			 {"name":"org.lwjgl:lwjgl:3.4.3:natives-linux","rules":[{"action":"allow","os":{"name":"linux"}}]},
			 {"name":"org.lwjgl:lwjgl:3.4.3:natives-windows"},
			 {"name":"org.lwjgl:lwjgl-vma:3.4.3","downloads":{"classifiers":{"natives-linux":{}}}},
			 {"name":"org.lwjgl:lwjgl-vulkan:3.4.3:natives-macos"}]}
			""");
	}

	@Test void resolvesByModuleBeforeOsFiltering() {
		var ports = LibraryResolver.resolve(version(), SPARC);
		assertEquals(7, ports.size());
		assertEquals("abc", ports.get(0).sha1());
		assertEquals("http://asbestosstar.egoism.jp/sparcsolarisports/lwjgl/" + SolarisLwjgl.PREFIX + "lwjgl/3.4.3/lwjgl-3.4.3.jar", ports.get(1).url());
		assertTrue(ports.stream().skip(1).allMatch(a -> a.sha1() == null && a.size() == -1));
		assertTrue(ports.stream().anyMatch(a -> a.path().endsWith("lwjgl-rpmalloc-3.4.3-natives-solaris-sparc64.jar")));
		assertFalse(ports.stream().anyMatch(a -> a.path().contains("vulkan-3.4.3-natives")));
		assertEquals("stock.jar", LibraryResolver.resolve(version(), new Platform("linux", "x86_64")).get(1).path());
	}

	@Test void launchUsesOnlyPortPaths(@TempDir Path dir) {
		var layout = new LaunchProfile.Layout(dir.resolve("client.jar"), dir, dir, dir.resolve("natives"), dir, "Dev");
		var launch = LaunchProfile.forClient(version(), SPARC, layout);
		assertFalse(launch.classpath().stream().anyMatch(p -> p.endsWith("stock.jar")));
		assertTrue(launch.jvmArgs().contains("-Dorg.lwjgl.librarypath=" + SolarisLwjgl.nativeDir(dir)));
		assertTrue(launch.jvmArgs().contains("-Djava.library.path=" + SolarisLwjgl.nativeDir(dir) + java.io.File.pathSeparator + layout.nativesDir()));
		assertFalse(launch.jvmArgs().stream().anyMatch(a -> a.endsWith("=old")));
	}

	@Test void downloadsAndReextractsOffline(@TempDir Path dir) throws IOException {
		var log = new ArrayList<String>();
		var downloader = new MinecraftDownloader(log::add);
		var lib = dir.resolve("libraries");
		var artifacts = new ArrayList<LibraryResolver.Artifact>();
		for (var port : LibraryResolver.resolve(version(), SPARC)) {
			if (!port.path().startsWith(SolarisLwjgl.PREFIX + "lwjgl/")) continue;
			Path source = dir.resolve(Path.of(port.path()).getFileName());
			try (var zip = new ZipOutputStream(Files.newOutputStream(source))) {
				zip.putNextEntry(new ZipEntry(port.path().contains("-natives-") ? "nested/liblwjgl.so" : "org/lwjgl/Foo.class"));
				zip.write(42);
			}
			artifacts.add(new LibraryResolver.Artifact(port.path(), source.toUri().toString(), null, -1));
		}
		downloader.downloadLibraries(artifacts, lib);
		assertTrue(log.contains(SolarisLwjgl.WARNING));
		Path so = SolarisLwjgl.nativeDir(lib).resolve("liblwjgl.so");
		Files.delete(so);
		for (var a : artifacts) Files.delete(Path.of(java.net.URI.create(a.url())));
		downloader.downloadLibraries(artifacts, lib);
		assertArrayEquals(new byte[]{42}, Files.readAllBytes(so));
		var bad = artifacts.get(0);
		Files.writeString(lib.resolve(bad.path()), "not a jar");
		assertThrows(IOException.class, () -> downloader.downloadLibraries(artifacts, lib));
		Files.delete(lib.resolve(bad.path()));
		assertTrue(assertThrows(IOException.class, () -> downloader.downloadLibraries(artifacts, lib)).getMessage().contains(bad.url()));
	}
}
