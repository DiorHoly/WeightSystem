# Build setup notes (Minecraft 1.21.1 / NeoForge) — mainland-China network workarounds

This project was built on a machine where **`maven.neoforged.net` is unreachable** (DNS poisoning /
connection resets) and where the official NeoForged Maven cannot be used directly. The following
workarounds made a normal ModDevGradle 2.0.91 build possible. **They are not needed on a machine
with unrestricted access to `maven.neoforged.net`** — on such a machine just delete the init script
and run `gradlew build` with `gradle.properties` as-is.

## 1. BMCLAPI mirror + local HEAD→GET proxy

`bmclapi2.bangbang93.com/maven/` mirrors the NeoForged Maven, but it redirects to S3 presigned
URLs that reject HTTP `HEAD` (403), which Gradle uses for metadata probes. `gradle/bmclapi-proxy.py`
is a tiny local HTTP server (pure Python stdlib) that maps `/maven/<path>` to
`https://bmclapi2.bangbang93.com/maven/<path>` and turns `HEAD` into `GET`.

```powershell
# start the proxy (keep it running while building)
C:\Users\<you>\AppData\Local\Programs\Python\Python311\python.exe gradle\bmclapi-proxy.py
# -> BMCLAPI proxy listening on 18080
```

Then a **Gradle init script** redirects NeoForged Maven URLs to the proxy. Put this in
`~/.gradle/init.d/neoforge-mirror.gradle`:

```groovy
import org.gradle.api.artifacts.repositories.MavenArtifactRepository

def rewrite = { repo ->
    if (repo instanceof MavenArtifactRepository) {
        def u = repo.url.toString()
        if (u.contains('maven.neoforged.net')) {
            repo.url = new URI('http://127.0.0.1:18080/maven/')
        }
    }
}
gradle.settingsEvaluated { s ->
    try { s.dependencyResolutionManagement.repositories.all { rewrite(it) } } catch (Throwable ignored) { }
}
allprojects { proj -> proj.repositories.all { rewrite(it) } }
```

`build.gradle` keeps `mavenCentral()` (direct), `mavenLocal()` and the NeoForged repository; the
init script rewrites the latter at resolution time.

## 2. Artifacts that the mirror does not carry (seeded into `~/.m2/repository`)

The mirror only contains jars for most NeoForged tool artifacts, not their POM/module metadata, and
it does not carry `neoform-runtime` at all. These were reconstructed into the local Maven repo:

| Artifact | How it was obtained |
|---|---|
| `net.neoforged.fancymodloader:loader:4.0.39` / `earlydisplay:4.0.39` | jar from BMCLAPI mirror, minimal POM generated |
| `net.neoforged:minecraft-dependencies:1.21.1` | POM generated from the official Mojang 1.21.1 version manifest (97 libraries) |
| `net.neoforged:neoform-runtime:1.0.24` (jar, `-all.jar`, POM, `.module`) | **built from source** — NeoFormRuntime git branch `dynversions` (24 commits after tag 1.0 ⇒ version 1.0.24) with Gradle 8.8 |
| `net.neoforged.accesstransformers:at-modlauncher:10.0.1` | mirror → NFRT's artifact cache (`~/.gradle/caches/neoformruntime/artifacts/...`) |
| `net.neoforged.jst:jst-cli-bundle:1.0.66` | mirror → NFRT's artifact cache |
| other NeoForged tools (accesstransformers, bus, coremods, modlauncher, mergetool, JarJar*, securejarhandler, bootstraplauncher, sponge-mixin, srgutils, problems-api, DiffPatch, jst 1.0.72, mergetool fatjar, fabric-loom-native) | mirror / fabric maven, minimal POM generated in `~/.m2/repository` |

NeoFormRuntime local patches for use with ModDevGradle 2.0.91 (in `E:\001MOD\_nfr`, not part of this repo):
- added the `--problems-report` CLI option (present in later NFRT 1.0.x, missing from the `dynversions` branch);
- rebuilt `shadowJar` + `jar`, copied as `neoform-runtime-1.0.24-all.jar` / `neoform-runtime-1.0.24.jar`, and
  the `.module` checksums were patched to match the rebuilt jars.

## 3. If you have normal internet access

1. Delete `~/.gradle/init.d/neoforge-mirror.gradle` (and any local `~/.m2` seeds, if any).
2. Do **not** start the proxy.
3. `./gradlew build` — ModDevGradle 2.0.91 will download the real artifacts from `maven.neoforged.net`.

## 4. Versions

- Minecraft 1.21.1, NeoForge 21.1.176, Java 21 (Zulu 21)
- ModDevGradle 2.0.91, Gradle 8.8
- `neoforge.mods.toml`: `loaderVersion="[4,)"`, `neoforge` requirement `[21.1.0,)`, `minecraft` `[1.21.1, 1.22)`
