# Nexus Core

Nexus Core is an Android Java Edition runtime project targeting ARM64 Android devices.

## Engine source

The repository pins the Android Java-game engine implementation from [MojoLauncher](https://github.com/MojoLauncher/MojoLauncher) at revision `39baabb80d1c57ef0a45caec62a09c1292e0da16` in `engine/mojolauncher`.

That source includes Android Java runtime integration, JNI process support, GLFW and SDL window/input backends, renderer selection, and native compatibility code. It is included as an LGPL-3.0 Git submodule; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Initialize the complete source tree with:

```bash
git submodule update --init --recursive
```

## Nexus bootstrap foundation

- Mojang version manifest and version metadata reader.
- HTTPS-only downloads with redirect downgrade protection, bounded streaming, SHA-1/size verification and path traversal protection.
- Parallel asset downloads with progress callbacks and verified-object reuse.
- Mojang Maven artifact parsing and ordered OS/architecture/version/feature rules.
- Modern and legacy game argument parsing, rule evaluation and placeholder expansion.
- Validated JVM classpath assembly and launch-plan generation.
- Device ABI, memory and heap-budget detection.
- Process lifecycle backend for an installed Android-compatible Java runtime.
- JVM unit tests for bootstrap, classpath, launch-plan and process preparation.

## Native engine integration

The Nexus Android app now configures the upstream MojoLauncher CMake project directly and targets `arm64-v8a`. This brings the upstream JNI runtime bridge, GLFW Android backend, SDL3 video/audio backend and AWT compatibility native targets into the Nexus native build graph.

The Gradle validation workflow compiles:
1. Upstream Android engine Java sources.
2. Nexus ARM64 native libraries through CMake/NDK.
3. Nexus bootstrap JVM unit tests.

This validation deliberately does not assemble or upload an APK.

## Current limitations

The upstream native build being wired into Nexus is not the same as a complete playable game integration. The Kotlin bootstrap is not yet connected to the upstream JavaRunner/GameActivity lifecycle, signed JRE installation, native library extraction, or renderer initialization. Minecraft has not yet been verified launching from the Nexus application.

No Minecraft client JARs or proprietary game assets are bundled. The selected client and assets are obtained from Mojang metadata at install time.

## Next integration milestones

- [x] Pin and recursively fetch the LGPL Android Java engine source.
- [x] Compile upstream Android engine Java sources in CI.
- [x] Configure the ARM64 Android native engine build in the Nexus app.
- [ ] Verify all JNI/native targets compile successfully in CI.
- [x] Implement signed ARM64 JRE download, signature verification and safe extraction.
- [x] Expose asynchronous runtime installation through the engine lifecycle controller.
- [ ] Bridge Nexus launch plans to the upstream JVM launcher.
- [ ] Connect GLFW/SDL input, audio and renderer lifecycle to the Nexus game surface.
- [ ] Boot and test an unmodified Minecraft Java client on an ARM64 Android device.

