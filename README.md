# Nexus Core

Nexus Core is an Android-native foundation for running Minecraft: Java Edition on ARM64 Android devices.

## Implemented foundation

- Kotlin Android application (minSdk 26, Java 17 toolchain).
- OpenGL ES 2.0 context and render loop.
- Touch event capture foundation.
- Engine lifecycle and device diagnostics.
- Device ABI, memory and heap-budget detection.
- Mojang version manifest and version metadata reader.
- Client JAR and Mojang asset index/object installers with HTTPS-only downloads, manual HTTPS-preserving redirects for both metadata and artifacts, bounded streaming, SHA-1/size verification and path traversal protection.
- Parallel asset downloads with progress callbacks and reuse of existing size-matched objects.
- Mojang Maven artifact parsing, ordered OS/architecture/version/feature rules and library artifact resolution.
- Modern and legacy game argument parsing, rule evaluation and placeholder expansion.
- Validated JVM classpath assembly from installed client and library JARs (native archives excluded).
- Launch-plan factory combining installed files, runtime environment, placeholders and device heap budget.
- Process argument-vector builder that adds a bounded heap setting and validated JAR classpath without shell-string concatenation.
- Direct process backend for an installed Android-compatible Java runtime, with runtime library environment, merged output capture and graceful termination.
- Async version catalog and installer callbacks on Android's main thread.
- GitHub Actions debug APK workflow.
- JVM unit tests for launch argument rules, legacy tokenization, Maven coordinate validation, HTTPS redirect downgrade rejection, version-ID traversal rejection, classpath assembly, launch-plan creation, process argument construction and runtime process preparation.

## Runtime status

**Minecraft Java Edition does not launch yet.** This repository now has the first bootstrap/download layer, but it is not yet a complete Minecraft-compatible runtime. Android's application JVM cannot simply load desktop LWJGL natives. A real launch requires a separate ARM64 Java runtime plus a working LWJGL/GLFW/OpenAL compatibility backend, OpenGL translation path, native extraction, complete Android-compatible native library resolution and tested launch arguments.

No game JAR or proprietary game assets are bundled. The installer obtains the selected client artifact from Mojang metadata after the user chooses a version.

## Modules

- `engine`: lifecycle and diagnostics.
- `graphics`: Android EGL/OpenGL ES surface and input capture.
- `runtime`: device capability profile; ARM64 game JVM backend is pending.
- `bootstrap`: Mojang metadata, verified client/assets downloads, Maven library resolution, launch argument preparation and launch-plan model.
- `compat`: planned LWJGL, GLFW, OpenAL and desktop OpenGL compatibility layer.

## Roadmap

- [x] Android project and CI APK workflow.
- [x] OpenGL ES surface initialization.
- [x] Engine lifecycle, device profile and diagnostics.
- [x] Mojang version manifest and version metadata parsing.
- [x] Verified client JAR download foundation.
- [x] Asset index/object downloader with parallel transfers and integrity checks.
- [x] Mojang library artifact metadata and ordered rule resolver.
- [x] Modern/legacy launch argument parsing and placeholder expansion.
- [ ] Android-compatible native classifier mapping and extraction.
- [x] Add the process lifecycle backend for an installed compatible Java runtime.
- [ ] Integrate and package a reusable ARM64 Java runtime distribution.
- [ ] Integrate/test LWJGL Android compatibility and GL4ES renderer path.
- [ ] Audio and keyboard/mouse/controller bridge.
- [x] Build launch arguments from Mojang version metadata.
- [x] Assemble a validated client/library classpath and produce a launch-plan object.
- [x] Build a process-ready Java argument vector without invoking a shell.
- [x] Add JVM tests for bootstrap and launch-plan preparation.
- [ ] Integrate the prepared launch plan with a real game JVM and boot an unmodified Minecraft Java client.
- [ ] Device-aware frame pacing, resolution scaling and thermal profiles.

## Build

GitHub Actions builds `app-debug.apk` on pushes to `main`. The artifact is attached to the workflow run.
