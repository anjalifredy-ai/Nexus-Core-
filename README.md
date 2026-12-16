# Nexus Core

Nexus Core is an Android-native foundation for running Minecraft: Java Edition on ARM64 Android devices.

## Current implementation (0.1.0)

- Android application shell (Kotlin, minSdk 26).
- OpenGL ES 2.0 context creation and continuous render loop.
- Touch event capture foundation.
- Engine lifecycle/state reporting.
- Private runtime and Minecraft data directory initialization.
- CI workflow that builds a debug APK.

**This is the first engine foundation, not yet a Minecraft-compatible runtime.** A real Java Edition launch requires a compatible ARM64 Java runtime, desktop-LWJGL-to-Android window/input integration, OpenGL compatibility/translation (for example GL4ES where compatible), audio backend, native library extraction and a version-aware game bootstrapper. Those components are tracked below; the Android app's own JVM is not a substitute for the game's desktop Java runtime.

## Architecture

- `app/.../engine`: lifecycle and runtime directory ownership.
- `app/.../graphics`: Android EGL/OpenGL ES surface and input capture.
- Future `runtime`: ARM64 Java runtime provider and process bridge.
- Future `compat`: LWJGL GLFW/OpenAL and desktop OpenGL compatibility.
- Future `bootstrap`: version metadata, libraries, assets, natives and launch arguments.

## Roadmap

- [x] Android project and CI APK build.
- [x] OpenGL ES surface initialization.
- [x] Engine lifecycle and data directories.
- [ ] Integrate a licensed/reusable ARM64 Java runtime backend.
- [ ] Integrate LWJGL Android compatibility and GL4ES renderer path.
- [ ] Implement Mojang version manifest, asset and library resolver.
- [ ] Implement native extraction and classpath construction.
- [ ] Launch and verify an unmodified Minecraft Java client.
- [ ] Add device-aware performance profiles and telemetry.

## Build

The GitHub Actions workflow builds `app-debug.apk` on every push to `main`.
