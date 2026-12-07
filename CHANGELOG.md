# Changelog

All notable changes to this fork are documented here.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [1.0.5] — Splitter robustness & device menu fixes

### Fixed

- **splitter.cpp: Raw Input events were dropped by an over-strict check.**
  `handleRawInput` required `GetRawInputData` to return exactly the queried
  byte count and required the sizing call to return 0. Per the Win32 API the
  sizing call may return either 0 or the required size, and the copy size may
  legitimately differ from the query. Both calls now only fail on `(UINT)-1`,
  so events are no longer silently discarded. The CI now rebuilds
  `splitter.exe` from the fixed source on every push.
- **Device menu closed itself / was closed by the other player's keyboard.**
  While the device menu was open, the OS still delivered the *other* player's
  keys to the focused window natively, and vanilla `Screen.keyPressed` closes
  any screen on ESC - including presses from the isolated keyboard.
  `DeviceSelectScreen.keyPressed` now ignores native keys entirely while
  devices are claimed: ESC and the inventory key close the menu only when they
  were injected through the splitter (this instance's own keyboard).
- **Hotbar scroll ignores vanilla scroll options.** The world-mode hotbar
  scroll now mirrors vanilla `MouseHandler.onScroll` -> `Inventory.swapPaint`:
  it respects `discreteMouseScroll` and `mouseWheelSensitivity`, accumulates
  partial wheel deltas and uses the vanilla direction. (The old code's
  direction was already vanilla-correct; the options handling was not.)
- **The configurable open-menu key binding did nothing.** The registered
  `key.mouse.config` binding was never polled; it now opens the device menu
  (`MousemouseCommon.onTickEnd` -> `CONFIG_KEY.consumeClick()`).
- **`key.mouse.config` and `key.categories.misc` were missing from
  en_us.json / zh_cn.json** (Controls screen showed a raw key).
- **Unknown IPC packet types desynced the TCP stream forever.** `receiveLoop`
  now logs the unknown type and throws, which forces the existing reconnect
  mechanism to resync (previously unknown bytes were silently skipped).
- **IPC clients gave up reconnecting after ~400 attempts (~5 min).** Despite
  the "reconnect forever" comment, the loop exited and the device stayed dead
  until it was re-selected in the menu. The client now retries while running.
- **`IPCClient.lastActiveDeviceId` was not reset** when the device selection
  was saved; it is now cleared on Save in the device menu.

### Verified correct (re-audit)

- Little-endian packet parsing matches the splitter's memcpy layout (14-byte
  mouse payload, 4-byte keyboard payload).
- Release events for unaccepted input and `releaseAllInjected` on screen
  change keep injected input from sticking.
- VK->GLFW / scan code mapping is correct for the US physical layout.

## [1.0.4] — Keyboard text isolation

### Fixed

- **Second keyboard's keys were typed into the first client's text fields.**
  While one player typed in chat or in a crafting-table search, any keys pressed
  on the other player's keyboard (WASD, space, ...) were typed as characters
  into the focused client's input field. The cause: vanilla types text from
  native CHAR callbacks, and only native *key presses* were blocked by the
  input isolation, not characters. New `NativeCharFilter` now screens native
  character events:
  - a char is delivered only when the matching key was recently routed to this
    instance through the splitter IPC (i.e. typed on the keyboard bound to it);
  - chars are buffered for one tick before the decision, so the player's own
    typing is never lost when the IPC event arrives a moment later;
  - Latin, Cyrillic (ЙЦУКЕН), digits (including keypad) and common punctuation
    are mapped back to physical keys; IME / exotic-layout chars are passed
    through untouched.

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
