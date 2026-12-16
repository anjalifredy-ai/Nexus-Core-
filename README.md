# Nexus Core

Nexus Core is an Android-native foundation for running Minecraft: Java Edition on ARM64 Android devices.

## Implemented foundation

- Kotlin Android application (minSdk 26, Java 17 toolchain).
- OpenGL ES 2.0 context and render loop.
- Touch event capture foundation.
- Engine lifecycle and device diagnostics.
- Device ABI, memory and heap-budget detection.
- Mojang version manifest and version metadata reader.
- Client JAR installer with HTTPS-only downloads, bounded streaming, SHA-1/size verification and path traversal protection.
- Async version catalog and installer callbacks on Android's main thread.
- GitHub Actions debug APK workflow.

## Runtime status

**Minecraft Java Edition does not launch yet.** This repository now has the first bootstrap/download layer, but it is not yet a complete Minecraft-compatible runtime. Android's application JVM cannot simply load desktop LWJGL natives. A real launch requires a separate ARM64 Java runtime plus a working LWJGL/GLFW/OpenAL compatibility backend, OpenGL translation path, native extraction, complete Mojang library/asset resolution and tested launch arguments.

No game JAR or proprietary game assets are bundled. The installer obtains the selected client artifact from Mojang metadata after the user chooses a version.

## Modules

- `engine`: lifecycle and diagnostics.
- `graphics`: Android EGL/OpenGL ES surface and input capture.
- `runtime`: device capability profile; ARM64 game JVM backend is pending.
- `bootstrap`: Mojang metadata, safe downloads, client installation and launch-plan model.
- `compat`: planned LWJGL, GLFW, OpenAL and desktop OpenGL compatibility layer.

## Roadmap

- [x] Android project and CI APK workflow.
- [x] OpenGL ES surface initialization.
- [x] Engine lifecycle, device profile and diagnostics.
- [x] Mojang version manifest and version metadata parsing.
- [x] Verified client JAR download foundation.
- [ ] Full asset index/object downloader.
- [ ] Complete library classifier, OS rule and native extraction resolver.
- [ ] Integrate a reusable ARM64 Java runtime backend.
- [ ] Integrate/test LWJGL Android compatibility and GL4ES renderer path.
- [ ] Audio and keyboard/mouse/controller bridge.
- [ ] Build launch arguments and boot an unmodified Minecraft Java client.
- [ ] Device-aware frame pacing, resolution scaling and thermal profiles.

## Build

GitHub Actions builds `app-debug.apk` on pushes to `main`. The artifact is attached to the workflow run.
