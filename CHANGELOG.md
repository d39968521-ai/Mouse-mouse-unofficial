# Changelog

All notable changes to this fork are documented here.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [1.0.3] — Unofficial fork (based on original 1.0.2)

First release of the Mouse-mouse-unofficial fork. Original mod by mckafei.

### Fixed

- **Stuck injected input / "ESC loop"** (original issue #2).
  Several related bugs made injected mouse buttons and keys stay pressed:
  - The `KeyMappingMixin` blocked vanilla `KeyMapping.releaseAll()` which Minecraft calls in
    `Minecraft.setScreen`, so a right-click pressed in the world stayed held and vanilla
    re-called `startUseItem()` every tick — instantly re-opening a crafting table, furnace
    or chest after closing it. Pressing ESC did not help. The mixin is now removed.
  - All injected input is now released whenever the open screen changes
    (`MousemouseCommon.onTickEnd` → `InjectedKeyboardState.releaseAllInjected()`).
  - Release events that arrive while input is not accepted (loading overlay, exiting a world,
    device menu, isolation disabled) are now processed (state reset) instead of dropped;
    only presses are discarded. Screen-mode releases additionally clear world `KeyMapping`s.
  - `IPCClient` reconnects automatically when the connection to `splitter.exe` drops
    (for example when the second instance restarts the splitter), so held keys no longer
    miss their release.
- **Invisible virtual cursor** (original issue #3).
  The overlay was drawn at the end of `GameRenderer.render` (TAIL), but in vanilla 1.21.1 the
  model-view z shift `translation(0, 0, -11000)` is removed before that point. With the GUI
  ortho projection (near=1000, far=21000) every cursor vertex fell outside the clip volume and
  all polygons were clipped — the cursor never showed up, neither in menus nor in inventories.
  `VirtualCursorOverlayRenderer` now restores the model-view stack itself
  (`Matrix4fStack.pushMatrix()` + `translation(0, 0, -11000)` + `applyModelViewMatrix()`),
  draws, then restores the previous state and depth test.
- **Fabric jar not remapped** (original issue #4).
  The release name and output directory were configured on the plain `jar` task, which produces
  Mojang-mapped classes (`net/minecraft/client/Minecraft`, ...). That unremapped jar was
  published and crashed every Fabric 1.21.1 instance with
  `NoClassDefFoundError: net/minecraft/network/chat/Component`.
  The release name/directory now belong to `remapJar`; the unremapped intermediate jar gets a
  `dev-intermediate` classifier so the two can never be confused again.

### Changed

- Mod display name is now **Mouse-mouse Unofficial** (mod id stays `mouse` for config/keybind
  compatibility; do not install the original and the fork together).
- Release jar naming: `Mouse-mouse-unofficial-<loader>-<version>+mc1.21.1.jar`.
- Gradle: removed the hard-coded local proxy from `gradle.properties`, switched the wrapper
  distribution to the official Gradle URL, updated `foojay-resolver-convention` to 0.10.0.

## [1.0.2] — Original release (mckafei)

Baseline of this fork. See the original repository:
https://github.com/kafei520-CN/Mouse-mouse
