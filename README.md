# Nexus Core

Nexus Core is an Android Java Edition runtime project targeting ARM64 Android devices.

## Engine source

The repository pins the Android Java-game engine implementation from [MojoLauncher](https://github.com/MojoLauncher/MojoLauncher) at revision `39baabb80d1c57ef0a45caec62a09c1292e0da16` in `engine/mojolauncher`.

That source includes the Android Java runtime integration, JNI process bridge, GLFW and SDL window/input backends, renderer selection, and native compatibility code. It is included as an LGPL-3.0 Git submodule; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Clone or initialize the complete engine source with:

```bash
git submodule update --init --recursive
```

## Nexus bootstrap foundation

The original Kotlin module remains responsible for the Nexus-side bootstrap work:

- Mojang version manifest and version metadata reader.
- HTTPS-only downloads with redirect downgrade protection, bounded streaming, SHA-1/size verification and path traversal protection.
- Parallel asset downloads with progress callbacks and reuse of verified objects.
- Mojang Maven artifact parsing and ordered OS/architecture/version/feature rules.
- Modern and legacy game argument parsing, rule evaluation and placeholder expansion.
- Validated JVM classpath assembly and launch-plan generation.
- Device ABI, memory and heap-budget detection.
- Process lifecycle backend for an installed Android-compatible Java runtime.
- JVM unit tests for bootstrap, classpath, launch-plan and process preparation.

## Integration status

The upstream Android engine source is now pinned and checked out recursively by CI. CI compiles its Java sources and runs the Nexus bootstrap unit tests. APK packaging is intentionally disabled while engine integration continues.

The Nexus Kotlin bootstrap is not yet wired to the upstream game runtime, and Minecraft has not yet been verified launching from the Nexus application. The next integration work is to connect version installation, runtime selection, launch arguments, renderer setup, native library resolution, and the game surface to the Android engine lifecycle.

No Minecraft client JARs or proprietary game assets are bundled. The selected client and assets are obtained from Mojang metadata at install time.

## Validation

GitHub Actions:
- Checks out the pinned engine and its nested native dependencies.
- Compiles the Android engine Java sources.
- Runs the Nexus bootstrap JVM unit tests.
- Does not assemble or upload an APK.
