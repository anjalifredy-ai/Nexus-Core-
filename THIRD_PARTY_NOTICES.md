# Third-party engine source

## MojoLauncher

- Project: https://github.com/MojoLauncher/MojoLauncher
- Pinned revision: `39baabb80d1c57ef0a45caec62a09c1292e0da16` (`v3_openjdk` at integration time)
- License: GNU Lesser General Public License v3.0 (LGPL-3.0)
- Source is included as the `engine/mojolauncher` Git submodule; its nested native dependencies are declared by that project.
- The upstream source and its own license/third-party notices remain unmodified. Any future modifications to LGPL-covered files must be made available under the applicable license terms.

MojoLauncher supplies the Android Java-game runtime architecture: an Android OpenJDK runtime, JVM/native process bridge, GLFW/SDL window and input backends, OpenGL renderer selection, and native compatibility components. Nexus bootstrap code remains separate until the integration layer is implemented and device-tested.

Initialize the complete engine source tree with:

```bash
git submodule update --init --recursive
```
