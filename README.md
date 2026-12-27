# fcdependencies

Build Tools for Building FeatureCreep. Can be run below fpmbuild and uses fpmbuild

DUE TO THE SUNSET OF PAGURE [https://discussion.fedoraproject.org/t/decommissioning-of-pagure-io-anticipated-by-flock-2026/181997](https://discussion.fedoraproject.org/t/decommissioning-of-pagure-io-anticipated-by-flock-2026/181997) COMBINED WITH COMMUNITY STANDARDS, WE ARE MOVING TO GITHUB [https://github.com/FeatureCreepEAP/fcdependencies/](https://github.com/FeatureCreepEAP/fcdependencies/) FOR THE ORIGINAL PAGURE PLEASE SEE [https://pagure.io/fcdependencies](https://pagure.io/fcdependencies)

## Modules

- `core` (`com.asbestosstar:fcdependencies-core`): downloads Minecraft and builds launch plans. Shared by both build tools.
- `gradle-plugin` (`com.asbestosstar.fcdependencies`): Gradle plugin, built with JDK 25.
- `maven-plugin` (`com.asbestosstar:fcdependencies-maven-plugin`): Maven plugin, built with JDK 25.

## Running Minecraft (26.1.2 and newer)

Both plugins provide the same tasks and goals. Vanilla is the default. Set `runMode` to `featurecreep` to launch FeatureCreep.

| Gradle | Maven | Purpose |
| --- | --- | --- |
| `fcdependenciesPrepareClient` | `fcdependencies:prepare-client` | Download client files |
| `fcdependenciesPrepareServer` | `fcdependencies:prepare-server` | Download server files |
| `runClient` | `fcdependencies:run-client` | Launch the client |
| `runServer` | `fcdependencies:run-server` | Launch the dedicated server |

Gradle only: `genSources` downloads the client, remaps it and decompiles it into `build/fcdependencies/<version>/minecraft-<version>-client-sources.jar` for IDE navigation. Choose the decompiler with `decompiler = 'vineflower'` (default) or `'fabric_cfr'`.

Gradle:

```groovy
fcdependencies {
    minecraftVersion = '26.3'
    runMode = 'featurecreep' // or 'vanilla' (default)
    featureCreepLoaderVersion = '12.4'
    featureCreepBootstrapVersion = '12.4'
    featureCreepApiVersion = '12.4'
    featureCreepMinecraftApiVersion = '12.4'
    playerName = 'Dev'            // optional
    runDirectory = file('run')    // optional
}
```

Maven (`<configuration>` of `com.asbestosstar:fcdependencies-maven-plugin`):

```xml
<configuration>
    <minecraftVersion>26.3</minecraftVersion>
    <runMode>featurecreep</runMode>
    <featureCreepLoaderVersion>12.4</featureCreepLoaderVersion>
    <featureCreepBootstrapVersion>12.4</featureCreepBootstrapVersion>
    <featureCreepApiVersion>12.4</featureCreepApiVersion>
    <featureCreepMinecraftApiVersion>12.4</featureCreepMinecraftApiVersion>
</configuration>
```

The FeatureCreep versions are required when `runMode` is `featurecreep`. The artifacts resolve from the project's repositories. `featurecreepMinecraftApiVersion` is the `featurecreepmc-<minecraftVersion>` artifact.

Maven runs Minecraft with `javaExecutable` (default: the JVM running Maven). Use JDK 25.

### Developing on Solaris SPARC

Run `./gradlew runClient` or `mvn fcdependencies:run-client` normally with a native JDK 25. Detection uses the build JVM (SunOS or Solaris, `sparcv9`, `sparc64`, or `sun4v`), not a remote target. Both vanilla and FeatureCreep clients use Mojang's module versions to replace stock LWJGL 3 Java and native JARs from http://asbestosstar.egoism.jp/sparcsolarisports/lwjgl/ without a game-version list. Servers do not need these ports.

**Work in progress:** These ports have no hashes until complete. HTTP allows modification in transit; archive checks cannot authenticate executable code. Use only on a trusted network. Official library checksum checks remain in place.

If Mojang is unreachable, a matching cached version.json and all required downloads must already be present. Missing ports stop preparation rather than launching incompatible binaries. To refresh a replaced port, remove its cached JAR under the Minecraft version's `libraries/jp/egoism/asbestosstar/lwjgl/solaris/sparc64/` and prepare again. Native files are extracted under `libraries/featurecreep/solaris-sparc64/` and added to both Java and LWJGL library paths.

## Branch and release policy

`main` tracks the current Extended Support Release (ESR). Like Firefox, we maintain a stable release line alongside ongoing development. Every eighth major version starting with 4 is an ESR: 4, 12, 20, 28, 36, and so on.

ESR point releases, such as 12.4, backport bug fixes from `nightly`. They generally do not include new features. Test ESR fixes on `main`.

`nightly` is the development branch for new features and fixes. Major versions between ESRs, including 13, are nightly releases. Target new features at `nightly` and identify fixes suitable for backporting to `main`.

See [BRANCHES.md](BRANCHES.md).

## Publishing a release

Keep the versions in `build.gradle` and `maven-plugin/pom.xml` in sync. With JDK 25,
run `./gradlew clean build :core:publishMavenPublicationToMavenLocal`, then
`mvn -f maven-plugin/pom.xml clean verify`. Commit the version changes and push a
matching numeric tag (for example, `v12.4`). GitHub Actions verifies both builds
and publishes the core and both plugins (binary, sources, Javadoc, and POM), plus
the Gradle plugin marker POM, as GitHub Release assets. No Central credentials
or signing keys are needed. Release assets are downloads, not a Maven repository;
install them locally or publish them to a repository that your build can resolve.
